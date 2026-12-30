package com.laigeoffer.pmhub.workflow.apply.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

/**
 * 审批流程步骤模板。
 * <p>
 * 配置页维护节点顺序、审批来源与多人模式；单据提交时按模板展开成
 * pmhub_approval_node 快照，之后配置变化不影响在途单据。
 *
 * @author pmhub
 */
@Data
@TableName("pmhub_approval_flow_node")
public class ApprovalFlowNode implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long flowId;

    /** 第几级，从 1 开始且连续，保存时由后端按列表顺序重排 */
    private Integer seq;

    /** 节点编码，历史单据定位依据，同一流程内唯一 */
    private String nodeCode;

    private String nodeName;

    /** 审批角色标识，对应 sys_role.role_key；指定人员时为空 */
    private String roleKey;

    /** 审批来源：1 指定人员 2 按角色 */
    private Integer approverType;

    /** 指定人员 user_id，按升序逗号分隔；按角色时为空 */
    private String approverIds;

    /** 多人审批模式：1 会签 2 或签 3 依次审批 */
    private Integer multiMode;

    /** 0 启用 1 停用 */
    private Integer enabled;

    private String remark;

    /**
     * 是否启用。
     * <p>
     * 故意不叫 isEnabled()：Lombok 给 enabled 字段生成的是 getEnabled()，
     * 两个凑在一起 MyBatis 会报 "Illegal overloaded getter method with ambiguous type
     * for property 'enabled'"，整个 mapper 直接起不来。
     */
    public boolean enabledNow() {
        return enabled == null || enabled == 0;
    }
}