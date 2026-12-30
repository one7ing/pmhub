-- =============================================================
-- 2026-12-17 项目管理模块对标 ONES 改造
-- 1. 工作项表扩展：工作项类型、编号、项目内序号
-- 2. 项目表扩展：项目模板
-- 3. 工作项视图表
-- 4. 历史数据回填
-- 5. 隐藏已删除模块对应的后台菜单（项目评审 / 统计分析）
-- 说明：脚本支持重复执行；只做数据库层面的变更。
-- =============================================================

USE `pmhub-project`;

SET @schema := 'pmhub-project';

-- 1.1 work_item_type
SET @c := (SELECT COUNT(*) FROM information_schema.COLUMNS
           WHERE TABLE_SCHEMA = @schema AND TABLE_NAME = 'pmhub_project_task' AND COLUMN_NAME = 'work_item_type');
SET @s := IF(@c = 0,
    'ALTER TABLE `pmhub_project_task` ADD COLUMN `work_item_type` VARCHAR(20) NOT NULL DEFAULT ''TASK'' COMMENT ''工作项类型 REQUIREMENT/TASK/BUG'' AFTER `task_priority`',
    'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 1.2 identifier
SET @c := (SELECT COUNT(*) FROM information_schema.COLUMNS
           WHERE TABLE_SCHEMA = @schema AND TABLE_NAME = 'pmhub_project_task' AND COLUMN_NAME = 'identifier');
SET @s := IF(@c = 0,
    'ALTER TABLE `pmhub_project_task` ADD COLUMN `identifier` VARCHAR(64) DEFAULT NULL COMMENT ''工作项编号，如 PM-1'' AFTER `work_item_type`',
    'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 1.3 seq_no
SET @c := (SELECT COUNT(*) FROM information_schema.COLUMNS
           WHERE TABLE_SCHEMA = @schema AND TABLE_NAME = 'pmhub_project_task' AND COLUMN_NAME = 'seq_no');
SET @s := IF(@c = 0,
    'ALTER TABLE `pmhub_project_task` ADD COLUMN `seq_no` INT DEFAULT NULL COMMENT ''项目内序号'' AFTER `identifier`',
    'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 1.4 索引
SET @c := (SELECT COUNT(*) FROM information_schema.STATISTICS
           WHERE TABLE_SCHEMA = @schema AND TABLE_NAME = 'pmhub_project_task' AND INDEX_NAME = 'idx_project_type_status');
SET @s := IF(@c = 0,
    'ALTER TABLE `pmhub_project_task` ADD INDEX `idx_project_type_status` (`project_id`, `work_item_type`, `status`, `deleted`)',
    'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 2.1 项目模板
SET @c := (SELECT COUNT(*) FROM information_schema.COLUMNS
           WHERE TABLE_SCHEMA = @schema AND TABLE_NAME = 'pmhub_project' AND COLUMN_NAME = 'template_code');
SET @s := IF(@c = 0,
    'ALTER TABLE `pmhub_project` ADD COLUMN `template_code` VARCHAR(32) NOT NULL DEFAULT ''GENERAL'' COMMENT ''项目模板 SCI科研/RD研发/GENERAL通用'' AFTER `project_name`',
    'SELECT 1');
PREPARE stmt FROM @s; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 3. 工作项视图表（公共/私有视图）
CREATE TABLE IF NOT EXISTS `pmhub_work_item_view`
(
    `id`           VARCHAR(64) NOT NULL,
    `project_id`   VARCHAR(64) NOT NULL COMMENT '项目ID，0 表示我的工作项',
    `name`         VARCHAR(64) NOT NULL COMMENT '视图名称',
    `scope`        VARCHAR(16) NOT NULL DEFAULT 'PRIVATE' COMMENT 'PUBLIC/PRIVATE',
    `filter_json`  TEXT        NULL COMMENT '筛选条件 JSON',
    `sort_json`    VARCHAR(200) NULL COMMENT '排序 JSON',
    `columns_json` TEXT        NULL COMMENT '列配置 JSON',
    `is_default`   TINYINT(1)  NOT NULL DEFAULT 0,
    `created_by`   VARCHAR(64) NULL,
    `created_time` DATETIME    NULL,
    `updated_by`   VARCHAR(64) NULL,
    `updated_time` DATETIME    NULL,
    PRIMARY KEY (`id`),
    KEY `idx_project_scope` (`project_id`, `scope`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT ='工作项视图';

-- 4. 历史数据回填
UPDATE `pmhub_project_task`
SET `work_item_type` = 'TASK'
WHERE `work_item_type` IS NULL OR `work_item_type` = '';

UPDATE `pmhub_project_task` t
    JOIN (SELECT `id`,
                 ROW_NUMBER() OVER (PARTITION BY `project_id` ORDER BY `created_time`, `id`) AS rn
          FROM `pmhub_project_task`
          WHERE `deleted` = 0) s ON t.`id` = s.`id`
    JOIN `pmhub_project` p ON p.`id` = t.`project_id`
SET t.`seq_no`     = s.rn,
    t.`identifier` = CONCAT(COALESCE(NULLIF(p.`prefix`, ''), 'ITEM'), '-', s.rn)
WHERE t.`seq_no` IS NULL;

UPDATE `pmhub_project`
SET `template_code` = 'GENERAL'
WHERE `template_code` IS NULL OR `template_code` = '';

-- 5. 隐藏已删除模块对应的菜单（项目评审 2136 / 统计分析 2170）
USE `pmhub-system`;
UPDATE `sys_menu`
SET `visible` = '1', `status` = '1'
WHERE `menu_id` IN (2136, 2170);