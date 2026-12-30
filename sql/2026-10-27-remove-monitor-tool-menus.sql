-- 毕设瘦身:删除若依「系统监控」「系统工具」菜单
-- 背景:后端监控相关 Controller 已随单体版 pmhub-boot 删除,前端页面与菜单一并下线;
--      仅保留「系统管理」(用户/角色/菜单/部门/岗位/字典/参数/公告/日志)与权限模块。
-- 可重复执行。

USE `pmhub-system`;

-- 先清角色-菜单关联,再删菜单(含按钮)
DELETE rm FROM sys_role_menu rm
JOIN sys_menu m ON rm.menu_id = m.menu_id
WHERE m.menu_id IN (2, 3, 109, 111, 112, 113, 114, 117)
   OR m.parent_id IN (2, 3);

DELETE FROM sys_menu
WHERE menu_id IN (2, 3, 109, 111, 112, 113, 114, 117)
   OR parent_id IN (2, 3);

-- 异步任务演示表(随 tool/async 演示页一并废弃)
DROP TABLE IF EXISTS `pmhub_async`;
