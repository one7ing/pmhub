package com.laigeoffer.pmhub.workflow.apply.resolver;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 一次提交的快照展开计划。
 * <p>
 * 只描述“按当前启用流程提交会生成哪些节点、每个节点有谁、节点采用什么多人模式”，
 * 不再包含“从第几级开始、跳过哪些级”之类的动态规则。
 * 提交时按这份计划一人一行写入 pmhub_approval_node，之后审批只认快照。
 *
 * @author pmhub
 */
@Data
public class ApprovalPlan {

    /** 按 seq 升序排列的启用节点计划 */
    private List<NodePlan> nodes = new ArrayList<>();

    /**
     * 单个节点的展开计划。
     */
    @Data
    public static class NodePlan {

        /** 第几级 */
        private Integer seq;

        /** 节点编码 */
        private String nodeCode;

        /** 节点名称快照 */
        private String nodeName;

        /** 解析后的多人模式：0 单人 1 会签 2 或签 3 依次（单人节点固定为 0） */
        private Integer multiMode;

        /** 该节点的审批人，按 userId 升序、order 从 1 开始 */
        private List<Approver> approvers = new ArrayList<>();
    }

    /**
     * 节点内的一位审批人。
     */
    @Data
    public static class Approver {

        /** 审批人 user_id */
        private Long userId;

        /** 审批人姓名快照 */
        private String nickName;

        /** 节点内顺序，从 1 开始（按 userId 升序） */
        private Integer order;
    }
}