-- =====================================================================
-- 审批申报重构 M0 数据模型・阶段一兼容脚本（只加不删，可重复执行）
-- 日期：2026-12-23
-- 涉及库：pmhub-workflow、pmhub-project
-- 说明：
--   1. 先备份原表，再新增字段 / 索引 / 新表，并回填存量数据；
--   2. 保留 pick_mode / dept_scope，旧代码仍可运行；
--   3. 阶段二清理脚本（2026-12-23-approval-refactor-stage2-cleanup.sql）
--      等新代码上线验证通过后再执行。
-- =====================================================================

USE `pmhub-workflow`;

DROP PROCEDURE IF EXISTS `pmhub_backup_table_once`;

DELIMITER $$
CREATE PROCEDURE `pmhub_backup_table_once`(IN p_table VARCHAR(64))
BEGIN
    -- 备份表不存在时按原表结构创建
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.TABLES
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = CONCAT(p_table, '_bak_20261223')
    ) THEN
        SET @pmhub_ddl = CONCAT('CREATE TABLE `', p_table, '_bak_20261223` LIKE `', p_table, '`');
        PREPARE pmhub_stmt FROM @pmhub_ddl;
        EXECUTE pmhub_stmt;
        DEALLOCATE PREPARE pmhub_stmt;
    END IF;

    -- 备份表为空时写入首次快照，已存在数据则跳过（保证脚本可重复执行）
    SET @pmhub_bak_count = 0;
    SET @pmhub_sql = CONCAT('SELECT COUNT(*) INTO @pmhub_bak_count FROM `', p_table, '_bak_20261223`');
    PREPARE pmhub_stmt FROM @pmhub_sql;
    EXECUTE pmhub_stmt;
    DEALLOCATE PREPARE pmhub_stmt;

    IF @pmhub_bak_count = 0 THEN
        SET @pmhub_sql = CONCAT('INSERT IGNORE INTO `', p_table, '_bak_20261223` SELECT * FROM `', p_table, '`');
        PREPARE pmhub_stmt FROM @pmhub_sql;
        EXECUTE pmhub_stmt;
        DEALLOCATE PREPARE pmhub_stmt;
    END IF;
END$$
DELIMITER ;

CALL `pmhub_backup_table_once`('pmhub_apply');
CALL `pmhub_backup_table_once`('pmhub_approval_node');
CALL `pmhub_backup_table_once`('pmhub_approval_flow');
CALL `pmhub_backup_table_once`('pmhub_approval_flow_node');
DROP PROCEDURE IF EXISTS `pmhub_backup_table_once`;

-- ---------------------------------------------------------------------
-- 1. 动态加列 / 加索引辅助过程（MySQL 8 不支持 ADD COLUMN IF NOT EXISTS）
-- ---------------------------------------------------------------------
DROP PROCEDURE IF EXISTS `pmhub_add_column_if_missing`;
DROP PROCEDURE IF EXISTS `pmhub_add_index_if_missing`;

DELIMITER $$
CREATE PROCEDURE `pmhub_add_column_if_missing`(
    IN p_db VARCHAR(64),
    IN p_table VARCHAR(64),
    IN p_column VARCHAR(64),
    IN p_column_def TEXT
)
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = p_db
          AND TABLE_NAME = p_table
          AND COLUMN_NAME = p_column
    ) THEN
        SET @pmhub_ddl = CONCAT('ALTER TABLE `', p_db, '`.`', p_table, '` ADD COLUMN ', p_column_def);
        PREPARE pmhub_stmt FROM @pmhub_ddl;
        EXECUTE pmhub_stmt;
        DEALLOCATE PREPARE pmhub_stmt;
    END IF;
END$$

CREATE PROCEDURE `pmhub_add_index_if_missing`(
    IN p_db VARCHAR(64),
    IN p_table VARCHAR(64),
    IN p_index VARCHAR(64),
    IN p_index_def TEXT
)
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = p_db
          AND TABLE_NAME = p_table
          AND INDEX_NAME = p_index
    ) THEN
        SET @pmhub_ddl = CONCAT('ALTER TABLE `', p_db, '`.`', p_table, '` ADD ', p_index_def);
        PREPARE pmhub_stmt FROM @pmhub_ddl;
        EXECUTE pmhub_stmt;
        DEALLOCATE PREPARE pmhub_stmt;
    END IF;
