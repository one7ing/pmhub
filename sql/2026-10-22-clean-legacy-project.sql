-- ============================================================
-- 清理历史遗留项目数据
--
-- 背景：库里还留着原项目（企业研发语义）的种子项目，它们的 apply_no 为空，
-- 不是本次申报审批产生的，混在台账里语义不一致、也没人推进。
-- 保留口径：apply_no 非空 = 由审批通过后自动立项生成的真实数据。
--
-- 可重复执行（删完再跑一遍是空操作）。
-- 执行前备份：sql/backup/pmhub-project-before-clean-20261022.sql
-- ============================================================

USE `pmhub-project`;

DROP TEMPORARY TABLE IF EXISTS tmp_legacy_project;
CREATE TEMPORARY TABLE tmp_legacy_project (
    id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci PRIMARY KEY
);
INSERT INTO tmp_legacy_project
SELECT id FROM pmhub_project WHERE apply_no IS NULL OR apply_no = '';

DROP TEMPORARY TABLE IF EXISTS tmp_legacy_task;
CREATE TEMPORARY TABLE tmp_legacy_task (
    id VARCHAR(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci PRIMARY KEY
);
INSERT INTO tmp_legacy_task
SELECT id FROM pmhub_project_task WHERE project_id IN (SELECT id FROM tmp_legacy_project);

-- 任务维度的过程数据
DELETE FROM pmhub_project_task_work_time
 WHERE project_id IN (SELECT id FROM tmp_legacy_project)
    OR project_task_id IN (SELECT id FROM tmp_legacy_task);

DELETE FROM pmhub_project_task_process
 WHERE task_id IN (SELECT id FROM tmp_legacy_task);

DELETE FROM pmhub_project_task_notify
 WHERE project_id IN (SELECT id FROM tmp_legacy_project);

-- 项目维度的附属数据
DELETE FROM pmhub_project_file
 WHERE project_id IN (SELECT id FROM tmp_legacy_project);

DELETE FROM pmhub_project_log
 WHERE project_id IN (SELECT id FROM tmp_legacy_project);

DELETE FROM pmhub_project_milestone
 WHERE project_id IN (SELECT id FROM tmp_legacy_project);

DELETE FROM pmhub_project_collection
 WHERE project_id IN (SELECT id FROM tmp_legacy_project);

-- member.pt_id 历史上既存过 project_id 也存过 task_id，两边都要清
DELETE FROM pmhub_project_member
 WHERE pt_id IN (SELECT id FROM tmp_legacy_project)
    OR pt_id IN (SELECT id FROM tmp_legacy_task);

DELETE FROM pmhub_project_task
 WHERE project_id IN (SELECT id FROM tmp_legacy_project);

DELETE FROM pmhub_project_stage
 WHERE project_id IN (SELECT id FROM tmp_legacy_project);

DELETE FROM pmhub_project
 WHERE id IN (SELECT id FROM tmp_legacy_project);

DROP TEMPORARY TABLE IF EXISTS tmp_legacy_task;
DROP TEMPORARY TABLE IF EXISTS tmp_legacy_project;
