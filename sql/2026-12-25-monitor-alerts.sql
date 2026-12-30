-- 2026-12-25：监控告警持久化（monitor 独立库）
-- 说明：只新增 pmhub_monitor 库与两张告警表，不修改 pmhub-system / pmhub-project / pmhub-workflow 已有表。
-- 执行方式：mysql -u<user> -p < sql/2026-12-25-monitor-alerts.sql

CREATE DATABASE IF NOT EXISTS `pmhub_monitor`
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_general_ci;

USE `pmhub_monitor`;

-- 告警记录：一次从触发到恢复的生命周期；活动态 active_key 等于 alert_key，恢复后置 NULL
CREATE TABLE IF NOT EXISTS `mon_alert_record` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '告警ID',
  `alert_key` VARCHAR(191) NOT NULL COMMENT '规则+服务/实例/线程池唯一键',
  `active_key` VARCHAR(191) DEFAULT NULL COMMENT '活动态去重键：活动时等于alert_key，恢复时NULL',
  `level` VARCHAR(16) NOT NULL COMMENT '当前级别：URGENT紧急/ATTENTION关注',
  `trigger_level` VARCHAR(16) NOT NULL COMMENT '首次触发级别，用于24小时统计',
  `source_type` VARCHAR(32) NOT NULL COMMENT '来源：SERVICE/HEAP/THREAD_POOL',
  `metric_code` VARCHAR(64) NOT NULL COMMENT '规则编码',
  `metric_name` VARCHAR(64) NOT NULL COMMENT '告警项中文名',
  `service_name` VARCHAR(64) NOT NULL COMMENT '服务名',
  `service_label` VARCHAR(64) NOT NULL COMMENT '服务中文名',
  `instance_key` VARCHAR(128) DEFAULT NULL COMMENT '实例定位键',
  `pool_bean_name` VARCHAR(128) DEFAULT NULL COMMENT '线程池Bean名',
  `pool_business_name` VARCHAR(128) DEFAULT NULL COMMENT '线程池业务名',
  `target_name` VARCHAR(191) NOT NULL COMMENT '告警对象展示名',
  `current_value` VARCHAR(255) DEFAULT NULL COMMENT '当前值文案',
  `threshold_value` VARCHAR(255) DEFAULT NULL COMMENT '阈值文案',
  `message` VARCHAR(500) DEFAULT NULL COMMENT '告警说明',
  `advice` VARCHAR(500) DEFAULT NULL COMMENT '处理建议',
  `status` VARCHAR(16) NOT NULL COMMENT '状态：ACTIVE活动/RECOVERED已恢复',
  `handle_status` VARCHAR(16) NOT NULL COMMENT '处理状态：UNACKNOWLEDGED未确认/PROCESSING处理中/RECOVERED已恢复',
  `handler_id` BIGINT DEFAULT NULL COMMENT '处理人用户ID',
  `handler_name` VARCHAR(64) DEFAULT NULL COMMENT '处理人姓名',
  `handled_at` DATETIME(3) DEFAULT NULL COMMENT '点击处理时间',
  `triggered_at` DATETIME(3) NOT NULL COMMENT '首次触发时间',
  `last_seen_at` DATETIME(3) NOT NULL COMMENT '最近一次条件命中时间',
  `recovered_at` DATETIME(3) DEFAULT NULL COMMENT '自动恢复时间',
  `duration_seconds` BIGINT DEFAULT NULL COMMENT '持续秒数',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_active_key` (`active_key`),
  KEY `idx_status_triggered` (`status`, `triggered_at`),
  KEY `idx_triggered_at` (`triggered_at`),
  KEY `idx_service_triggered` (`service_name`, `triggered_at`),
  KEY `idx_recovered_at` (`recovered_at`),
  KEY `idx_handle_status` (`handle_status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='监控告警记录';

-- 告警渠道发送记录：每条告警每个通道只保留一条最新状态，提醒与重试在原行更新
CREATE TABLE IF NOT EXISTS `mon_alert_notify_record` (
  `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  `alert_id` BIGINT NOT NULL COMMENT '告警ID',
  `channel_code` VARCHAR(32) NOT NULL COMMENT '渠道编码：EMAIL/WECOM',
  `channel_name` VARCHAR(64) NOT NULL COMMENT '渠道中文名',
  `status` VARCHAR(16) NOT NULL COMMENT '发送状态：SENT/FAILED/SKIPPED',
  `target_summary` VARCHAR(255) DEFAULT NULL COMMENT '目标摘要（不存密钥）',
  `message` VARCHAR(500) DEFAULT NULL COMMENT '发送说明/失败原因',
  `retry_count` INT NOT NULL DEFAULT 0 COMMENT '连续失败次数',
  `last_attempt_at` DATETIME(3) DEFAULT NULL COMMENT '最近一次尝试时间',
  `sent_at` DATETIME(3) DEFAULT NULL COMMENT '最近一次成功时间',
  `next_retry_at` DATETIME(3) DEFAULT NULL COMMENT '下次失败重试时间',
  `created_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `updated_at` DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_alert_channel` (`alert_id`, `channel_code`),
  KEY `idx_next_retry` (`next_retry_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='监控告警渠道发送记录';