END$$
DELIMITER ;

-- ---------------------------------------------------------------------
-- 2. pmhub_approval_flow：合并审批类型配置
-- ---------------------------------------------------------------------
CALL `pmhub_add_column_if_missing`('pmhub-workflow', 'pmhub_approval_flow', 'form_schema',
    "`form_schema` json NULL COMMENT '表单字段定义 JSON，启用的审批类型必填' AFTER `remark`");
CALL `pmhub_add_column_if_missing`('pmhub-workflow', 'pmhub_approval_flow', 'post_action',
    "`post_action` varchar(32) NOT NULL DEFAULT 'NONE' COMMENT '终审通过后动作：NONE/CREATE_PROJECT/UPDATE_PROJECT_BUDGET' AFTER `form_schema`");
CALL `pmhub_add_column_if_missing`('pmhub-workflow', 'pmhub_approval_flow', 'post_config',
    "`post_config` json NULL COMMENT '终审动作参数 JSON' AFTER `post_action`");
CALL `pmhub_add_column_if_missing`('pmhub-workflow', 'pmhub_approval_flow', 'built_in',
    "`built_in` tinyint NOT NULL DEFAULT 0 COMMENT '1 内置类型（不可删、编码/表单/动作不可改）' AFTER `post_config`");

-- 内置 PROJECT_APPLY：补齐表单 schema 与立项动作
UPDATE `pmhub-workflow`.`pmhub_approval_flow`
SET flow_name = '项目申报审批流',
    status = 0,
    post_action = 'CREATE_PROJECT',
    post_config = NULL,
    built_in = 1,
    remark = '内置：审批通过后自动立项',
    form_schema = CAST('[
      {"key":"projectName","label":"项目名称","type":"input","required":true,"maxLength":200,"placeholder":"请输入项目名称"},
      {"key":"category","label":"项目类别","type":"select","required":true,"options":[{"label":"创新训练","value":"创新训练"},{"label":"创业训练","value":"创业训练"},{"label":"创业实践","value":"创业实践"},{"label":"研发项目","value":"研发项目"},{"label":"技改项目","value":"技改项目"},{"label":"数字化项目","value":"数字化项目"},{"label":"科研项目","value":"科研项目"},{"label":"技术攻关","value":"技术攻关"},{"label":"业务研究","value":"业务研究"},{"label":"客户服务","value":"客户服务"},{"label":"孵化项目","value":"孵化项目"}]},
      {"key":"collegeId","label":"承担部门","type":"select","required":true,"options":[{"label":"综合管理部","value":"101"},{"label":"产品中心","value":"102"},{"label":"市场中心","value":"103"},{"label":"运维中心","value":"104"},{"label":"交付中心","value":"105"}]},
      {"key":"budget","label":"申请经费","type":"number","required":true,"placeholder":"单位：元"},
      {"key":"beginTime","label":"计划开始日期","type":"date","required":true},
      {"key":"endTime","label":"计划结束日期","type":"date","required":true},
      {"key":"description","label":"项目简介","type":"textarea","required":false,"maxLength":2000},
      {"key":"advisorId","label":"指导教师","type":"user","required":false},
      {"key":"attachments","label":"申报材料","type":"upload","required":false}
    ]' AS JSON),
    updated_by = 'migration',
    updated_time = NOW()
WHERE flow_key = 'PROJECT_APPLY';

-- 历史遗留 PROJECT_CHANGE 停用，不在本期界面展示
UPDATE `pmhub-workflow`.`pmhub_approval_flow`
SET status = 1,
    remark = '历史遗留流程，本期界面不展示',
    updated_by = 'migration',
    updated_time = NOW()
WHERE flow_key = 'PROJECT_CHANGE';

