package com.laigeoffer.pmhub.workflow.apply.service;

import com.laigeoffer.pmhub.workflow.apply.domain.ApprovalFlowNode;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApprovalTypeSaveDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.FlowSaveDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApprovalFlowVO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApprovalTypeBriefVO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApprovalTypeVO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApprovalUserOptionVO;

import java.util.List;
import java.util.Map;

/**
 * 审批流配置的读写。
 * <p>
 * 读的两个口径要分清：
 * <ul>
 *   <li>{@link #activeNodes(String)} —— 只有启用的节点，提交时按它展开新单子</li>
 *   <li>{@link #nodeMap(String)} —— 包含停用的节点，用来给历史单据显示节点名</li>
 * </ul>
 * 只给 activeNodes 的话，某级停用后已经在审的单子上「待学院审核」会变成空白。
 * <p>
 * <b>多流程支持</b>：所有读方法都有带 flowKey 的重载，无参版本保留并默认走
 * PROJECT_APPLY，所以原有调用点一行都不用改。
 * <p>
 * 注意参数化的边界：只有「提交时展开节点」和「算候选人」这两件事需要 flowKey。
 * 审批推进（approve/reject）读的是落库的节点快照（pmhub_approval_node /
 * pmhub_change_node），不读流程配置——所以管理员在审批中途改配置不会影响在途单。
 *
 * @author pmhub
 */
public interface IApprovalFlowService {

    /** 项目申报流程的标识 */
    String FLOW_PROJECT_APPLY = "PROJECT_APPLY";

    /** 项目变更流程的标识 */
    String FLOW_PROJECT_CHANGE = "PROJECT_CHANGE";

    /** 预算申报流程的标识 */
    String FLOW_BUDGET_APPLY = "BUDGET_APPLY";

    /** 类型管理列表 */
    List<ApprovalTypeVO> listTypes(String keyword, Integer status);

    /** 启用的审批类型，给发起申报下拉 */
    List<ApprovalTypeBriefVO> listEnabledTypes();

    /** 类型详情（含表单、终审动作、节点） */
    ApprovalTypeVO getType(String flowKey);

    /** 新建或修改审批类型 */
    void saveType(ApprovalTypeSaveDTO dto);

    /** 启停审批类型 */
    void changeTypeStatus(Long id, Integer status);

    /** 删除自建且无申报单的审批类型 */
    void deleteType(Long id);

    /** 配置页读：流程 + 全部节点（含停用） */
    ApprovalFlowVO get(String flowKey);

    /** 提交/审批用：启用的节点，按 seq 升序。默认走申报流程 */
    default List<ApprovalFlowNode> activeNodes() {
        return activeNodes(FLOW_PROJECT_APPLY);
    }

    /** 提交用：指定流程的启用节点，按 seq 升序 */
    List<ApprovalFlowNode> activeNodes(String flowKey);

    /** 全部节点，key = nodeCode，含停用的。默认走申报流程 */
    default Map<String, ApprovalFlowNode> nodeMap() {
        return nodeMap(FLOW_PROJECT_APPLY);
    }

    /** 指定流程的全部节点，含停用的 */
    Map<String, ApprovalFlowNode> nodeMap(String flowKey);

    /** 按编码取节点（含停用的），取不到抛业务异常。默认走申报流程 */
    default ApprovalFlowNode requireNode(String nodeCode) {
        return requireNode(nodeCode, FLOW_PROJECT_APPLY);
    }

    /** 按编码取指定流程的节点（含停用的），取不到抛业务异常 */
    ApprovalFlowNode requireNode(String nodeCode, String flowKey);

    /** 指定人员下拉选项，可按姓名、账号、部门关键字过滤 */
    List<ApprovalUserOptionVO> userOptions(String keyword);

    /** 承担部门下拉选项，来源为系统启用用户的真实部门目录，按部门 id 升序 */
    java.util.List<com.laigeoffer.pmhub.workflow.apply.domain.vo.ApprovalDeptOptionVO> deptOptions();

    /** 保存整条流程节点配置 */
    void saveNodes(FlowSaveDTO dto);
}
