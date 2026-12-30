-- =====================================================================
-- 审批申报重构阶段 6・菜单文案与管理员授权（可重复执行）
-- 日期：2026-12-23
-- 涉及库：pmhub-system
-- 说明：
--   1. 将「项目申报」改名「申报记录」、「审批流设置」改名「审批类型管理」、
--      「立项补偿」改名「落地补偿」，与前端侧栏和页面标题保持一致；
--   2. 删除功能复用 workflow:apply:submit 按钮权限，不新增菜单；
--   3. 管理员（admin）及可能存在的 superadmin 角色补齐审批申报全部菜单/按钮授权。
-- =====================================================================

USE `pmhub-system`;

-- 1. 菜单文案与前端路由/侧栏对齐
UPDATE sys_menu SET menu_name = '申报记录', update_by = 'stage6', update_time = NOW()
 WHERE menu_id = 121 AND menu_name <> '申报记录';
UPDATE sys_menu SET menu_name = '落地补偿', update_by = 'stage6', update_time = NOW()
 WHERE menu_id = 123 AND menu_name <> '落地补偿';
UPDATE sys_menu SET menu_name = '审批类型管理', update_by = 'stage6', update_time = NOW()
 WHERE menu_id = 2135 AND menu_name <> '审批类型管理';

-- 2. 管理员/超管角色补齐审批申报相关菜单与按钮权限
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, m.menu_id
  FROM sys_role r
  JOIN sys_menu m
    ON m.menu_id IN (1061, 121, 122, 123, 124, 2135, 2325, 2326, 2327)
 WHERE r.role_key IN ('admin', 'superadmin')
   AND NOT EXISTS (
       SELECT 1 FROM sys_role_menu rm
        WHERE rm.role_id = r.role_id AND rm.menu_id = m.menu_id
   );

-- 3. 校验：菜单文案与管理员授权
SELECT menu_id, menu_name, perms FROM sys_menu
 WHERE menu_id IN (121, 123, 2135) ORDER BY menu_id;
SELECT r.role_key, COUNT(*) AS apply_menu_count
  FROM sys_role_menu rm
  JOIN sys_role r ON r.role_id = rm.role_id
  JOIN sys_menu m ON m.menu_id = rm.menu_id
 WHERE r.role_key IN ('admin', 'superadmin')
   AND m.menu_id IN (1061, 121, 122, 123, 124, 2135, 2325, 2326, 2327)
 GROUP BY r.role_key;