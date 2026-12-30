package com.laigeoffer.pmhub.workflow.apply.domain.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 流程节点上的审批人简要信息。
 *
 * @author pmhub
 */
@Data
public class FlowApproverVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long userId;

    private String userName;

    private String nickName;

    private String deptName;
}