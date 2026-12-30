package com.laigeoffer.pmhub.workflow.apply.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 流程节点保存入参。
 * <p>
 * 节点顺序由前端数组顺序决定，后端保存时统一从 1 重排 seq，不采信前端传入的 id/seq。
 *
 * @author pmhub
 */
@Data
public class FlowNodeSaveDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 节点编码，流程内唯一 */
    private String nodeCode;

    /** 节点名称 */
    private String nodeName;

    /** 审批来源：1 指定人员，2 按角色 */
    private Integer approverType;

    /** 按角色审批时的角色标识；指定人员时为空 */
    private String roleKey;

    /** 指定人员时的审批人用户 ID 列表；按角色时为空 */
    private List<Long> approverIds = new ArrayList<>();

    /** 多人审批模式：1 会签，2 或签，3 依次审批；指定单人时统一存 1 */
    private Integer multiMode;

    /** 0 启用，1 停用 */
    private Integer enabled;

    /** 节点备注 */
    private String remark;
}