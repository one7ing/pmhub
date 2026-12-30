-- 2026-12-18 测试管理对齐 ONES 改造脚本（幂等）
-- 1. 新建 10 张表：tc_library / tc_library_favorite / tc_library_permission / tc_case_property /
--    tc_case_property_config / tc_case_property_value / tc_plan_config / tc_plan_permission /
--    tc_work_item_link / tc_report_template
-- 2. 既有 tc_case / tc_module 按 project_id 生成团队用例库并回填 library_id，然后去掉 project_id
-- 3. tc_plan 负责人多选、tc_plan_case 执行备注与执行人、tc_report 模板字段
-- 4. 重复执行不报错；执行：mysql -uroot -p123456 -D pmhub-project < sql/2026-12-18-test-module-align.sql
-- 5. 线上只执行本 SQL 脚本，代码随发布上线

SET NAMES utf8mb4;

-- ============================================================
-- 1. 新建表
-- ============================================================

CREATE TABLE IF NOT EXISTS `tc_library` (
  `id` varchar(64) NOT NULL,
  `name` varchar(120) NOT NULL COMMENT '用例库名称，团队内唯一',
  `property_config_id` varchar(64) NOT NULL DEFAULT 'cfg_default' COMMENT '用例属性配置',
  `deleted` tinyint(1) NOT NULL DEFAULT '0',
  `created_by` varchar(64) DEFAULT NULL,
  `created_time` datetime DEFAULT NULL,
  `updated_by` varchar(64) DEFAULT NULL,
  `updated_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_library_deleted` (`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='测试-团队共享用例库';

CREATE TABLE IF NOT EXISTS `tc_library_favorite` (
  `id` varchar(64) NOT NULL,
  `library_id` varchar(64) NOT NULL,
  `user_id` bigint NOT NULL,
  `created_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_lib_user` (`library_id`,`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='测试-用例库星标收藏';

CREATE TABLE IF NOT EXISTS `tc_library_permission` (
  `id` varchar(64) NOT NULL,
  `library_id` varchar(64) NOT NULL,
  `perm_code` varchar(32) NOT NULL COMMENT 'VIEW/CREATE/EDIT/DELETE/MANAGE_MODULE',
  `subject_type` varchar(16) NOT NULL COMMENT 'ROLE/USER',
  `subject_id` varchar(64) NOT NULL,
  `subject_name` varchar(64) DEFAULT NULL,
  `created_by` varchar(64) DEFAULT NULL,
  `created_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_library` (`perm_code`,`library_id`),
  KEY `idx_subject` (`subject_type`,`subject_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='测试-用例库权限授权';

CREATE TABLE IF NOT EXISTS `tc_case_property` (
  `id` varchar(64) NOT NULL,
  `prop_key` varchar(64) NOT NULL COMMENT '系统属性固定 key；自定义以 c_ 开头',
  `name` varchar(64) NOT NULL,
  `prop_type` varchar(16) NOT NULL COMMENT 'TEXT/LONGTEXT/RICHTEXT/USER/SELECT/MULTI_SELECT/DATETIME/NUMBER/SYSTEM',
  `options_json` text COMMENT '[{value,label}]',
  `system_flag` tinyint(1) NOT NULL DEFAULT '0',
  `required` tinyint(1) NOT NULL DEFAULT '0',
  `sort_no` int NOT NULL DEFAULT '0',
  `enabled` tinyint(1) NOT NULL DEFAULT '1',
  `deleted` tinyint(1) NOT NULL DEFAULT '0',
  `created_by` varchar(64) DEFAULT NULL,
  `created_time` datetime DEFAULT NULL,
  `updated_by` varchar(64) DEFAULT NULL,
  `updated_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_prop_key` (`prop_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='测试-用例属性定义';

CREATE TABLE IF NOT EXISTS `tc_case_property_config` (
  `id` varchar(64) NOT NULL,
  `name` varchar(64) NOT NULL,
  `property_ids_json` text COMMENT '属性 ID 数组，顺序即展示顺序',
  `system_flag` tinyint(1) NOT NULL DEFAULT '0' COMMENT '1=内置默认配置',
  `deleted` tinyint(1) NOT NULL DEFAULT '0',
  `created_by` varchar(64) DEFAULT NULL,
  `created_time` datetime DEFAULT NULL,
  `updated_by` varchar(64) DEFAULT NULL,
  `updated_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='测试-用例属性配置';

CREATE TABLE IF NOT EXISTS `tc_case_property_value` (
  `id` varchar(64) NOT NULL,
  `case_id` varchar(64) NOT NULL,
  `property_id` varchar(64) NOT NULL,
  `value_text` text,
  PRIMARY KEY (`id`),
  KEY `idx_case` (`case_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='测试-用例自定义属性值';

CREATE TABLE IF NOT EXISTS `tc_plan_config` (
  `id` varchar(64) NOT NULL,
  `scope` varchar(16) NOT NULL COMMENT 'PROJECT 项目默认 / PLAN 计划级',
  `project_id` varchar(64) DEFAULT NULL,
  `plan_id` varchar(64) DEFAULT NULL,
  `require_json` text COMMENT '执行配置必填矩阵',
  `updated_by` varchar(64) DEFAULT NULL,
  `updated_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_plan` (`plan_id`),
  KEY `idx_project` (`project_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='测试-执行配置';

CREATE TABLE IF NOT EXISTS `tc_plan_permission` (
  `id` varchar(64) NOT NULL,
  `plan_id` varchar(64) NOT NULL,
  `subject_type` varchar(16) NOT NULL COMMENT 'ROLE/USER',
  `subject_id` varchar(64) NOT NULL,
  `subject_name` varchar(64) DEFAULT NULL,
  `created_by` varchar(64) DEFAULT NULL,
  `created_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_plan` (`plan_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='测试-计划查看和编辑授权';

CREATE TABLE IF NOT EXISTS `tc_work_item_link` (
  `id` varchar(64) NOT NULL,
  `biz_type` varchar(24) NOT NULL COMMENT 'CASE/PLAN_CASE_RESULT',
  `biz_id` varchar(64) NOT NULL,
  `work_item_id` varchar(64) NOT NULL,
  `work_item_type` varchar(16) NOT NULL COMMENT 'REQUIREMENT/TASK/BUG',
  `created_by` varchar(64) DEFAULT NULL,
  `created_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_biz` (`biz_type`,`biz_id`,`work_item_id`),
  KEY `idx_work_item` (`work_item_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='测试-关联项目工作项/缺陷';

CREATE TABLE IF NOT EXISTS `tc_report_template` (
  `id` varchar(64) NOT NULL,
  `name` varchar(120) NOT NULL,
  `is_default` tinyint(1) NOT NULL DEFAULT '0',
  `components_json` longtext,
  `deleted` tinyint(1) NOT NULL DEFAULT '0',
  `created_by` varchar(64) DEFAULT NULL,
  `created_time` datetime DEFAULT NULL,
  `updated_by` varchar(64) DEFAULT NULL,
  `updated_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='测试-报告模板';

-- ============================================================
-- 2. 初始化字典数据
-- ============================================================

INSERT IGNORE INTO `tc_case_property`
(`id`,`prop_key`,`name`,`prop_type`,`options_json`,`system_flag`,`required`,`sort_no`,`enabled`,`deleted`,`created_by`,`created_time`,`updated_by`,`updated_time`) VALUES
('prop_sys_name','name','用例名称','SYSTEM',NULL,1,1,1,1,0,'system',NOW(),'system',NOW()),
('prop_sys_priority','priority','优先级','SELECT','[{"value":"P0","label":"P0"},{"value":"P1","label":"P1"},{"value":"P2","label":"P2"},{"value":"P3","label":"P3"}]',1,1,2,1,0,'system',NOW(),'system',NOW()),
('prop_sys_caseType','caseType','用例类型','SELECT','[{"value":"FUNC","label":"功能"},{"value":"API","label":"接口"},{"value":"PERF","label":"性能"},{"value":"COMPAT","label":"兼容"}]',1,1,3,1,0,'system',NOW(),'system',NOW()),
('prop_sys_maintainer','maintainer','维护人','USER',NULL,1,1,4,1,0,'system',NOW(),'system',NOW()),
('prop_sys_precondition','precondition','前置条件','LONGTEXT',NULL,1,0,5,1,0,'system',NOW(),'system',NOW()),
('prop_sys_remark','remark','备注','RICHTEXT',NULL,1,0,6,1,0,'system',NOW(),'system',NOW()),
('prop_sys_caseNo','caseNo','编号','SYSTEM',NULL,1,0,7,1,0,'system',NOW(),'system',NOW()),
('prop_sys_library','library','所属用例库','SYSTEM',NULL,1,0,8,1,0,'system',NOW(),'system',NOW()),
('prop_sys_module','module','所属模块','SYSTEM',NULL,1,0,9,1,0,'system',NOW(),'system',NOW()),
('prop_sys_createdTime','createdTime','创建时间','SYSTEM',NULL,1,0,10,1,0,'system',NOW(),'system',NOW()),
('prop_sys_updatedTime','updatedTime','更新时间','SYSTEM',NULL,1,0,11,1,0,'system',NOW(),'system',NOW());

INSERT IGNORE INTO `tc_case_property_config`
(`id`,`name`,`property_ids_json`,`system_flag`,`deleted`,`created_by`,`created_time`,`updated_by`,`updated_time`) VALUES
('cfg_default','默认配置','["prop_sys_name","prop_sys_priority","prop_sys_caseType","prop_sys_maintainer","prop_sys_precondition","prop_sys_remark","prop_sys_caseNo","prop_sys_library","prop_sys_module","prop_sys_createdTime","prop_sys_updatedTime"]',1,0,'system',NOW(),'system',NOW());

INSERT IGNORE INTO `tc_report_template`
(`id`,`name`,`is_default`,`components_json`,`deleted`,`created_by`,`created_time`,`updated_by`,`updated_time`) VALUES
('tpl_default','默认模板',1,'[{"type":"OVERVIEW","title":"概览"},{"type":"CASE_RESULT_DIST","title":"测试用例结果分布"},{"type":"CASE_MODULE_DIST","title":"测试用例所属模块分布"},{"type":"DEFECT_PRIORITY_DIST","title":"缺陷优先级分布"},{"type":"DEFECT_LIST","title":"关联缺陷列表"},{"type":"RICH_TEXT","title":"总结","content":""}]',0,'system',NOW(),'system',NOW());

-- ============================================================
-- 3. 幂等辅助存储过程
-- ============================================================

DROP PROCEDURE IF EXISTS `pmhub_add_col`;
DROP PROCEDURE IF EXISTS `pmhub_drop_col`;
DROP PROCEDURE IF EXISTS `pmhub_add_index`;
DROP PROCEDURE IF EXISTS `pmhub_drop_index`;
DROP PROCEDURE IF EXISTS `pmhub_migrate_test_library`;

DELIMITER $$

CREATE PROCEDURE `pmhub_add_col`(IN p_table VARCHAR(64), IN p_col VARCHAR(64), IN p_ddl VARCHAR(500))
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                 WHERE table_schema = DATABASE() AND table_name = p_table AND column_name = p_col) THEN
    SET @ddl = CONCAT('ALTER TABLE `', p_table, '` ADD COLUMN ', p_ddl);
    PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
  END IF;
END$$

CREATE PROCEDURE `pmhub_drop_col`(IN p_table VARCHAR(64), IN p_col VARCHAR(64))
BEGIN
  IF EXISTS (SELECT 1 FROM information_schema.columns
             WHERE table_schema = DATABASE() AND table_name = p_table AND column_name = p_col) THEN
    SET @ddl = CONCAT('ALTER TABLE `', p_table, '` DROP COLUMN `', p_col, '`');
    PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
  END IF;
END$$

CREATE PROCEDURE `pmhub_add_index`(IN p_table VARCHAR(64), IN p_index VARCHAR(64), IN p_cols VARCHAR(300))
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.statistics
                 WHERE table_schema = DATABASE() AND table_name = p_table AND index_name = p_index) THEN
    SET @ddl = CONCAT('ALTER TABLE `', p_table, '` ADD INDEX `', p_index, '` (', p_cols, ')');
    PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
  END IF;
END$$

CREATE PROCEDURE `pmhub_drop_index`(IN p_table VARCHAR(64), IN p_index VARCHAR(64))
BEGIN
  IF EXISTS (SELECT 1 FROM information_schema.statistics
             WHERE table_schema = DATABASE() AND table_name = p_table AND index_name = p_index) THEN
    SET @ddl = CONCAT('ALTER TABLE `', p_table, '` DROP INDEX `', p_index, '`');
    PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
  END IF;
END$$

CREATE PROCEDURE `pmhub_migrate_test_library`()
BEGIN
  -- 按 tc_case / tc_module 的 project_id 生成用例库
  IF EXISTS (SELECT 1 FROM information_schema.columns
             WHERE table_schema = DATABASE() AND table_name = 'tc_case' AND column_name = 'project_id') THEN
    INSERT IGNORE INTO `tc_library` (`id`,`name`,`property_config_id`,`deleted`,`created_by`,`created_time`,`updated_by`,`updated_time`)
    SELECT CONCAT('lib_', LEFT(MD5(t.project_id), 24)),
           CONCAT(COALESCE(NULLIF(p.project_name, ''), t.project_id), '-用例库'),
           'cfg_default', 0, 'system', NOW(), 'system', NOW()
    FROM (SELECT project_id FROM `tc_case`
          UNION
          SELECT project_id FROM `tc_module`) t
    LEFT JOIN `pmhub_project` p ON p.id = t.project_id
    WHERE t.project_id IS NOT NULL AND t.project_id <> '';
  END IF;

  IF NOT EXISTS (SELECT 1 FROM `tc_library`) THEN
    INSERT INTO `tc_library` (`id`,`name`,`property_config_id`,`deleted`,`created_by`,`created_time`,`updated_by`,`updated_time`)
    VALUES ('lib_default','默认用例库','cfg_default',0,'system',NOW(),'system',NOW());
  END IF;

  -- 回填用例与模块的 library_id
  IF EXISTS (SELECT 1 FROM information_schema.columns
             WHERE table_schema = DATABASE() AND table_name = 'tc_case' AND column_name = 'project_id') THEN
    UPDATE `tc_case` c
    SET c.library_id = CONCAT('lib_', LEFT(MD5(c.project_id), 24))
    WHERE (c.library_id IS NULL OR c.library_id = '')
      AND EXISTS (SELECT 1 FROM `tc_library` l WHERE l.id = CONCAT('lib_', LEFT(MD5(c.project_id), 24)));
  END IF;

  IF EXISTS (SELECT 1 FROM information_schema.columns
             WHERE table_schema = DATABASE() AND table_name = 'tc_module' AND column_name = 'project_id') THEN
    UPDATE `tc_module` m
    SET m.library_id = CONCAT('lib_', LEFT(MD5(m.project_id), 24))
    WHERE (m.library_id IS NULL OR m.library_id = '')
      AND EXISTS (SELECT 1 FROM `tc_library` l WHERE l.id = CONCAT('lib_', LEFT(MD5(m.project_id), 24)));
  END IF;

  -- 兜底：仍为空的历史数据归到默认用例库
  UPDATE `tc_case` SET library_id = 'lib_default' WHERE library_id IS NULL OR library_id = '';
  UPDATE `tc_module` SET library_id = 'lib_default' WHERE library_id IS NULL OR library_id = '';
END$$

DELIMITER ;

-- ============================================================
-- 4. 字段变更（先加列，再回填，再删旧列）
-- ============================================================

CALL pmhub_add_col('tc_module', 'library_id', '`library_id` varchar(64) DEFAULT NULL COMMENT ''所属用例库'' AFTER `id`');
CALL pmhub_add_col('tc_case', 'library_id', '`library_id` varchar(64) DEFAULT NULL COMMENT ''所属用例库'' AFTER `id`');
CALL pmhub_add_col('tc_case', 'deleted_by', '`deleted_by` varchar(64) DEFAULT NULL COMMENT ''删除人'' AFTER `deleted`');
CALL pmhub_add_col('tc_case', 'deleted_time', '`deleted_time` datetime DEFAULT NULL COMMENT ''删除时间'' AFTER `deleted_by`');
CALL pmhub_add_col('tc_plan', 'owner_ids', '`owner_ids` varchar(500) DEFAULT NULL COMMENT ''负责人 ID JSON 数组'' AFTER `owner_name`');
CALL pmhub_add_col('tc_plan', 'owner_names', '`owner_names` varchar(500) DEFAULT NULL COMMENT ''负责人展示名（顿号分隔）'' AFTER `owner_ids`');
CALL pmhub_add_col('tc_plan_case', 'result_remark', '`result_remark` varchar(2000) DEFAULT NULL COMMENT ''执行结果备注'' AFTER `remark`');
CALL pmhub_add_col('tc_plan_case', 'executed_by_id', '`executed_by_id` bigint DEFAULT NULL COMMENT ''实际执行人 ID'' AFTER `result_remark`');
CALL pmhub_add_col('tc_plan_case', 'executed_by_name', '`executed_by_name` varchar(64) DEFAULT NULL COMMENT ''实际执行人'' AFTER `executed_by_id`');
CALL pmhub_add_col('tc_report', 'template_id', '`template_id` varchar(64) DEFAULT NULL COMMENT ''报告模板'' AFTER `project_id`');

-- remark 由 varchar(2000) 扩为 text（幂等：已是 text 时不改）
SET @remarkType = (SELECT DATA_TYPE FROM information_schema.columns
                   WHERE table_schema = DATABASE() AND table_name = 'tc_case' AND column_name = 'remark');
SET @ddl = IF(@remarkType IS NOT NULL AND @remarkType <> 'text',
              'ALTER TABLE `tc_case` MODIFY COLUMN `remark` text', 'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

-- 回填用例库
CALL pmhub_migrate_test_library();

-- 负责人多选回填
UPDATE `tc_plan`
SET owner_ids = CONCAT('["', owner_id, '"]'), owner_names = owner_name
WHERE (owner_ids IS NULL OR owner_ids = '') AND owner_id IS NOT NULL;

-- 存量报告置默认模板
UPDATE `tc_report` SET template_id = 'tpl_default' WHERE template_id IS NULL OR template_id = '';

-- 索引调整
CALL pmhub_add_index('tc_module', 'idx_library_module', '`library_id`,`parent_id`,`deleted`,`sort_no`');
CALL pmhub_add_index('tc_case', 'idx_library_module', '`library_id`,`module_id`,`deleted`');
CALL pmhub_add_index('tc_library_permission', 'idx_library', '`perm_code`,`library_id`');
CALL pmhub_add_index('tc_library_permission', 'idx_subject', '`subject_type`,`subject_id`');
CALL pmhub_add_index('tc_work_item_link', 'uk_biz', '`biz_type`,`biz_id`,`work_item_id`');

-- 唯一键切换：tc_case 由 (project_id, case_no) 改为 (library_id, case_no)
CALL pmhub_add_index('tc_case', 'uk_library_no', '`library_id`,`case_no`');
CALL pmhub_drop_index('tc_case', 'uk_project_no');
CALL pmhub_drop_index('tc_case', 'idx_project_module');
CALL pmhub_drop_index('tc_module', 'idx_project');

-- 删旧列
CALL pmhub_drop_col('tc_module', 'project_id');
CALL pmhub_drop_col('tc_case', 'project_id');

DROP PROCEDURE IF EXISTS `pmhub_add_col`;
DROP PROCEDURE IF EXISTS `pmhub_drop_col`;
DROP PROCEDURE IF EXISTS `pmhub_add_index`;
DROP PROCEDURE IF EXISTS `pmhub_drop_index`;
DROP PROCEDURE IF EXISTS `pmhub_migrate_test_library`;