-- 内置 BUDGET_APPLY：不存在则插入，存在则补齐配置
INSERT INTO `pmhub-workflow`.`pmhub_approval_flow`
(flow_key, flow_name, status, remark, form_schema, post_action, post_config, built_in, created_by, created_time, updated_by, updated_time)
SELECT 'BUDGET_APPLY', '预算申报审批流', 0, '内置：关联项目，通过后累加项目预算',
       CAST('[
         {"key":"projectId","label":"关联项目","type":"select","required":true,"optionSource":"PROJECT","options":[],"placeholder":"请选择要追加预算的项目"},
         {"key":"projectName","label":"项目名称","type":"input","required":true,"maxLength":200,"placeholder":"选择关联项目后自动带出"},
         {"key":"amount","label":"预算金额","type":"number","required":true,"placeholder":"单位：元，审批通过后累加到项目预算"},
         {"key":"reason","label":"预算说明","type":"textarea","required":false,"maxLength":2000},
         {"key":"attachments","label":"佐证材料","type":"upload","required":false}
       ]' AS JSON),
       'UPDATE_PROJECT_BUDGET',
       CAST('{"projectField":"projectId","amountField":"amount","budgetMode":"ADD"}' AS JSON),
       1, 'migration', NOW(), 'migration', NOW()
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `pmhub-workflow`.`pmhub_approval_flow` WHERE flow_key = 'BUDGET_APPLY');

UPDATE `pmhub-workflow`.`pmhub_approval_flow`
SET flow_name = '预算申报审批流',
    status = 0,
    post_action = 'UPDATE_PROJECT_BUDGET',
    post_config = CAST('{"projectField":"projectId","amountField":"amount","budgetMode":"ADD"}' AS JSON),
    built_in = 1,
    remark = '内置：关联项目，通过后累加项目预算',
    form_schema = CAST('[
      {"key":"projectId","label":"关联项目","type":"select","required":true,"optionSource":"PROJECT","options":[],"placeholder":"请选择要追加预算的项目"},
      {"key":"projectName","label":"项目名称","type":"input","required":true,"maxLength":200,"placeholder":"选择关联项目后自动带出"},
      {"key":"amount","label":"预算金额","type":"number","required":true,"placeholder":"单位：元，审批通过后累加到项目预算"},
      {"key":"reason","label":"预算说明","type":"textarea","required":false,"maxLength":2000},
      {"key":"attachments","label":"佐证材料","type":"upload","required":false}
    ]' AS JSON),
    updated_by = 'migration',
    updated_time = NOW()
WHERE flow_key = 'BUDGET_APPLY';

-- ---------------------------------------------------------------------
-- 3. pmhub_approval_flow_node：固定流程节点配置
-- ---------------------------------------------------------------------
CALL `pmhub_add_column_if_missing`('pmhub-workflow', 'pmhub_approval_flow_node', 'approver_type',
    "`approver_type` tinyint NOT NULL DEFAULT 2 COMMENT '审批来源：1 指定人员 2 按角色' AFTER `role_key`");
CALL `pmhub_add_column_if_missing`('pmhub-workflow', 'pmhub_approval_flow_node', 'approver_ids',
    "`approver_ids` varchar(500) NULL COMMENT '指定人员 user_id，按升序逗号分隔；按角色时为空' AFTER `approver_type`");
CALL `pmhub_add_column_if_missing`('pmhub-workflow', 'pmhub_approval_flow_node', 'multi_mode',
    "`multi_mode` tinyint NOT NULL DEFAULT 1 COMMENT '多人审批模式：1 会签 2 或签 3 依次审批' AFTER `approver_ids`");

ALTER TABLE `pmhub-workflow`.`pmhub_approval_flow_node`
    MODIFY COLUMN `role_key` varchar(32) NULL COMMENT '审批角色标识，对应 sys_role.role_key；指定人员时为空';

-- 存量流程节点：按角色审批、默认会签（在插入预算申报新节点之前执行）
UPDATE `pmhub-workflow`.`pmhub_approval_flow_node` n
    JOIN `pmhub-workflow`.`pmhub_approval_flow` f ON f.id = n.flow_id
SET n.approver_type = 2,
    n.approver_ids = NULL,
    n.multi_mode = 1
WHERE f.flow_key IN ('PROJECT_APPLY', 'PROJECT_CHANGE');

-- 预算申报默认流程节点：部门负责人或签 -> 财务会签 -> 总经理依次审批（管理员可在页面修改）
SET @pmhub_budget_flow_id = (
    SELECT id FROM `pmhub-workflow`.`pmhub_approval_flow` WHERE flow_key = 'BUDGET_APPLY' LIMIT 1
);

