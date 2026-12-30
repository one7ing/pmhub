-- 清理父级菜单 109 已不存在的 3 个孤立按钮（在线查询/批量强退/单条强退）
-- 仅 admin 角色曾勾选，后端无对应 monitor:online:* 接口，可安全删除
START TRANSACTION;
DELETE FROM sys_role_menu WHERE menu_id IN (1046, 1047, 1048);
DELETE FROM sys_menu WHERE menu_id IN (1046, 1047, 1048) AND parent_id = 109;
COMMIT;