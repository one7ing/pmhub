-- 2026-11-26 演示数据修正（在 demo-seed 之后执行）
-- 1. 学员手机号与 admin 冲突，个人资料保存会报“手机号码已存在”
-- 2. 每个中心补一名辅导员/学院领导，保证三级审批在任意承担部门都能自动流转
-- 3. 关闭第 4 级“管理员”节点，审批流与前端三节点展示一致
-- 4. 删除演示单据第 4 级的历史节点，避免时间线多出一行

USE `pmhub-system`;

UPDATE sys_user SET phonenumber = '13800000002' WHERE user_name = 'student1';

INSERT INTO sys_user(user_name, nick_name, dept_id, password, status, del_flag, create_by, create_time)
SELECT 'counselor102', '李辅导', 102, password, '0', '0', 'admin', NOW() FROM sys_user WHERE user_id = 1;
INSERT INTO sys_user(user_name, nick_name, dept_id, password, status, del_flag, create_by, create_time)
SELECT 'counselor103', '王辅导', 103, password, '0', '0', 'admin', NOW() FROM sys_user WHERE user_id = 1;
INSERT INTO sys_user(user_name, nick_name, dept_id, password, status, del_flag, create_by, create_time)
SELECT 'counselor104', '赵辅导', 104, password, '0', '0', 'admin', NOW() FROM sys_user WHERE user_id = 1;
INSERT INTO sys_user(user_name, nick_name, dept_id, password, status, del_flag, create_by, create_time)
SELECT 'counselor105', '孙辅导', 105, password, '0', '0', 'admin', NOW() FROM sys_user WHERE user_id = 1;
INSERT INTO sys_user(user_name, nick_name, dept_id, password, status, del_flag, create_by, create_time)
SELECT 'leader101', '李总', 101, password, '0', '0', 'admin', NOW() FROM sys_user WHERE user_id = 1;
INSERT INTO sys_user(user_name, nick_name, dept_id, password, status, del_flag, create_by, create_time)
SELECT 'leader102', '周总', 102, password, '0', '0', 'admin', NOW() FROM sys_user WHERE user_id = 1;
INSERT INTO sys_user(user_name, nick_name, dept_id, password, status, del_flag, create_by, create_time)
SELECT 'leader103', '郑总', 103, password, '0', '0', 'admin', NOW() FROM sys_user WHERE user_id = 1;
INSERT INTO sys_user(user_name, nick_name, dept_id, password, status, del_flag, create_by, create_time)
SELECT 'leader104', '钱总', 104, password, '0', '0', 'admin', NOW() FROM sys_user WHERE user_id = 1;

INSERT INTO sys_user_role(user_id, role_id)
SELECT user_id, 115 FROM sys_user
WHERE user_name IN ('counselor102', 'counselor103', 'counselor104', 'counselor105');
INSERT INTO sys_user_role(user_id, role_id)
SELECT user_id, 116 FROM sys_user
WHERE user_name IN ('leader101', 'leader102', 'leader103', 'leader104');

USE `pmhub-project`;

-- 同一类型下不同文件都应是最新版，否则材料列表只显示其中一条
UPDATE pmhub_project_file SET is_latest = 1 WHERE deleted = 0;

USE `pmhub-workflow`;

UPDATE pmhub_approval_flow_node SET enabled = 1
WHERE flow_id = 1 AND node_code = 'LEVEL4';

DELETE FROM pmhub_approval_node
WHERE apply_id LIKE 'a-%' AND seq = 4;
