-- =====================================================================
-- 通知功能重构・阶段 0 备份脚本（可重复执行）
-- 日期：2026-12-23
-- 涉及库：pmhub-workflow
-- 说明：首次执行时备份通知两张表；备份表已有数据时不覆盖。
-- =====================================================================

USE `pmhub-workflow`;

DROP PROCEDURE IF EXISTS `pmhub_notify_backup_table_once`;

DELIMITER $$
CREATE PROCEDURE `pmhub_notify_backup_table_once`(IN p_table VARCHAR(64))
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM information_schema.TABLES
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = CONCAT(p_table, '_bak_20261223')
    ) THEN
        SET @pmhub_ddl = CONCAT('CREATE TABLE `', p_table, '_bak_20261223` LIKE `', p_table, '`');
        PREPARE pmhub_stmt FROM @pmhub_ddl;
        EXECUTE pmhub_stmt;
        DEALLOCATE PREPARE pmhub_stmt;
    END IF;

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

CALL `pmhub_notify_backup_table_once`('pmhub_notify_message');
CALL `pmhub_notify_backup_table_once`('pmhub_notify_outbox');

DROP PROCEDURE IF EXISTS `pmhub_notify_backup_table_once`;