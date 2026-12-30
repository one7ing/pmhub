-- =====================================================================
-- 审批申报重构 M0 数据模型・阶段二清理脚本
-- 日期：2026-12-23
-- 说明：仅在新代码上线并验证通过后执行；阶段一兼容脚本执行后旧代码仍依赖这两列。
--       本脚本可重复执行。
-- =====================================================================

DROP PROCEDURE IF EXISTS `pmhub_drop_column_if_exists`;
DELIMITER $$
CREATE PROCEDURE `pmhub_drop_column_if_exists`(
    IN p_db VARCHAR(64),
    IN p_table VARCHAR(64),
    IN p_column VARCHAR(64)
)
BEGIN
    IF EXISTS (
        SELECT 1
        FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = p_db
          AND TABLE_NAME = p_table
          AND COLUMN_NAME = p_column
    ) THEN
        SET @pmhub_ddl = CONCAT('ALTER TABLE `', p_db, '`.`', p_table, '` DROP COLUMN `', p_column, '`');
        PREPARE pmhub_stmt FROM @pmhub_ddl;
        EXECUTE pmhub_stmt;
        DEALLOCATE PREPARE pmhub_stmt;
    END IF;
END$$
DELIMITER ;

CALL `pmhub_drop_column_if_exists`('pmhub-workflow', 'pmhub_approval_flow_node', 'pick_mode');
CALL `pmhub_drop_column_if_exists`('pmhub-workflow', 'pmhub_approval_flow_node', 'dept_scope');
DROP PROCEDURE IF EXISTS `pmhub_drop_column_if_exists`;

-- 更新字段 / 表注释，保持与 M0 数据模型一致
ALTER TABLE `pmhub-workflow`.`pmhub_approval_flow`
    COMMENT = '审批类型与流程定义（一行代表一类审批及其流程）';
ALTER TABLE `pmhub-workflow`.`pmhub_approval_flow_node`
    COMMENT = '审批流程步骤模板';
ALTER TABLE `pmhub-workflow`.`pmhub_approval_node`
    MODIFY COLUMN `status` tinyint NOT NULL DEFAULT 0 COMMENT '0待处理 1已通过 2已驳回 3已取消 4已跳过 5等待中 6未开始',
    COMMENT = '审批快照推进表（一个审批人一行）';
ALTER TABLE `pmhub-workflow`.`pmhub_apply`
    COMMENT = '申报单主表（通用申报记录）';
ALTER TABLE `pmhub-project`.`pmhub_project_budget_adjust`
    COMMENT = '预算申报落地记录';