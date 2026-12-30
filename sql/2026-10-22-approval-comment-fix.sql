-- ============================================================
-- 审批改造后的表注释订正
-- 背景：状态从 PENDING_COUNSELOR/COLLEGE/SCHOOL 收敛成单个 PENDING 之后，
--       列注释还停在旧值，看表结构的人会被误导成"库里还有三个待审状态"。
--       pmhub_approval_node.status 也少了 4=已撤回（撤回/驳回时作废后续节点用）。
-- 只改注释，不动类型、不动数据。
-- ============================================================

USE `pmhub-workflow`;

ALTER TABLE `pmhub_apply`
    MODIFY COLUMN `status` varchar(24) NOT NULL DEFAULT 'DRAFT'
        COMMENT 'DRAFT/PENDING/APPROVED/REJECTED；审批中停在哪一级看 current_node',
    MODIFY COLUMN `current_node` varchar(24) DEFAULT NULL
        COMMENT '当前待审节点编码，见 pmhub_approval_flow_node.node_code；不在审批中时为 NULL';

ALTER TABLE `pmhub_approval_node`
    MODIFY COLUMN `seq` tinyint NOT NULL
        COMMENT '第几级，对应 pmhub_approval_flow_node.seq',
    MODIFY COLUMN `status` tinyint NOT NULL DEFAULT 0
        COMMENT '0待审 1通过 2驳回 3跳过 4已撤回';

-- 校验
-- SELECT column_name, column_comment FROM information_schema.columns
--  WHERE table_schema='pmhub-workflow' AND table_name IN ('pmhub_apply','pmhub_approval_node');