INSERT IGNORE INTO `pmhub-workflow`.`pmhub_approval_flow_node`
(flow_id, seq, node_code, node_name, role_key, approver_type, approver_ids, multi_mode, enabled, remark)
VALUES
(@pmhub_budget_flow_id, 1, 'DEPT_REVIEW', '部门负责人审核', 'dept_leader', 2, NULL, 2, 0, '按角色 dept_leader，或签'),
(@pmhub_budget_flow_id, 2, 'FINANCE_REVIEW', '财务会签', NULL, 1, '8,1000', 1, 0, '指定人员，会签'),
(@pmhub_budget_flow_id, 3, 'GM_REVIEW', '总经理依次审批', NULL, 1, '5,304', 3, 0, '指定人员，依次审批');

-- ---------------------------------------------------------------------
-- 4. pmhub_apply：通用申报单字段与存量回填
-- ---------------------------------------------------------------------
CALL `pmhub_add_column_if_missing`('pmhub-workflow', 'pmhub_apply', 'type_code',
    "`type_code` varchar(32) NOT NULL DEFAULT 'PROJECT_APPLY' COMMENT '审批类型编码，对应 pmhub_approval_flow.flow_key' AFTER `apply_no`");
CALL `pmhub_add_column_if_missing`('pmhub-workflow', 'pmhub_apply', 'title',
    "`title` varchar(200) NOT NULL DEFAULT '' COMMENT '列表统一标题' AFTER `type_code`");
CALL `pmhub_add_column_if_missing`('pmhub-workflow', 'pmhub_apply', 'form_data',
    "`form_data` json NULL COMMENT '动态表单填写值' AFTER `member_json`");
CALL `pmhub_add_column_if_missing`('pmhub-workflow', 'pmhub_apply', 'form_schema_snapshot',
    "`form_schema_snapshot` json NULL COMMENT '保存/提交时的表单结构快照' AFTER `form_data`");
CALL `pmhub_add_column_if_missing`('pmhub-workflow', 'pmhub_apply', 'biz_project_id',
    "`biz_project_id` varchar(64) NULL COMMENT '关联业务项目 id（预算申报用）' AFTER `project_id`");
CALL `pmhub_add_column_if_missing`('pmhub-workflow', 'pmhub_apply', 'biz_project_name',
    "`biz_project_name` varchar(200) NULL COMMENT '关联项目名称快照' AFTER `biz_project_id`");

CALL `pmhub_add_index_if_missing`('pmhub-workflow', 'pmhub_apply', 'idx_type_status',
    "KEY `idx_type_status` (`type_code`, `status`)");
CALL `pmhub_add_index_if_missing`('pmhub-workflow', 'pmhub_apply', 'idx_biz_project',
    "KEY `idx_biz_project` (`biz_project_id`)");

ALTER TABLE `pmhub-workflow`.`pmhub_apply`
    MODIFY COLUMN `project_name` varchar(200) NOT NULL DEFAULT '' COMMENT '项目名称（项目申报使用，非项目申报类型可为空）';

-- 存量申报单补类型和标题
UPDATE `pmhub-workflow`.`pmhub_apply`
SET type_code = 'PROJECT_APPLY'
WHERE type_code IS NULL OR type_code = '';

UPDATE `pmhub-workflow`.`pmhub_apply`
SET title = project_name
WHERE (title IS NULL OR title = '') AND project_name IS NOT NULL;

-- 存量申报单补 form_data 与表单结构快照
UPDATE `pmhub-workflow`.`pmhub_apply` a
    JOIN `pmhub-workflow`.`pmhub_approval_flow` f ON f.flow_key = 'PROJECT_APPLY'
SET a.form_data = JSON_OBJECT(
        'projectName', a.project_name,
        'category', a.category,
        'collegeId', a.college_id,
        'collegeName', a.college_name,
        'budget', a.budget,
        'beginTime', DATE_FORMAT(a.begin_time, '%Y-%m-%d'),
        'endTime', DATE_FORMAT(a.end_time, '%Y-%m-%d'),
        'description', a.description,
        'advisorId', a.advisor_id,
        'advisorName', a.advisor_name,
        'attachments', a.attachment_ids
    ),
    a.form_schema_snapshot = f.form_schema
WHERE a.form_data IS NULL;

UPDATE `pmhub-workflow`.`pmhub_apply` a
    JOIN `pmhub-workflow`.`pmhub_approval_flow` f ON f.flow_key = a.type_code
