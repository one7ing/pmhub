-- =====================================================================
-- 2026-12-14 监控中心菜单与权限
--
-- 背景：pmhub-monitor 重构为「只出聚合接口」的监控服务，前端监控中心页
--       （pmhub-web 路由 /monitor）需要配套的菜单与权限点。
--   - 菜单：monitor:view          —— 查看实例运行态与七组业务健康度
--   - 按钮：monitor:logger:edit   —— 调整日志级别（写操作，需留痕）
--
-- 执行库：pmhub-system
-- 幂等：菜单用 ON DUPLICATE KEY UPDATE，授权用 INSERT IGNORE，可重复执行。
-- 说明：前端导航为代码内静态配置（src/layout/nav.js），这里的菜单主要承担
--       权限点与后台可见性；把 menu_id 让给后台菜单树，不影响前端渲染。
-- =====================================================================

USE `pmhub-system`;

-- 1. 目录
INSERT INTO `sys_menu` (`menu_id`, `menu_name`, `parent_id`, `order_num`, `path`, `component`, `query`,
                        `is_frame`, `is_cache`, `menu_type`, `visible`, `status`, `perms`, `icon`,
                        `create_by`, `create_time`, `remark`)
VALUES (2200, '监控中心', 0, 8, 'monitor', NULL, NULL,
        1, 0, 'M', '0', '0', '', 'monitor',
        'admin', NOW(), '服务运行态与业务健康度监控')
ON DUPLICATE KEY UPDATE `menu_name` = VALUES(`menu_name`), `path` = VALUES(`path`),
                        `menu_type` = VALUES(`menu_type`), `perms` = VALUES(`perms`),
                        `icon` = VALUES(`icon`), `order_num` = VALUES(`order_num`),
                        `update_by` = 'admin', `update_time` = NOW();

-- 2. 页面（权限点 monitor:view）
INSERT INTO `sys_menu` (`menu_id`, `menu_name`, `parent_id`, `order_num`, `path`, `component`, `query`,
                        `is_frame`, `is_cache`, `menu_type`, `visible`, `status`, `perms`, `icon`,
                        `create_by`, `create_time`, `remark`)
VALUES (2201, '运行与业务监控', 2200, 1, 'center', 'monitor/index', NULL,
        1, 0, 'C', '0', '0', 'monitor:view', 'monitor',
        'admin', NOW(), '实例运行态 + 七组业务健康度')
ON DUPLICATE KEY UPDATE `menu_name` = VALUES(`menu_name`), `perms` = VALUES(`perms`),
                        `component` = VALUES(`component`), `parent_id` = VALUES(`parent_id`),
                        `update_by` = 'admin', `update_time` = NOW();

-- 3. 按钮：调整日志级别
INSERT INTO `sys_menu` (`menu_id`, `menu_name`, `parent_id`, `order_num`, `path`, `component`, `query`,
                        `is_frame`, `is_cache`, `menu_type`, `visible`, `status`, `perms`, `icon`,
                        `create_by`, `create_time`, `remark`)
VALUES (2202, '日志级别调整', 2201, 1, '', NULL, NULL,
        1, 0, 'F', '0', '0', 'monitor:logger:edit', '#',
        'admin', NOW(), '调整实例 logger 级别，操作留痕')
ON DUPLICATE KEY UPDATE `menu_name` = VALUES(`menu_name`), `perms` = VALUES(`perms`),
                        `parent_id` = VALUES(`parent_id`), `menu_type` = VALUES(`menu_type`),
                        `update_by` = 'admin', `update_time` = NOW();

-- 4. 授权：管理员及所有 role_key 为 admin/superadmin 的角色
INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id`
FROM `sys_role` r
JOIN `sys_menu` m ON m.`menu_id` IN (2200, 2201, 2202)
WHERE r.`role_key` IN ('admin', 'superadmin')
   OR r.`role_id` = 1;

-- 校验：管理员角色应能查到 3 条
-- SELECT count(1) FROM sys_role_menu WHERE role_id = 1 AND menu_id IN (2200, 2201, 2202);
