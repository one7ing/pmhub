-- ============================================================
-- 立项幂等键：pmhub_project 增加 apply_no
-- 在 pmhub-project 库执行
-- 时间：2026-10-21
--
-- 为什么需要它：
-- 审批通过后由 workflow 服务远程调 project 建项目，这个调用会被重试
-- （超时重发、Job 补偿、人工补建）。没有唯一键的话，重试几次就建出几个项目。
-- 有了它，最多只会有一条，重复调用按 apply_no 查到已有记录直接返回。
--
-- 注意：MySQL 唯一索引允许多个 NULL，所以手工建的历史项目（apply_no 为空）
-- 互不影响，不会因为都为空而冲突。
-- ============================================================

ALTER TABLE `pmhub_project`
  ADD COLUMN `apply_no` varchar(32) DEFAULT NULL COMMENT '来源申报编号，由审批服务立项时写入；手工建的项目为空' AFTER `project_stage_id`,
  ADD UNIQUE KEY `uk_apply_no` (`apply_no`);

-- 验证：应该能看到 uk_apply_no
-- SHOW INDEX FROM pmhub_project WHERE Key_name = 'uk_apply_no';

-- 排查：哪些项目是从申报单立项来的
-- SELECT id, project_code, project_name, apply_no, created_time
-- FROM pmhub_project WHERE apply_no IS NOT NULL ORDER BY created_time DESC;

-- 排查：有没有重复立项（有唯一索引的话这条永远返回空）
-- SELECT apply_no, count(*) FROM pmhub_project
-- WHERE apply_no IS NOT NULL GROUP BY apply_no HAVING count(*) > 1;