SET a.form_schema_snapshot = f.form_schema
WHERE a.form_schema_snapshot IS NULL;

-- ---------------------------------------------------------------------
-- 5. pmhub_approval_node：一人一行快照字段与旧状态映射
-- ---------------------------------------------------------------------
CALL `pmhub_add_column_if_missing`('pmhub-workflow', 'pmhub_approval_node', 'multi_mode',
    "`multi_mode` tinyint NOT NULL DEFAULT 0 COMMENT '节点模式快照：0 单人 1 会签 2 或签 3 依次' AFTER `node_name`");
CALL `pmhub_add_column_if_missing`('pmhub-workflow', 'pmhub_approval_node', 'approver_order',
    "`approver_order` int NOT NULL DEFAULT 1 COMMENT '节点内顺序，从1开始（按 user_id 升序）' AFTER `multi_mode`");

CALL `pmhub_add_index_if_missing`('pmhub-workflow', 'pmhub_approval_node', 'idx_round_node',
    "KEY `idx_round_node` (`apply_id`, `round`, `node_code`)");

-- 旧状态映射（用备份表里的原始状态计算，重复执行结果一致）：
--   旧 0 待审：当前审批中且属于当前轮当前节点 -> 0 待处理；当前审批中的后续节点 -> 6 未开始；其余 -> 3 已取消
--   旧 1 通过 -> 1；旧 2 驳回 -> 2；旧 3 跳过 -> 4 已跳过；旧 4 已撤回 -> 3 已取消
UPDATE `pmhub-workflow`.`pmhub_approval_node` n
    JOIN `pmhub-workflow`.`pmhub_approval_node_bak_20261223` b ON b.id = n.id
    LEFT JOIN `pmhub-workflow`.`pmhub_apply` a ON a.id = n.apply_id
SET n.status = CASE
        WHEN b.status = 0 THEN CASE
            WHEN a.status = 'PENDING' AND n.round = a.round AND n.node_code = a.current_node THEN 0
            WHEN a.status = 'PENDING' THEN 6
            ELSE 3
        END
        WHEN b.status = 1 THEN 1
        WHEN b.status = 2 THEN 2
        WHEN b.status = 3 THEN 4
        WHEN b.status = 4 THEN 3
        ELSE n.status
    END
WHERE b.status IN (0, 1, 2, 3, 4);

-- 存量快照按 user_id 升序重排节点内顺序，保证 approver_order 从 1 开始连续
UPDATE `pmhub-workflow`.`pmhub_approval_node` n
    JOIN (
        SELECT id,
               ROW_NUMBER() OVER (
                   PARTITION BY apply_id, round, node_code
                   ORDER BY approver_id ASC, id ASC
               ) AS rn
        FROM `pmhub-workflow`.`pmhub_approval_node`
    ) ordered ON ordered.id = n.id
SET n.approver_order = ordered.rn;

-- ---------------------------------------------------------------------
-- 6. pmhub-project：新增预算申报落地记录表
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `pmhub-project`.`pmhub_project_budget_adjust` (
    `id` varchar(64) NOT NULL COMMENT '主键',
    `project_id` varchar(64) NOT NULL COMMENT '关联项目 id',
    `apply_id` varchar(64) NOT NULL COMMENT '预算申报单 id',
    `apply_no` varchar(32) DEFAULT NULL COMMENT '申报单号快照',
    `amount` decimal(12,2) NOT NULL COMMENT '本次批准的预算金额',
    `before_budget` decimal(12,2) DEFAULT NULL COMMENT '落地前项目预算',
    `after_budget` decimal(12,2) DEFAULT NULL COMMENT '落地后项目预算',
    `adjust_mode` varchar(16) NOT NULL DEFAULT 'ADD' COMMENT 'ADD 累加 / COVER 覆盖',
    `created_by` varchar(64) DEFAULT NULL COMMENT '创建人',
    `created_time` datetime DEFAULT NULL COMMENT '创建时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_apply` (`apply_id`),
    KEY `idx_project` (`project_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='预算申报落地记录';

-- 清理辅助过程
DROP PROCEDURE IF EXISTS `pmhub_add_column_if_missing`;
DROP PROCEDURE IF EXISTS `pmhub_add_index_if_missing`;