-- 监控中心：定时任务执行历史
-- 仅新增监控历史表，不修改现有业务表。
-- 本地/线上均按服务库分别执行；默认保留 30 天，可调整下方清理天数。

USE `pmhub-project`;

CREATE TABLE IF NOT EXISTS `mon_job_execution` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `service_name` varchar(64) NOT NULL COMMENT '服务名',
  `job_key` varchar(255) NOT NULL COMMENT '任务类全名.方法名',
  `job_class` varchar(255) DEFAULT NULL COMMENT '任务类名',
  `job_method` varchar(128) DEFAULT NULL COMMENT '任务方法名',
  `trigger_type` varchar(32) DEFAULT NULL COMMENT '触发方式：CRON/FIXED_DELAY/FIXED_RATE/UNKNOWN',
  `start_time` datetime(3) NOT NULL COMMENT '开始时间',
  `end_time` datetime(3) DEFAULT NULL COMMENT '结束时间',
  `duration_ms` bigint(20) DEFAULT NULL COMMENT '耗时（毫秒）',
  `status` varchar(16) NOT NULL COMMENT '执行状态：SUCCESS/FAIL',
  `error_message` varchar(2000) DEFAULT NULL COMMENT '异常摘要',
  `trace_id` varchar(64) DEFAULT NULL COMMENT '日志链路ID',
  PRIMARY KEY (`id`),
  KEY `idx_job_start` (`job_key`, `start_time`),
  KEY `idx_start_time` (`start_time`),
  KEY `idx_status_start` (`status`, `start_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='监控中心-定时任务执行历史';

-- 手动清理 30 天前历史；需要调整保留天数时修改 INTERVAL 后的数字。
-- DELETE FROM `mon_job_execution` WHERE `start_time` < DATE_SUB(NOW(3), INTERVAL 30 DAY);


USE `pmhub-workflow`;

CREATE TABLE IF NOT EXISTS `mon_job_execution` (
  `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '主键',
  `service_name` varchar(64) NOT NULL COMMENT '服务名',
  `job_key` varchar(255) NOT NULL COMMENT '任务类全名.方法名',
  `job_class` varchar(255) DEFAULT NULL COMMENT '任务类名',
  `job_method` varchar(128) DEFAULT NULL COMMENT '任务方法名',
  `trigger_type` varchar(32) DEFAULT NULL COMMENT '触发方式：CRON/FIXED_DELAY/FIXED_RATE/UNKNOWN',
  `start_time` datetime(3) NOT NULL COMMENT '开始时间',
  `end_time` datetime(3) DEFAULT NULL COMMENT '结束时间',
  `duration_ms` bigint(20) DEFAULT NULL COMMENT '耗时（毫秒）',
  `status` varchar(16) NOT NULL COMMENT '执行状态：SUCCESS/FAIL',
  `error_message` varchar(2000) DEFAULT NULL COMMENT '异常摘要',
  `trace_id` varchar(64) DEFAULT NULL COMMENT '日志链路ID',
  PRIMARY KEY (`id`),
  KEY `idx_job_start` (`job_key`, `start_time`),
  KEY `idx_start_time` (`start_time`),
  KEY `idx_status_start` (`status`, `start_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='监控中心-定时任务执行历史';

-- DELETE FROM `mon_job_execution` WHERE `start_time` < DATE_SUB(NOW(3), INTERVAL 30 DAY);
