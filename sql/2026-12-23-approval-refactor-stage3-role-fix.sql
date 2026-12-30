-- =====================================================================
-- 审批申报重构 M3 角色权限修复脚本（可重复执行）
-- 日期：2026-12-23
-- 涉及库：pmhub-system
-- 说明：
--   1. 管理层角色（role_key=management）在本地库为停用状态，导致赵磊等审批人
--      无法进入待办/审批；本脚本将状态修正为启用。
--   2. 财务专员角色（role_key=finance）缺少申报列表/待办/审批菜单权限，
--      导致预算申报「财务会签」节点指定审批人 1000（陈静）无审批权限；
--      本脚本按菜单 perms 补齐（不依赖固定菜单 id，幂等）。
-- =====================================================================

USE `pmhub-system`;

-- 1. 启用管理层角色
UPDATE sys_role
   SET status = '0'
 WHERE role_key = 'management'
   AND status <> '0';

-- 2. 财务专员补齐申报列表 / 待办 / 审批权限
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, m.menu_id
  FROM sys_role r
  JOIN sys_menu m
    ON m.perms IN ('workflow:apply:list', 'workflow:apply:todo', 'workflow:apply:approve')
 WHERE r.role_key = 'finance'
   AND NOT EXISTS (
       SELECT 1
         FROM sys_role_menu rm
        WHERE rm.role_id = r.role_id
          AND rm.menu_id = m.menu_id
   );

-- 3. 校验：应返回 management 已启用（status=0），finance 拥有 3 项申报权限
SELECT role_key, status FROM sys_role WHERE role_key IN ('management', 'finance');
SELECT r.role_key, m.perms
  FROM sys_role_menu rm
  JOIN sys_role r ON r.role_id = rm.role_id
  JOIN sys_menu m ON m.menu_id = rm.menu_id
 WHERE r.role_key = 'finance'
   AND m.perms LIKE 'workflow:apply:%'
 ORDER BY m.perms;