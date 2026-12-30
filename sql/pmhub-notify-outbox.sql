-- ============================================================
-- 外部通知发件箱（Transactional Outbox / Polling Publisher）
--
-- 解决的是"审批写库成功、邮件却没发出去"这类双写不一致：
-- 把"要发的通知"跟业务数据写进同一个事务，再由定时任务去交付。
-- 投递方式用的是轮询表（Polling Publisher），不依赖 MQ。
--
-- 为什么不用 pmhub_notify_message 那张表：
--   那张是站内信，必须同步写、必须立刻可见（用户刷新要看到红点）。
--   这张是外发渠道（邮件/钉钉），要重试、要能积压、失败可以丢，
--   两者的可靠性和时效要求完全不同，混在一张表会互相牵制。
--
-- 执行库：pmhub-workflow（和 pmhub_apply 同库，才能做到同事务写）
-- 时间：2026-10-21
-- ============================================================

USE `pmhub-workflow`;

DROP TABLE IF EXISTS `pmhub_notify_outbox`;
CREATE TABLE `pmhub_notify_outbox` (
  `id`            bigint(20)   NOT NULL AUTO_INCREMENT COMMENT '主键',
  `msg_key`       varchar(160) NOT NULL COMMENT '幂等键：applyId:bizType:round:receiverId:channel，防同一事件重复入队',
  `biz_type`      varchar(32)  NOT NULL COMMENT '业务类型：APPLY_TODO 待办 / APPLY_REJECT 驳回 / APPLY_PASS 通过',
  `biz_id`        varchar(64)  DEFAULT NULL COMMENT '业务 id，这里是申报单 id，方便点进详情',
  `round`         int(11)      NOT NULL DEFAULT '1' COMMENT '申报单的第几轮，驳回重交会变，幂等键要带上',
  `channel`       varchar(16)  NOT NULL COMMENT '渠道编码：LOG 假渠道 / EMAIL / DINGTALK',
  `receiver_id`   bigint(20)   NOT NULL COMMENT '接收人 user_id',
  `receiver_name` varchar(64)  DEFAULT NULL COMMENT '接收人姓名快照，看板展示用',
  `receiver_addr` varchar(128) DEFAULT NULL COMMENT '收件地址快照（邮箱/钉钉 id）。为空时发送前解析并回填',
  `title`         varchar(200) NOT NULL COMMENT '标题',
  `content`       varchar(2000) NOT NULL COMMENT '正文',
  `status`        tinyint(4)   NOT NULL DEFAULT '0' COMMENT '0 待发 / 1 已发 / 2 重试耗尽待人工 / 3 已跳过（无可用地址）',
  `retry_count`   int(11)      NOT NULL DEFAULT '0' COMMENT '已重试次数',
  `next_time`     datetime     DEFAULT NULL COMMENT '下次可发送时间，空表示立即可发。兼当租约：发送前推到未来',
  `error_msg`     varchar(500) DEFAULT NULL COMMENT '最后一次失败原因，原文截断后落库',
  `sent_time`     datetime     DEFAULT NULL COMMENT '实际发送成功时间',
  `created_time`  datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '入队时间',
  `updated_time`  datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_msg_key` (`msg_key`),
  KEY `idx_scan` (`status`, `next_time`),
  KEY `idx_biz` (`biz_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '外部通知发件箱';

-- ------------------------------------------------------------
-- 排查用：卡住超过 2 小时还发不出去的通知就是异常，应该恒为 0 行
-- ------------------------------------------------------------
-- SELECT id, msg_key, channel, receiver_id, retry_count, error_msg, created_time
--   FROM pmhub_notify_outbox
--  WHERE status = 0 AND created_time < DATE_SUB(NOW(), INTERVAL 2 HOUR)
--  ORDER BY created_time ASC;

-- ------------------------------------------------------------
-- 各状态分布，接监控指标用
-- ------------------------------------------------------------
-- SELECT status, COUNT(*) FROM pmhub_notify_outbox GROUP BY status;
