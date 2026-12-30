-- =====================================================================
-- 通知功能重构・阶段 0 结构变更脚本（可重复执行）
-- 日期：2026-12-23
-- 涉及库：pmhub-workflow
-- 说明：
--   1. 删除 pmhub_notify_outbox.msg_key 及 uk_msg_key；
--   2. 删除 pmhub_notify_message.send_status、retry_count 及 idx_retry；
--   3. 执行前请先执行 2026-12-23-notify-redesign-backup.sql 完成备份。
-- =====================================================================

USE `pmhub-workflow`;

DROP PROCEDURE IF EXISTS `pmhub_drop_index_if_exists`;
DROP PROCEDURE IF EXISTS `pmhub_drop_column_if_exists`;

DELIMITER $$
CREATE PROCEDURE `pmhub_drop_index_if_exists`(IN p_table VARCHAR(64), IN p_index VARCHAR(64))
BEGIN
    IF EXISTS (
        SELECT 1
        FROM information_schema.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = p_table
          AND INDEX_NAME = p_index
    ) THEN
        SET @pmhub_ddl = CONCAT('ALTER TABLE `', p_table, '` DROP INDEX `', p_index, '`');
        PREPARE pmhub_stmt FROM @pmhub_ddl;
        EXECUTE pmhub_stmt;
        DEALLOCATE PREPARE pmhub_stmt;
    END IF;
END$$

CREATE PROCEDURE `pmhub_drop_column_if_exists`(IN p_table VARCHAR(64), IN p_column VARCHAR(64))
BEGIN
    IF EXISTS (
        SELECT 1
        FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = p_table
          AND COLUMN_NAME = p_column
    ) THEN
        SET @pmhub_ddl = CONCAT('ALTER TABLE `', p_table, '` DROP COLUMN `', p_column, '`');
        PREPARE pmhub_stmt FROM @pmhub_ddl;
        EXECUTE pmhub_stmt;
        DEALLOCATE PREPARE pmhub_stmt;
    END IF;
END$$
DELIMITER ;

-- 发件箱：先删唯一索引，再删幂等键字段
CALL `pmhub_drop_index_if_exists`('pmhub_notify_outbox', 'uk_msg_key');
CALL `pmhub_drop_column_if_exists`('pmhub_notify_outbox', 'msg_key');

-- 站内通知：删除不参与发送重试的冗余字段和索引
CALL `pmhub_drop_index_if_exists`('pmhub_notify_message', 'idx_retry');
CALL `pmhub_drop_column_if_exists`('pmhub_notify_message', 'send_status');
CALL `pmhub_drop_column_if_exists`('pmhub_notify_message', 'retry_count');

DROP PROCEDURE IF EXISTS `pmhub_drop_index_if_exists`;
DROP PROCEDURE IF EXISTS `pmhub_drop_column_if_exists`;