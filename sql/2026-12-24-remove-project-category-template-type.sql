-- 2026-12-24：项目申报表单字段统一 + 删除项目类别/模板/类型废弃列
-- 执行顺序：既有业务脚本 -> 2026-12-23-approval-refactor-stage1.sql -> 本脚本
-- 注意：审批类型为内置只读，需通过本迁移更新 PROJECT_APPLY.form_schema；BUDGET_APPLY 配置保持不变。

USE `pmhub-workflow`;

-- 更新内置项目申报表单：最终 7 字段（承担部门走 DEPT 动态选项，项目负责人由后端取登录人、不在表单内）
UPDATE `pmhub_approval_flow`
SET flow_name = '项目申报审批流',
    status = 0,
    post_action = 'CREATE_PROJECT',
    built_in = 1,
    remark = '内置：审批通过后自动立项并初始化项目预算',
    form_schema = CAST('[
      {"key":"projectName","label":"项目名称","type":"input","required":true,"maxLength":200,"placeholder":"请输入项目名称"},
      {"key":"collegeId","label":"承担部门","type":"select","required":true,"optionSource":"DEPT","options":[],"placeholder":"请选择承担部门"},
      {"key":"beginTime","label":"计划开始日期","type":"date","required":true},
      {"key":"endTime","label":"计划结束日期","type":"date","required":true},
      {"key":"budget","label":"申请经费","type":"number","required":true,"placeholder":"单位：元"},
      {"key":"description","label":"项目简介","type":"textarea","required":false,"maxLength":2000},
      {"key":"attachments","label":"申报材料","type":"upload","required":false}
    ]' AS JSON),
    updated_by = 'migration',
    updated_time = NOW()
WHERE flow_key = 'PROJECT_APPLY';

-- 幂等删除废弃列：临时存储过程按 information_schema 判断列存在后再 DROP
DROP PROCEDURE IF EXISTS `pmhub_drop_column_if_exists`;
DELIMITER $$
CREATE PROCEDURE `pmhub_drop_column_if_exists`(
    IN p_db VARCHAR(64),
    IN p_table VARCHAR(64),
    IN p_column VARCHAR(64)
)
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = p_db AND TABLE_NAME = p_table AND COLUMN_NAME = p_column
    ) THEN
        SET @pmhub_ddl = CONCAT('ALTER TABLE `', p_db, '`.`', p_table, '` DROP COLUMN `', p_column, '`');
        PREPARE pmhub_stmt FROM @pmhub_ddl;
        EXECUTE pmhub_stmt;
        DEALLOCATE PREPARE pmhub_stmt;
    END IF;
END$$
DELIMITER ;

CALL `pmhub_drop_column_if_exists`('pmhub-project', 'pmhub_project', 'category');
CALL `pmhub_drop_column_if_exists`('pmhub-project', 'pmhub_project', 'template_code');
CALL `pmhub_drop_column_if_exists`('pmhub-project', 'pmhub_project', 'type');
CALL `pmhub_drop_column_if_exists`('pmhub-workflow', 'pmhub_apply', 'category');
DROP PROCEDURE IF EXISTS `pmhub_drop_column_if_exists`;