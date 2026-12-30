-- =====================================================================
-- 角色权限字符（role_key）与角色名称对齐
-- 日期：2026-12-17
-- 说明：
--   早期按高校审批场景命名的 role_key（counselor / college_leader /
--   school_leader / student）与当前业务角色名称（项目经理 / 部门负责人 /
--   管理层 / 项目成员）不一致。本脚本把权限字符改为与名称语义一致的取值，
--   并同步审批流节点表中按 role_key 匹配审批人的存量配置。
--
-- 特性：可重复执行。按 role_name 定位角色，不依赖固定 role_id；
--      审批节点表按旧 key 迁移，迁移完成后再次执行影响 0 行。
-- 注意：sys_user_role / sys_role_menu 均通过 role_id 关联，改 role_key
--      不影响用户绑定与菜单授权。
-- =====================================================================

-- 1. 角色主数据（pmhub-system.sys_role）
UPDATE `pmhub-system`.sys_role SET role_key = 'project_manager'
WHERE role_name = '项目经理' AND del_flag = '0';

UPDATE `pmhub-system`.sys_role SET role_key = 'dept_leader'
WHERE role_name = '部门负责人' AND del_flag = '0';

UPDATE `pmhub-system`.sys_role SET role_key = 'management'
WHERE role_name = '管理层' AND del_flag = '0';

UPDATE `pmhub-system`.sys_role SET role_key = 'member'
WHERE role_name = '项目成员' AND del_flag = '0';

-- 兼容：若个别环境角色名称仍是旧称谓，按旧 key 兜底迁移到新 key
UPDATE `pmhub-system`.sys_role SET role_key = 'project_manager'
WHERE role_key = 'counselor';

UPDATE `pmhub-system`.sys_role SET role_key = 'dept_leader'
WHERE role_key = 'college_leader';

UPDATE `pmhub-system`.sys_role SET role_key = 'management'
WHERE role_key = 'school_leader';

UPDATE `pmhub-system`.sys_role SET role_key = 'member'
WHERE role_key = 'student';

-- 2. 审批流节点配置（pmhub-workflow.pmhub_approval_flow_node）
--    节点 role_key 必须与 sys_role.role_key 一致，否则按角色解析审批人会落空。
UPDATE `pmhub-workflow`.pmhub_approval_flow_node SET role_key = 'project_manager'
WHERE role_key = 'counselor';

UPDATE `pmhub-workflow`.pmhub_approval_flow_node SET role_key = 'dept_leader'
WHERE role_key = 'college_leader';

UPDATE `pmhub-workflow`.pmhub_approval_flow_node SET role_key = 'management'
WHERE role_key = 'school_leader';

-- 3. 校验（执行后人工确认：不应再出现旧 key）
-- SELECT role_id, role_name, role_key FROM `pmhub-system`.sys_role ORDER BY role_id;
-- SELECT role_key, COUNT(*) FROM `pmhub-workflow`.pmhub_approval_flow_node GROUP BY role_key;
