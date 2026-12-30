-- ============================================================
-- 补 admin 的角色关联
--
-- 问题：sys_user_role 里没有 (1, 1) 这条，admin 登录后 LoginUser.roles 是空的，
-- 数据范围按角色算就会落到「只能看自己」，结果管理员一条业务数据都看不到。
-- 菜单不受影响（若依对 user_id = 1 直接返回全部菜单），所以是「菜单有、数据空」。
--
-- 代码侧也加了兜底（认 user_id = 1），两边都做：
-- 数据修正是根本，代码兜底是防止有人再把这行删了。
--
-- 可重复执行。
-- ============================================================

USE `pmhub-system`;

INSERT INTO sys_user_role (user_id, role_id)
SELECT 1, 1
  FROM DUAL
 WHERE NOT EXISTS (SELECT 1 FROM sys_user_role WHERE user_id = 1 AND role_id = 1);

SELECT user_id, role_id FROM sys_user_role WHERE user_id = 1;
