package com.laigeoffer.pmhub.workflow.apply.domain.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 流程节点配置视图，供配置页回显与编辑。
 *
 * @author pmhub
 */
@Data
public class FlowNodeConfigVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private Integer seq;

    private String nodeCode;

    private String nodeName;

    /** 审批来源：1 指定人员，2 按角色 */
    private Integer approverType;

    private String roleKey;

    /** 角色名称，按角色审批时回显 */
    private String roleName;

    /** 该角色当前启用用户数，供前端提示 */
    private Integer roleUserCount;

    /** 指定人员用户 ID 列表，按 userId 升序 */
    private List<Long> approverIds = new ArrayList<>();

    /** 指定人员简要信息，按 userId 升序 */
    private List<FlowApproverVO> approvers = new ArrayList<>();

    private Integer multiMode;

    private Integer enabled;

    private String remark;
}