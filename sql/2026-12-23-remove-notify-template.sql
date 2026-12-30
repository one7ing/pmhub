-- 2026-12-23 下线通知模板功能：清理菜单授权、菜单项和模板表
USE `pmhub-system`;

DELETE rm
FROM `sys_role_menu` rm
JOIN `sys_menu` m ON m.`menu_id` = rm.`menu_id`
WHERE m.`menu_id` IN (2155, 2329)
   OR m.`perms` = 'workflow:notify:template';

DELETE FROM `sys_menu`
WHERE `menu_id` IN (2329, 2155);

USE `pmhub-workflow`;

DROP TABLE IF EXISTS `pmhub_notify_template`;