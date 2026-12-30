-- 2026-12-23 系统配置清理：删除无效参数、下线的字典/岗位/公告页签旧菜单，保留系统配置及日志权限点
USE `pmhub-system`;

START TRANSACTION;

-- 删除岗位、字典、公告及旧日志目录相关菜单授权（admin 以外无授权）
DELETE FROM `sys_role_menu`
WHERE `menu_id` IN (
    104, 105, 107, 108,
    1020, 1021, 1022, 1023, 1024,
    1025, 1026, 1027, 1028, 1029,
    1035, 1036, 1037, 1038
);

-- 将参数设置节点调整为系统配置入口，继续承载 system:config:list 及参数按钮权限
UPDATE `sys_menu`
SET `menu_name` = '系统配置',
    `parent_id` = 1,
    `order_num` = 5,
    `path` = 'settings',
    `component` = 'system/settings/index',
    `perms` = 'system:config:list'
WHERE `menu_id` = 106;

-- 操作日志、登录日志权限点挂到系统配置下，移除无独立页面的日志管理目录
UPDATE `sys_menu` SET `parent_id` = 106, `order_num` = 1 WHERE `menu_id` = 500;
UPDATE `sys_menu` SET `parent_id` = 106, `order_num` = 2 WHERE `menu_id` = 501;

DELETE FROM `sys_menu`
WHERE `menu_id` IN (
    104, 105, 107, 108,
    1020, 1021, 1022, 1023, 1024,
    1025, 1026, 1027, 1028, 1029,
    1035, 1036, 1037, 1038
);

-- 删除无实际消费的参数键，保留导入默认密码和注册开关
DELETE FROM `sys_config`
WHERE `config_key` IN (
    'sys.index.skinName',
    'sys.index.sideTheme',
    'sys.account.captchaEnabled'
);

COMMIT;