package com.laigeoffer.pmhub.workflow.apply.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;

/**
 * 提交申报的入参。
 * <p>
 * 主要走 {@link #approvers} 这个 map：key 是节点编码，value 是审批人 user_id。
 * 审批人完全由审批流配置决定，提交时忽略其中的审批人兼容字段。
 * 所以前端不能写死"只传辅导员"，得按 /workflow/approval-flow/active 返回的节点渲染。
 * <p>
 * 下面三个老字段留着只为兼容没升级的调用方，新代码不要再传。
 *
 * @author pmhub
 */
@Data
public class ApplySubmitDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 每一级指定的审批人，key = 节点编码（如 COUNSELOR）。
     * 后端会校验人选必须在候选范围内，不信任前端。
     */
    private Map<String, Long> approvers = new HashMap<>();

    /** @deprecated 用 {@link #approvers}，key 传 COUNSELOR */
    @Deprecated
    private Long counselorId;

    /** @deprecated 用 {@link #approvers}，key 传 COLLEGE */
    @Deprecated
    private Long collegeLeaderId;

    /** @deprecated 用 {@link #approvers}，key 传 SCHOOL */
    @Deprecated
    private Long schoolLeaderId;
}
