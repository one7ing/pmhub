package com.laigeoffer.pmhub.project.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.project.domain.Project;
import com.laigeoffer.pmhub.project.domain.ProjectBudgetAdjust;
import com.laigeoffer.pmhub.project.domain.dto.ProjectBudgetAdjustDTO;
import com.laigeoffer.pmhub.project.domain.vo.project.ProjectBudgetAdjustVO;
import com.laigeoffer.pmhub.project.mapper.ProjectBudgetAdjustMapper;
import com.laigeoffer.pmhub.project.mapper.ProjectMapper;
import com.laigeoffer.pmhub.project.service.ProjectBudgetAdjustService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.Date;
import java.util.UUID;

/**
 * 项目预算调整实现：行锁项目 + 唯一键幂等。
 * <p>
 * 并发安全分两层：同一项目的预算调整先对项目行加 FOR UPDATE 串行，拿到锁后再用锁定读确认
 * applyId 是否已有调整记录；跨项目的极端并发再由 uk_apply 唯一索引兜底，捕获重复键后回查返回。
 *
 * @author pmhub
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProjectBudgetAdjustServiceImpl implements ProjectBudgetAdjustService {

    /** 当前唯一支持的调整方式 */
    private static final String ADJUST_MODE_ADD = "ADD";

    private final ProjectMapper projectMapper;
    private final ProjectBudgetAdjustMapper adjustMapper;
    private final PlatformTransactionManager transactionManager;

    @Override
    public ProjectBudgetAdjustVO adjust(ProjectBudgetAdjustDTO dto) {
        // 入参基础校验，不合法直接抛业务异常由内部接口转成失败原因
        validate(dto);
        try {
            // 事务内完成锁定项目、二次幂等检查、更新预算与写调整记录
            TransactionTemplate template = new TransactionTemplate(transactionManager);
            return template.execute(status -> doAdjust(dto));
        } catch (DuplicateKeyException e) {
            // 唯一索引兜底：并发同一 applyId 已由另一请求落库，回查返回同一条结果
            ProjectBudgetAdjust existing = selectByApplyId(dto.getApplyId());
            if (existing != null) {
                log.info("[预算调整] 申报单 {} 并发重复调整，返回已有记录 {}", dto.getApplyId(), existing.getId());
                return toVO(existing, null);
            }
            throw new ServiceException("预算调整失败，请稍后重试");
        }
    }

    @Override
    public ProjectBudgetAdjustVO getByApplyId(String applyId) {
        // applyId 为空或记录不存在都返回 null，交付给详情页按未落地展示
        if (StringUtils.isBlank(applyId)) {
            return null;
        }
        ProjectBudgetAdjust adjust = selectByApplyId(applyId);
        if (adjust == null) {
            return null;
        }
        // 补项目名称，便于详情页直接展示关联项目
        Project project = projectMapper.selectById(adjust.getProjectId());
        return toVO(adjust, project);
    }

    // ==================================================================
    // 内部方法
    // ==================================================================

    /**
     * 校验调整入参。
     */
    private void validate(ProjectBudgetAdjustDTO dto) {
        if (dto == null) {
            throw new ServiceException("预算调整参数不能为空");
        }
        if (StringUtils.isBlank(dto.getApplyId())) {
            throw new ServiceException("预算申报单 id 不能为空");
        }
        if (StringUtils.isBlank(dto.getProjectId())) {
            throw new ServiceException("关联项目 id 不能为空");
        }
        if (dto.getAmount() == null || dto.getAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ServiceException("调整金额必须大于 0");
        }
        if (dto.getAmount().scale() > 2) {
            throw new ServiceException("调整金额最多保留两位小数");
        }
        String mode = StringUtils.isBlank(dto.getAdjustMode()) ? ADJUST_MODE_ADD : dto.getAdjustMode();
        if (!ADJUST_MODE_ADD.equals(mode)) {
            throw new ServiceException("仅支持追加预算模式");
        }
    }

    /**
     * 事务内执行预算累加。
     */
    private ProjectBudgetAdjustVO doAdjust(ProjectBudgetAdjustDTO dto) {
        // 先查一次已有记录，最常见的重复调用直接短路
        ProjectBudgetAdjust existing = selectByApplyId(dto.getApplyId());
        if (existing != null) {
            return toVO(existing, null);
        }
        // 锁定项目行，同一项目的预算调整串行执行，避免并发覆盖
        Project project = projectMapper.selectByIdForUpdate(dto.getProjectId());
        if (project == null || Integer.valueOf(1).equals(project.getDeleted())) {
            throw new ServiceException("关联项目不存在或已删除");
        }
        // 拿到项目行锁后用锁定读再次确认，能看到并发事务刚提交的调整记录
        ProjectBudgetAdjust lockedExisting = adjustMapper.selectByApplyIdForUpdate(dto.getApplyId());
        if (lockedExisting != null) {
            return toVO(lockedExisting, project);
        }
        // 预算为空按 0 处理，计算调整前后金额
        BigDecimal before = project.getBudget() == null ? BigDecimal.ZERO : project.getBudget();
        BigDecimal after = before.add(dto.getAmount());

        // 只更新预算与审计字段，避免覆盖项目其他列
        Project update = new Project();
        update.setId(project.getId());
        update.setBudget(after);
        update.setUpdatedBy(dto.getCreatedBy());
        update.setUpdatedTime(new Date());
        projectMapper.updateById(update);

        // 写入调整记录，uk_apply 保证同一申报单只有一条
        ProjectBudgetAdjust adjust = new ProjectBudgetAdjust();
        adjust.setId(UUID.randomUUID().toString().replace("-", ""));
        adjust.setProjectId(project.getId());
        adjust.setApplyId(dto.getApplyId());
        adjust.setApplyNo(dto.getApplyNo());
        adjust.setAmount(dto.getAmount());
        adjust.setBeforeBudget(before);
        adjust.setAfterBudget(after);
        adjust.setAdjustMode(ADJUST_MODE_ADD);
        adjust.setCreatedBy(dto.getCreatedBy());
        adjust.setCreatedTime(new Date());
        adjustMapper.insert(adjust);

        log.info("[预算调整] 项目 {} 预算 {} -> {}，来源申报单 {}",
                project.getId(), before, after, dto.getApplyId());
        return toVO(adjust, project);
    }

    private ProjectBudgetAdjust selectByApplyId(String applyId) {
        LambdaQueryWrapper<ProjectBudgetAdjust> qw = new LambdaQueryWrapper<>();
        qw.eq(ProjectBudgetAdjust::getApplyId, applyId).last("limit 1");
        return adjustMapper.selectOne(qw);
    }

    private ProjectBudgetAdjustVO toVO(ProjectBudgetAdjust adjust, Project project) {
        ProjectBudgetAdjustVO vo = new ProjectBudgetAdjustVO();
        vo.setAdjustId(adjust.getId());
        vo.setApplyId(adjust.getApplyId());
        vo.setApplyNo(adjust.getApplyNo());
        vo.setProjectId(adjust.getProjectId());
        vo.setProjectName(project == null ? null : project.getProjectName());
        vo.setAmount(adjust.getAmount());
        vo.setBeforeBudget(adjust.getBeforeBudget());
        vo.setAfterBudget(adjust.getAfterBudget());
        vo.setAdjustMode(adjust.getAdjustMode());
        vo.setCreatedBy(adjust.getCreatedBy());
        vo.setCreatedTime(adjust.getCreatedTime());
        return vo;
    }
}