package com.laigeoffer.pmhub.workflow.apply.mapper;

import com.laigeoffer.pmhub.base.core.mapper.BaseMapperPlus;
import com.laigeoffer.pmhub.workflow.apply.domain.ApprovalFlowNode;

/**
 * 审批流节点 Mapper。
 * <p>
 * 节点的增删改都是"整条流程全量重写"：配置页保存时先按 flow_id 删干净再插回去。
 * 不做逐行 diff 的原因是节点最多十来个，全量重写比 diff 好懂，
 * 也不会出现"删了两个、顺序乱了"这种半更新状态。
 *
 * @author pmhub
 */
public interface ApprovalFlowNodeMapper extends BaseMapperPlus<ApprovalFlowNodeMapper, ApprovalFlowNode, ApprovalFlowNode> {
}
