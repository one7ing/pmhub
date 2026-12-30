package com.laigeoffer.pmhub.workflow.apply.resolver;

import com.laigeoffer.pmhub.api.system.UserFeignService;
import com.laigeoffer.pmhub.api.system.domain.dto.SysUserDTO;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysRole;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.core.domain.vo.SysUserVO;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.workflow.apply.domain.ApprovalFlowNode;
import com.laigeoffer.pmhub.workflow.apply.enums.ApproverTypeEnum;
import com.laigeoffer.pmhub.workflow.apply.enums.MultiModeEnum;
import com.laigeoffer.pmhub.workflow.apply.service.IApprovalFlowService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * 审批人解析：提交时把启用流程节点展开成快照计划。
 * <p>
 * 规则全部来自配置且不做动态跳级：
 * <ul>
 *   <li>指定人员：解析 approver_ids，去重后按 userId 升序，校验用户在启用目录中存在；</li>
 *   <li>按角色：取该角色下全部启用用户，不按学院过滤、不剔除申请人、不跳过节点，按 userId 升序；</li>
 *   <li>单节点只有 1 人时快照模式固定为 0（单人），多人时取配置的会签/或签/依次。</li>
 * </ul>
 * 提交后审批人即固化在快照表，人员调岗或流程配置变化都不影响在途单据。
 *
 * @author pmhub
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ApproverResolver {

    private final UserFeignService userFeignService;
    private final IApprovalFlowService flowService;

    /**
     * 按流程编码展开审批快照计划。
     *
     * @param flowKey 审批类型编码，空值默认项目申报
     * @return 启用节点及逐个节点的审批人计划
     */
    public ApprovalPlan resolveSnapshot(String flowKey) {
        List<ApprovalFlowNode> nodes = flowService.activeNodes(
                StringUtils.isBlank(flowKey) ? IApprovalFlowService.FLOW_PROJECT_APPLY : flowKey);
        Map<Long, SysUserVO> userDirectory = loadEnabledUsers();

        ApprovalPlan plan = new ApprovalPlan();
        for (int i = 0; i < nodes.size(); i++) {
            ApprovalFlowNode node = nodes.get(i);
            int position = i + 1;
            ApprovalPlan.NodePlan nodePlan = resolveNode(node, position, userDirectory);
            plan.getNodes().add(nodePlan);
        }
        if (plan.getNodes().isEmpty()) {
            throw new ServiceException("审批流没有启用的节点，请联系管理员配置");
        }
        return plan;
    }

    /**
     * 解析单个节点的审批人及多人模式。
     *
     * @param node          流程节点配置
     * @param position      第几级，用于错误提示
     * @param userDirectory 启用用户目录
     * @return 节点展开计划
     */
    private ApprovalPlan.NodePlan resolveNode(ApprovalFlowNode node, int position,
                                              Map<Long, SysUserVO> userDirectory) {
        String nodeName = StringUtils.isBlank(node.getNodeName()) ? node.getNodeCode() : node.getNodeName();
        List<Long> userIds;
        if (ApproverTypeEnum.SPECIFIED.getCode() == (node.getApproverType() == null
                ? ApproverTypeEnum.ROLE.getCode() : node.getApproverType())) {
            userIds = resolveSpecifiedUserIds(node, position, nodeName, userDirectory);
        } else {
            userIds = resolveRoleUserIds(node, position, nodeName, userDirectory);
        }
        if (userIds.isEmpty()) {
            throw new ServiceException("第 " + position + " 级【" + nodeName + "】没有可用审批人");
        }

        ApprovalPlan.NodePlan nodePlan = new ApprovalPlan.NodePlan();
        nodePlan.setSeq(node.getSeq());
        nodePlan.setNodeCode(node.getNodeCode());
        nodePlan.setNodeName(nodeName);
        // 单人节点统一按 0 处理，只有多人时才使用配置的会签/或签/依次
        int resolvedMode = userIds.size() == 1 ? 0 : resolveMultiMode(node.getMultiMode());
        nodePlan.setMultiMode(resolvedMode);
        List<ApprovalPlan.Approver> approvers = new ArrayList<>(userIds.size());
        int order = 1;
        for (Long userId : userIds) {
            SysUserVO user = userDirectory.get(userId);
            ApprovalPlan.Approver approver = new ApprovalPlan.Approver();
            approver.setUserId(userId);
            approver.setNickName(displayName(user, userId));
            approver.setOrder(order++);
            approvers.add(approver);
        }
        nodePlan.setApprovers(approvers);
        return nodePlan;
    }

    /**
     * 解析指定人员节点。
     *
     * @param node          流程节点
     * @param position      第几级
     * @param nodeName      节点名称
     * @param userDirectory 启用用户目录
     * @return 去重升序的 userId 列表
     */
    private List<Long> resolveSpecifiedUserIds(ApprovalFlowNode node, int position, String nodeName,
                                               Map<Long, SysUserVO> userDirectory) {
        if (StringUtils.isBlank(node.getApproverIds())) {
            throw new ServiceException("第 " + position + " 级【" + nodeName + "】没有可用审批人");
        }
        TreeSet<Long> sorted = new TreeSet<>();
        for (String part : node.getApproverIds().split(",")) {
            String value = part.trim();
            if (value.isEmpty()) {
                continue;
            }
            long userId;
            try {
                userId = Long.parseLong(value);
            } catch (NumberFormatException e) {
                throw new ServiceException("第 " + position + " 级【" + nodeName + "】指定人员配置异常：" + value);
            }
            if (userId <= 0) {
                throw new ServiceException("第 " + position + " 级【" + nodeName + "】指定人员配置异常：" + value);
            }
            sorted.add(userId);
        }
        for (Long userId : sorted) {
            if (!userDirectory.containsKey(userId)) {
                throw new ServiceException("第 " + position + " 级【" + nodeName + "】指定人员不存在或已停用：" + userId);
            }
        }
        return new ArrayList<>(sorted);
    }

    /**
     * 解析按角色节点：取启用用户中拥有该角色的全部人员。
     *
     * @param node          流程节点
     * @param position      第几级
     * @param nodeName      节点名称
     * @param userDirectory 启用用户目录
     * @return 按 userId 升序的人员列表
     */
    private List<Long> resolveRoleUserIds(ApprovalFlowNode node, int position, String nodeName,
                                          Map<Long, SysUserVO> userDirectory) {
        String roleKey = StringUtils.trim(node.getRoleKey());
        if (StringUtils.isBlank(roleKey)) {
            throw new ServiceException("第 " + position + " 级【" + nodeName + "】未配置审批角色");
        }
        List<Long> userIds = new ArrayList<>();
        for (SysUserVO user : userDirectory.values()) {
            if (hasRole(user, roleKey)) {
                userIds.add(user.getUserId());
            }
        }
        userIds.sort(Comparator.naturalOrder());
        return userIds;
    }

    /**
     * 解析配置的多人模式，非法或空时默认会签。
     *
     * @param multiMode 配置值
     * @return 1 会签 / 2 或签 / 3 依次
     */
    private int resolveMultiMode(Integer multiMode) {
        if (multiMode != null && MultiModeEnum.fromCode(multiMode) != null) {
            return multiMode;
        }
        return MultiModeEnum.COUNTERSIGN.getCode();
    }

    /**
     * 展示姓名兜底：昵称优先，其次账号，最后用户 id。
     *
     * @param user   用户信息
     * @param userId 用户 id
     * @return 展示姓名
     */
    private String displayName(SysUserVO user, Long userId) {
        if (user != null && StringUtils.isNotBlank(user.getNickName())) {
            return user.getNickName();
        }
        if (user != null && StringUtils.isNotBlank(user.getUserName())) {
            return user.getUserName();
        }
        return String.valueOf(userId);
    }

    /**
     * 一次性拉取启用用户目录，远程失败或返回异常直接阻断提交。
     *
     * @return userId -> 用户信息
     */
    private Map<Long, SysUserVO> loadEnabledUsers() {
        R<List<SysUserVO>> result;
        try {
            SysUserDTO query = new SysUserDTO();
            query.setStatus("0");
            result = userFeignService.listOfInner(query, SecurityConstants.INNER);
        } catch (Exception e) {
            log.warn("[审批人解析] 调用系统用户服务失败", e);
            throw new ServiceException("获取审批人失败：用户服务暂时不可用，请稍后重试");
        }
        if (result == null || result.getData() == null) {
            throw new ServiceException("获取审批人失败：用户服务暂时不可用，请稍后重试");
        }
        Map<Long, SysUserVO> map = new HashMap<>(result.getData().size() * 2);
        for (SysUserVO user : result.getData()) {
            if (user != null && user.getUserId() != null) {
                map.put(user.getUserId(), user);
            }
        }
        return map;
    }

    /**
     * 取当前登录人的角色标识集合（数据范围权限判断使用）。
     * <p>
     * 登录态里没带角色时，去 system 服务查一次兜底。
     *
     * @param applicant 登录用户
     * @return 角色标识集合
     */
    public Set<String> rolesOf(LoginUser applicant) {
        Set<String> roles = applicant.getRoles();
        if (roles != null && !roles.isEmpty()) {
            return roles;
        }
        R<LoginUser> result = userFeignService.getInfoByUserId(applicant.getUserId(), SecurityConstants.INNER);
        if (result != null && result.getData() != null && result.getData().getRoles() != null) {
            return new HashSet<>(result.getData().getRoles());
        }
        return new HashSet<>();
    }

    /**
     * 判断用户是否拥有指定角色。
     *
     * @param user    用户
     * @param roleKey 角色标识
     * @return 是否拥有
     */
    private boolean hasRole(SysUserVO user, String roleKey) {
        List<SysRole> roles = user.getRoles();
        if (roles == null || roles.isEmpty()) {
            return false;
        }
        for (SysRole role : roles) {
            if (role != null && roleKey.equals(role.getRoleKey())) {
                return true;
            }
        }
        return false;
    }
}