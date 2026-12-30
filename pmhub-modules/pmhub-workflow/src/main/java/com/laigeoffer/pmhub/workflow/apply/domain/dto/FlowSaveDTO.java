package com.laigeoffer.pmhub.workflow.apply.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 审批流程节点配置保存入参。
 *
 * @author pmhub
 */
@Data
public class FlowSaveDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 审批类型编码 */
    private String flowKey;

    /** 节点清单，顺序即审批顺序 */
    private List<FlowNodeSaveDTO> nodes = new ArrayList<>();
}