package com.laigeoffer.pmhub.workflow.apply.mapper;

import com.laigeoffer.pmhub.base.core.mapper.BaseMapperPlus;
import com.laigeoffer.pmhub.workflow.apply.domain.ApprovalFlow;

/**
 * 审批流定义 Mapper。
 * <p>
 * 只有一条流程，所以没有自定义 SQL，用 MyBatis-Plus 的通用方法就够。
 *
 * @author pmhub
 */
public interface ApprovalFlowMapper extends BaseMapperPlus<ApprovalFlowMapper, ApprovalFlow, ApprovalFlow> {
}
