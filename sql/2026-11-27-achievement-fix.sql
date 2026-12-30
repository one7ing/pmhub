-- 2026-11-27 项目成果数据修复
-- 背景：成果页残留 7 条旧演示成果，其所属项目已被逻辑删除（deleted=1，负责人为旧演示账号）。
-- 后端删除/编辑成果时会校验所属项目的成员身份，项目已删导致管理员也无法操作（报“只有项目成员可以登记成果”）。
-- 处理：1) 逻辑删除挂在已删项目下的孤儿成果；2) 在当前有效项目下补 3 条企业语境演示成果，登记人为管理员，可正常编辑/删除。

USE `pmhub-project`;

-- 1. 清理挂在已删除项目下的成果（逻辑删除，可追溯）
UPDATE pmhub_project_achievement a
JOIN pmhub_project p ON a.project_id = p.id
SET a.deleted = 1, a.updated_by = 'system', a.updated_time = NOW()
WHERE a.deleted = 0 AND p.deleted = 1;

-- 2. 补充企业语境演示成果（归属管理员负责的有效项目）
INSERT INTO pmhub_project_achievement
  (id, project_id, ach_type, title, level, achieve_date, participant_json, proof_file, remark, created_by, created_time, deleted)
VALUES
  ('ach-20261127-001', 'p-1001', 'SOFTWARE', '智能问答检索增强引擎V1.0', '软件著作权', '2026-09-18', '周滔', NULL, '已获登记号，证书归档于项目文件', '周滔', NOW(), 0),
  ('ach-20261127-002', 'p-1002', 'SOFTWARE', '研发效能度量与流水线调度系统V2.0', '软件著作权', '2026-10-12', '周滔', NULL, '覆盖构建、发布、回滚全流程', '周滔', NOW(), 0),
  ('ach-20261127-003', 'p-1003', 'PATENT', '一种基于多源指标的链路异常检测方法', '发明专利', '2026-08-30', '周滔', NULL, '已进入实质审查阶段', '周滔', NOW(), 0)
ON DUPLICATE KEY UPDATE title = VALUES(title);