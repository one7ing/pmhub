-- 2026-12-18 测试管理补齐：计划属性（测试阶段选项 + 自定义属性）
-- 幂等，可重复执行：mysql -uroot -p123456 -D pmhub-project < sql/2026-12-18-test-plan-property.sql
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS `tc_plan_property` (
  `id` varchar(64) NOT NULL,
  `prop_key` varchar(64) NOT NULL COMMENT '系统属性固定 stage；自定义以 custom_ 开头',
  `name` varchar(64) NOT NULL COMMENT '属性名称',
  `prop_type` varchar(16) NOT NULL DEFAULT 'TEXT' COMMENT 'SELECT/TEXT/NUMBER',
  `options_json` text COMMENT '[{value,label}]，仅 SELECT 使用',
  `system_flag` tinyint(1) NOT NULL DEFAULT '0' COMMENT '1=内置系统属性',
  `required` tinyint(1) NOT NULL DEFAULT '0',
  `enabled` tinyint(1) NOT NULL DEFAULT '1',
  `sort_no` int NOT NULL DEFAULT '0',
  `deleted` tinyint(1) NOT NULL DEFAULT '0',
  `created_by` varchar(64) DEFAULT NULL,
  `created_time` datetime DEFAULT NULL,
  `updated_by` varchar(64) DEFAULT NULL,
  `updated_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_prop_key` (`prop_key`),
  KEY `idx_deleted_sort` (`deleted`,`sort_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='测试-计划属性定义';

CREATE TABLE IF NOT EXISTS `tc_plan_property_value` (
  `id` varchar(64) NOT NULL,
  `plan_id` varchar(64) NOT NULL,
  `property_id` varchar(64) NOT NULL,
  `value_text` text,
  `created_time` datetime DEFAULT NULL,
  `updated_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_plan_property` (`plan_id`,`property_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='测试-计划自定义属性值';

INSERT IGNORE INTO `tc_plan_property`
(`id`,`prop_key`,`name`,`prop_type`,`options_json`,`system_flag`,`required`,`enabled`,`sort_no`,`deleted`,`created_by`,`created_time`,`updated_by`,`updated_time`) VALUES
('prop_plan_stage','stage','测试阶段','SELECT',
 '[{"value":"UNIT","label":"单元测试"},{"value":"INTEGRATION","label":"集成测试"},{"value":"SYSTEM","label":"系统测试"},{"value":"RELEASE","label":"验收测试"},{"value":"REGRESSION","label":"回归测试"}]',
 1,1,1,1,0,'system',NOW(),'system',NOW());