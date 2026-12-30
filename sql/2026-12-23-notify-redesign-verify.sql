-- =====================================================================
-- 通知功能重构・阶段 0 校验脚本（只读）
-- 用法：mysql -e "source C:/pmhub/sql/2026-12-23-notify-redesign-verify.sql"
-- 期望：所有检查行 status = PASS
-- =====================================================================

USE `pmhub-workflow`;

-- 1. 备份表存在且非空
SELECT 'backup_tables' AS check_name,
       CONCAT('message_bak=', (SELECT COUNT(*) FROM pmhub_notify_message_bak_20261223),
              ',outbox_bak=', (SELECT COUNT(*) FROM pmhub_notify_outbox_bak_20261223)) AS actual_value,
       IF((SELECT COUNT(*) FROM pmhub_notify_message_bak_20261223) > 0
          AND (SELECT COUNT(*) FROM pmhub_notify_outbox_bak_20261223) > 0, 'PASS', 'FAIL') AS status;

-- 2. 禁止字段已删除
SELECT 'removed_columns' AS check_name,
       COUNT(*) AS remaining_count,
       IF(COUNT(*) = 0, 'PASS', 'FAIL') AS status
FROM (
    SELECT 'pmhub_notify_outbox' t, 'msg_key' c UNION ALL
    SELECT 'pmhub_notify_message', 'send_status' UNION ALL
    SELECT 'pmhub_notify_message', 'retry_count'
) forbidden
JOIN information_schema.COLUMNS col
  ON col.TABLE_SCHEMA = 'pmhub-workflow'
 AND col.TABLE_NAME = forbidden.t
 AND col.COLUMN_NAME = forbidden.c;

-- 3. 禁止索引已删除
SELECT 'removed_indexes' AS check_name,
       COUNT(*) AS remaining_count,
       IF(COUNT(*) = 0, 'PASS', 'FAIL') AS status
FROM (
    SELECT 'pmhub_notify_outbox' t, 'uk_msg_key' i UNION ALL
    SELECT 'pmhub_notify_message', 'idx_retry'
) forbidden
JOIN information_schema.STATISTICS idx
  ON idx.TABLE_SCHEMA = 'pmhub-workflow'
 AND idx.TABLE_NAME = forbidden.t
 AND idx.INDEX_NAME = forbidden.i;

-- 4. 目标字段齐全
SELECT 'required_columns' AS check_name,
       COUNT(*) AS missing_count,
       IF(COUNT(*) = 0, 'PASS', 'FAIL') AS status
FROM (
    SELECT 'pmhub_notify_message' t, 'id' c UNION ALL
    SELECT 'pmhub_notify_message', 'user_id' UNION ALL
    SELECT 'pmhub_notify_message', 'title' UNION ALL
    SELECT 'pmhub_notify_message', 'content' UNION ALL
    SELECT 'pmhub_notify_message', 'biz_type' UNION ALL
    SELECT 'pmhub_notify_message', 'biz_id' UNION ALL
    SELECT 'pmhub_notify_message', 'read_flag' UNION ALL
    SELECT 'pmhub_notify_message', 'created_time' UNION ALL
    SELECT 'pmhub_notify_message', 'read_time' UNION ALL
    SELECT 'pmhub_notify_outbox', 'id' UNION ALL
    SELECT 'pmhub_notify_outbox', 'biz_type' UNION ALL
    SELECT 'pmhub_notify_outbox', 'biz_id' UNION ALL
    SELECT 'pmhub_notify_outbox', 'round' UNION ALL
    SELECT 'pmhub_notify_outbox', 'channel' UNION ALL
    SELECT 'pmhub_notify_outbox', 'receiver_id' UNION ALL
    SELECT 'pmhub_notify_outbox', 'receiver_name' UNION ALL
    SELECT 'pmhub_notify_outbox', 'receiver_addr' UNION ALL
    SELECT 'pmhub_notify_outbox', 'title' UNION ALL
    SELECT 'pmhub_notify_outbox', 'content' UNION ALL
    SELECT 'pmhub_notify_outbox', 'status' UNION ALL
    SELECT 'pmhub_notify_outbox', 'retry_count' UNION ALL
    SELECT 'pmhub_notify_outbox', 'next_time' UNION ALL
    SELECT 'pmhub_notify_outbox', 'error_msg' UNION ALL
    SELECT 'pmhub_notify_outbox', 'sent_time' UNION ALL
    SELECT 'pmhub_notify_outbox', 'created_time' UNION ALL
    SELECT 'pmhub_notify_outbox', 'updated_time'
) req
LEFT JOIN information_schema.COLUMNS col
       ON col.TABLE_SCHEMA = 'pmhub-workflow'
      AND col.TABLE_NAME = req.t
      AND col.COLUMN_NAME = req.c
WHERE col.COLUMN_NAME IS NULL;

-- 5. 目标索引齐全
SELECT 'required_indexes' AS check_name,
       COUNT(*) AS missing_count,
       IF(COUNT(*) = 0, 'PASS', 'FAIL') AS status
FROM (
    SELECT 'pmhub_notify_message' t, 'PRIMARY' i UNION ALL
    SELECT 'pmhub_notify_message', 'idx_user' UNION ALL
    SELECT 'pmhub_notify_outbox', 'PRIMARY' UNION ALL
    SELECT 'pmhub_notify_outbox', 'idx_scan' UNION ALL
    SELECT 'pmhub_notify_outbox', 'idx_biz'
) req
LEFT JOIN information_schema.STATISTICS idx
       ON idx.TABLE_SCHEMA = 'pmhub-workflow'
      AND idx.TABLE_NAME = req.t
      AND idx.INDEX_NAME = req.i
WHERE idx.INDEX_NAME IS NULL;

-- 6. 当前表仍可正常查询，历史数据保留
SELECT 'data_readable' AS check_name,
       CONCAT('message=', (SELECT COUNT(*) FROM pmhub_notify_message),
              ',outbox=', (SELECT COUNT(*) FROM pmhub_notify_outbox)) AS actual_value,
       IF((SELECT COUNT(*) FROM pmhub_notify_message) >= (SELECT COUNT(*) FROM pmhub_notify_message_bak_20261223)
          AND (SELECT COUNT(*) FROM pmhub_notify_outbox) >= (SELECT COUNT(*) FROM pmhub_notify_outbox_bak_20261223),
          'PASS', 'FAIL') AS status;