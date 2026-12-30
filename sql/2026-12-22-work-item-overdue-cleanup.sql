-- 工作项逾期能力下线：历史数据清理脚本
-- 执行时间：2026-12-22
-- 说明：
--   1. 工作项不再维护截止时间/结束时间，也不再有“已逾期(3)”状态；
--   2. 仅清理 pmhub_project_task，项目表 pmhub_project.close_end_time 不受影响；
--   3. pmhub_project_task_notify 中的历史工作项提醒保留只读，不删除历史数据；
--   4. 执行前请先备份：
--      mysqldump -uroot -p --default-character-set=utf8mb4 --no-tablespaces \
--        pmhub-project pmhub_project_task pmhub_project_task_notify \
--        > 2026-12-22-work-item-overdue-before.sql
--   5. 本脚本可重复执行（幂等）。

-- ============================================================
-- 清理前校验
-- ============================================================
SELECT '清理前-工作项总数' AS check_item, COUNT(*) AS check_value
FROM pmhub_project_task
WHERE deleted = 0;

SELECT '清理前-状态为已逾期(3)的工作项' AS check_item, COUNT(*) AS check_value
FROM pmhub_project_task
WHERE deleted = 0 AND status = 3;

SELECT '清理前-执行状态为已逾期(3)的工作项' AS check_item, COUNT(*) AS check_value
FROM pmhub_project_task
WHERE deleted = 0 AND execute_status = 3;

SELECT '清理前-带截止/结束时间的工作项' AS check_item, COUNT(*) AS check_value
FROM pmhub_project_task
WHERE deleted = 0 AND (close_time IS NOT NULL OR end_time IS NOT NULL);

SELECT '清理前-项目结束时间非空数' AS check_item, COUNT(*) AS check_value
FROM pmhub_project
WHERE deleted = 0 AND close_end_time IS NOT NULL;

-- ============================================================
-- 开始清理
-- ============================================================
START TRANSACTION;

-- 1. 历史 status = 3（已逾期）按进度回退为进行中(1)或未开始(0)
UPDATE pmhub_project_task
SET status = CASE WHEN task_process > 0 THEN 1 ELSE 0 END,
    updated_time = NOW()
WHERE deleted = 0
  AND status = 3;

-- 2. execute_status = 3 同步回退（与 status 保持同一套进度口径）
UPDATE pmhub_project_task
SET execute_status = CASE WHEN task_process > 0 THEN 1 ELSE 0 END,
    updated_time = NOW()
WHERE deleted = 0
  AND execute_status = 3;

-- 3. 清空工作项遗留的截止时间、结束时间（开始时间保留历史展示，不再参与业务判断）
UPDATE pmhub_project_task
SET close_time = NULL,
    end_time = NULL,
    updated_time = NOW()
WHERE deleted = 0
  AND (close_time IS NOT NULL OR end_time IS NOT NULL);

COMMIT;

-- ============================================================
-- 清理后校验
-- ============================================================
SELECT '清理后-工作项总数' AS check_item, COUNT(*) AS check_value
FROM pmhub_project_task
WHERE deleted = 0;

SELECT '清理后-状态为已逾期(3)的工作项' AS check_item, COUNT(*) AS check_value
FROM pmhub_project_task
WHERE deleted = 0 AND status = 3;

SELECT '清理后-执行状态为已逾期(3)的工作项' AS check_item, COUNT(*) AS check_value
FROM pmhub_project_task
WHERE deleted = 0 AND execute_status = 3;

SELECT '清理后-带截止/结束时间的工作项' AS check_item, COUNT(*) AS check_value
FROM pmhub_project_task
WHERE deleted = 0 AND (close_time IS NOT NULL OR end_time IS NOT NULL);

SELECT '清理后-项目结束时间非空数' AS check_item, COUNT(*) AS check_value
FROM pmhub_project
WHERE deleted = 0 AND close_end_time IS NOT NULL;

SELECT '清理后-已完成但进度非100的工作项' AS check_item, COUNT(*) AS check_value
FROM pmhub_project_task
WHERE deleted = 0 AND status = 2 AND task_process < 100;

-- 历史提醒记录确认：仅查询，不删除
SELECT '历史工作项提醒保留条数' AS check_item, COUNT(*) AS check_value
FROM pmhub_project_task_notify
WHERE notify_type IN ('TASK_NEAR', 'TASK_OVERDUE');

-- 回滚说明：
--   本次清理不删除字段，仅更新数据。
--   如需恢复，使用执行前备份文件导入 pmhub_project_task、pmhub_project_task_notify 两张表：
--   mysql -uroot -p pmhub-project < 2026-12-22-work-item-overdue-before.sql
--   （注意：备份导入会覆盖表内现有数据，仅在确认需要整体回滚时执行）