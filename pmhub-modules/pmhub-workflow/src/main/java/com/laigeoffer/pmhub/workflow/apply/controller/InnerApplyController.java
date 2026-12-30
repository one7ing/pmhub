package com.laigeoffer.pmhub.workflow.apply.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laigeoffer.pmhub.api.workflow.domain.ApprovalTraceDTO;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.base.security.annotation.InnerAuth;
import com.laigeoffer.pmhub.workflow.apply.domain.ApprovalNode;
import com.laigeoffer.pmhub.workflow.apply.domain.ProjectApply;
import com.laigeoffer.pmhub.workflow.apply.enums.NodeHandleStatusEnum;
import com.laigeoffer.pmhub.workflow.apply.mapper.ApprovalNodeMapper;
import com.laigeoffer.pmhub.workflow.apply.mapper.ProjectApplyMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 给内部服务用的申报查询接口。
 * <p>
 * 目前只有一个用途：项目侧导出结题报告时，要连立项时的三级审批轨迹一起印上去。
 * 审批节点在 pmhub-workflow 库，项目服务读不到，只能开这么一个口子。
 * <p>
 * 单独一个类而不是塞进 ApplyController：那边所有方法都默认有登录态、
 * 走 SecurityUtils 和 ApplyScope，混进来一个 @InnerAuth 的方法，
 * 下次有人复制粘贴就会写成"没登录也查得到数据"。
 *
 * @author pmhub
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/workflow/apply/inner")
public class InnerApplyController {

    private final ProjectApplyMapper applyMapper;
    private final ApprovalNodeMapper nodeMapper;

    /**
     * 按申报编号取全部审批节点。
     * <p>
     * 不带数据范围校验：调用方是 project 服务，它自己已经校验过"这个人能不能看这个项目"，
     * 这里查的是项目已知的 apply_no，不存在越权取数的路径。
     */
    @InnerAuth
    @GetMapping("/nodes")
    public R<List<ApprovalTraceDTO>> nodes(@RequestParam("applyNo") String applyNo) {
        if (StringUtils.isEmpty(applyNo)) {
            return R.ok(Collections.<ApprovalTraceDTO>emptyList());
        }
        ProjectApply apply = applyMapper.selectOne(new LambdaQueryWrapper<ProjectApply>()
                .eq(ProjectApply::getApplyNo, applyNo)
                .last("limit 1"));
        if (apply == null) {
            log.warn("申报编号 {} 未找到对应申报单，审批轨迹返回空", applyNo);
            return R.ok(Collections.<ApprovalTraceDTO>emptyList());
        }

        List<ApprovalNode> nodes = nodeMapper.selectList(new LambdaQueryWrapper<ApprovalNode>()
                .eq(ApprovalNode::getApplyId, apply.getId())
                .orderByAsc(ApprovalNode::getRound)
                .orderByAsc(ApprovalNode::getSeq));

        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        List<ApprovalTraceDTO> result = new ArrayList<>(nodes.size());
        for (ApprovalNode node : nodes) {
            ApprovalTraceDTO dto = new ApprovalTraceDTO();
            dto.setRound(node.getRound());
            dto.setSeq(node.getSeq());
            dto.setNodeName(node.getNodeName());
            dto.setApproverName(node.getApproverName());
            dto.setStatus(node.getStatus());
            dto.setStatusName(statusName(node.getStatus()));
            dto.setComment(node.getComment());
            dto.setHandleTime(node.getHandleTime() == null ? null : fmt.format(node.getHandleTime()));
            result.add(dto);
        }
        return R.ok(result);
    }

    /**
     * 项目服务立项成功后回填申报单展示用项目 id。
     * <p>
     * 只更新 project_id，不改审批状态，不参与落地补偿判断；重复回填幂等。
     *
     * @param id        申报单 id
     * @param projectId 项目 id
     * @return 是否回填成功或已回填
     */
    @InnerAuth
    @PostMapping("/{id}/bind-project")
    public R<Boolean> bindProject(@PathVariable("id") String id,
                                  @RequestParam("projectId") String projectId) {
        // 1. 校验入参
        if (StringUtils.isBlank(id) || StringUtils.isBlank(projectId)) {
            return R.fail("申报单 id 和项目 id 不能为空");
        }
        ProjectApply apply = applyMapper.selectById(id);
        if (apply == null) {
            return R.fail("申报单不存在");
        }
        // 2. 已回填同一项目直接按幂等成功返回
        if (projectId.equals(apply.getProjectId())) {
            return R.ok(true);
        }
        // 3. 只在 project_id 为空时回填，避免覆盖已有展示关联
        int rows = applyMapper.bindProjectIfAbsent(id, projectId);
        if (rows > 0) {
            return R.ok(true);
        }
        // 4. 已被并发回填同一项目也算成功，不同项目返回失败
        ProjectApply latest = applyMapper.selectById(id);
        return R.ok(latest != null && projectId.equals(latest.getProjectId()));
    }

    /**
     * 状态码转中文。枚举里没写静态查找方法，这里就地遍历一次，
     * 枚举值只有 5 个，不值得为它单独加工具方法。
     */
    private String statusName(Integer status) {
        if (status == null) {
            return "—";
        }
        for (NodeHandleStatusEnum item : NodeHandleStatusEnum.values()) {
            if (item.getCode() == status) {
                return item.getLabel();
            }
        }
        return "未知";
    }
}
