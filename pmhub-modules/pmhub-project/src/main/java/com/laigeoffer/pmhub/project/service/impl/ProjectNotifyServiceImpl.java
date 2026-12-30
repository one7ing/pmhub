package com.laigeoffer.pmhub.project.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.github.pagehelper.PageInfo;
import com.laigeoffer.pmhub.base.core.utils.PageLimits;
import com.laigeoffer.pmhub.api.system.UserFeignService;
import com.laigeoffer.pmhub.api.system.domain.dto.SysUserDTO;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.core.domain.vo.SysUserVO;
import com.laigeoffer.pmhub.base.core.enums.NotifyTypeEnum;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.security.utils.SecurityUtils;
import com.laigeoffer.pmhub.project.domain.ProjectTaskNotify;
import com.laigeoffer.pmhub.project.domain.dto.ProjectScope;
import com.laigeoffer.pmhub.project.domain.vo.project.notify.NotifyItemVO;
import com.laigeoffer.pmhub.project.domain.vo.project.notify.NotifyQuery;
import com.laigeoffer.pmhub.project.domain.vo.project.notify.NotifyStatsVO;
import com.laigeoffer.pmhub.project.mapper.ProjectTaskNotifyMapper;
import com.laigeoffer.pmhub.project.service.IProjectNotifyService;
import com.laigeoffer.pmhub.project.service.ProjectScopeResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 预警台账实现。
 * <p>
 * 范围过滤全部推给 SQL：分页要按过滤后的结果算总数，
 * 查全量再在内存里筛会让"共 N 条"和翻页都对不上。
 *
 * @author pmhub
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProjectNotifyServiceImpl implements IProjectNotifyService {

    private final ProjectTaskNotifyMapper notifyMapper;
    private final ProjectScopeResolver scopeResolver;
    private final UserFeignService userFeignService;

    @Override
    public PageInfo<NotifyItemVO> page(NotifyQuery query) {
        ProjectScope scope = scopeResolver.resolve();
        PageLimits.start(query.getPageNum() == null ? 1 : query.getPageNum(),
                query.getPageSize() == null ? 20 : query.getPageSize());
        List<NotifyItemVO> list = notifyMapper.selectNotifyPage(query,
                scope.getScopeType(), scope.getUserId(), scope.getDeptIds());
        PageInfo<NotifyItemVO> page = new PageInfo<>(list);
        for (NotifyItemVO item : page.getList()) {
            fillDerived(item);
        }
        // 接收人姓名不在本库（sys_user 在 pmhub-system），当前页最多几十条，批量查一次
        fillUserNames(page.getList());
        return page;
    }

    @Override
    public NotifyStatsVO stats(NotifyQuery query) {
        ProjectScope scope = scopeResolver.resolve();
        NotifyStatsVO vo = notifyMapper.selectNotifyStats(query,
                scope.getScopeType(), scope.getUserId(), scope.getDeptIds());
        if (vo == null) {
            vo = new NotifyStatsVO();
        }
        // sum 在没有命中行时返回 null，直接回给前端会显示成空白
        vo.setTodayNew(vo.getTodayNew() == null ? 0L : vo.getTodayNew());
        vo.setOverdueUnhandled(vo.getOverdueUnhandled() == null ? 0L : vo.getOverdueUnhandled());
        vo.setWeekHandled(vo.getWeekHandled() == null ? 0L : vo.getWeekHandled());
        return vo;
    }

    @Override
    public int markRead(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return 0;
        }
        ProjectScope scope = scopeResolver.resolve();
        return notifyMapper.updateRead(ids, scope.getScopeType(), scope.getUserId(), scope.getDeptIds());
    }

    @Override
    public int markHandled(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return 0;
        }
        ProjectScope scope = scopeResolver.resolve();
        Long userId = SecurityUtils.getUserId();
        return notifyMapper.updateHandled(ids, userId,
                scope.getScopeType(), scope.getUserId(), scope.getDeptIds());
    }

    @Override
    public List<ProjectTaskNotify> myNotify() {
        Long userId = SecurityUtils.getUserId();
        if (userId == null) {
            throw new ServiceException("未登录");
        }
        List<ProjectTaskNotify> list = notifyMapper.selectList(
                new LambdaQueryWrapper<ProjectTaskNotify>()
                        // 表里 user_id 是 int，登录态是 long，转一下再比
                        .eq(ProjectTaskNotify::getUserId, userId.intValue())
                        .orderByDesc(ProjectTaskNotify::getOverdue)
                        .orderByDesc(ProjectTaskNotify::getCloseTime));
        return list == null ? Collections.emptyList() : list;
    }

    /**
     * 类型中文名和剩余天数。
     * <p>
     * 类型名放这儿而不是写死在 SQL 的 CASE 里：加一种预警类型只改枚举，不用再动 SQL。
     */
    private void fillDerived(NotifyItemVO item) {
        item.setNotifyTypeName(NotifyTypeEnum.labelOf(item.getNotifyType()));
        if (item.getRemainDays() == null && item.getCloseTime() != null) {
            long diff = (item.getCloseTime().getTime() - System.currentTimeMillis()) / (24 * 3600 * 1000L);
            item.setRemainDays(diff);
        }
    }

    /**
     * 批量补接收人姓名。
     * <p>
     * 查不到就留空，不抛异常：台账本身的记录是准的，姓名只是展示优化，
     * 不能因为 system 服务抖一下就让整页报错。
     */
    private void fillUserNames(List<NotifyItemVO> list) {
        if (CollectionUtils.isEmpty(list)) {
            return;
        }
        List<Long> userIds = list.stream()
                .map(NotifyItemVO::getUserId)
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        if (userIds.isEmpty()) {
            return;
        }
        try {
            SysUserDTO dto = new SysUserDTO();
            dto.setUserIds(userIds);
            R<List<SysUserVO>> result = userFeignService.listOfInner(dto, SecurityConstants.INNER);
            if (result == null || CollectionUtils.isEmpty(result.getData())) {
                return;
            }
            Map<Long, String> names = new HashMap<>(result.getData().size());
            for (SysUserVO user : result.getData()) {
                names.put(user.getUserId(), user.getNickName());
            }
            list.forEach(item -> item.setUserName(names.get(item.getUserId())));
        } catch (Exception e) {
            log.warn("[预警] 查询接收人姓名失败，列表将不显示姓名", e);
        }
    }
}
