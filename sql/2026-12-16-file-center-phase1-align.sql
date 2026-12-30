-- =====================================================================
-- 文件中心阶段 1：已建库结构增量对齐
-- 日期：2026-12-16
-- 说明：本机早期脚本使用 version 列且缺少 original_name；全新库直接执行
--       2026-12-16-file-center.sql 即可，本脚本仅用于已执行过旧版结构的本地库。
-- =====================================================================

USE `pmhub-project`;

ALTER TABLE `pmhub_project_file`
    ADD COLUMN `original_name` VARCHAR(255) NOT NULL DEFAULT ''
        COMMENT '上传时的原始文件名（清洗后）' AFTER `id`;

UPDATE `pmhub_project_file`
SET `original_name` = `file_name`
WHERE `original_name` = '';

ALTER TABLE `pmhub_project_file`
    CHANGE COLUMN `version` `version_no` INT NOT NULL DEFAULT 1
        COMMENT '文件族内版本号';

ALTER TABLE `pmhub_project_file`
    DROP INDEX `idx_group_version`,
    ADD INDEX `idx_group_version` (`group_id`, `version_no`);
