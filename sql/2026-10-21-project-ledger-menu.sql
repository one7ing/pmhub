-- =====================================================================
-- 项目台账菜单 + 角色授权
--
-- 背景：项目管理这一块后端和前端页面本来就有（menu 2001「项目管理」下的
--      我的项目/我的任务），但只授权给了 role 2 和 role 114，
--      学生(118)/辅导员(115)/学院(117)/学校(116) 四个角色一条都没有，
--      所以登录进去根本看不到入口。
--
-- 但光授权老菜单不够：那套是"研发项目 + 任务 + 甘特图"，没有中期检查、
-- 没有结题验收，项目永远停在"未开始 0%"。这里新建的是立项之后的执行视图。
--
-- menu_id 从 2130 起，避开已占用的 2075-2127。
-- 执行库：pmhub-system，可重复执行（先删授权再删菜单再插入）
-- =====================================================================

use `pmhub-system`;

delete from sys_role_menu where menu_id between 2130 and 2134;
delete from sys_menu where menu_id between 2130 and 2134;

-- 一级目录：项目执行
insert into sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query,
                      is_frame, is_cache, menu_type, visible, status, perms, icon,
                      create_by, create_time, remark)
values (2130, '项目执行', 0, 3, 'execute', null, null,
        1, 0, 'M', '0', '0', '', 'tree-table', 'admin', now(),
        '立项之后项目的执行与结题，和申报审批是前后两段');

-- 二级：项目台账
insert into sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query,
                      is_frame, is_cache, menu_type, visible, status, perms, icon,
                      create_by, create_time, remark)
values (2131, '项目台账', 2130, 1, 'ledger', 'pmhub-project/ledger/index', null,
        1, 0, 'C', '0', '0', 'project:ledger:list', 'list', 'admin', now(),
        '所有立项项目的执行进度、中期检查、结题验收');

-- 按钮权限（只影响菜单树展示，接口侧的权限由 Service 按角色判定）
insert into sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query,
                      is_frame, is_cache, menu_type, visible, status, perms, icon,
                      create_by, create_time, remark)
values (2132, '项目详情', 2131, 1, '', null, null, 1, 0, 'F', '0', '0',
        'project:ledger:detail', '#', 'admin', now(), null);
insert into sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query,
                      is_frame, is_cache, menu_type, visible, status, perms, icon,
                      create_by, create_time, remark)
values (2133, '提交材料', 2131, 2, '', null, null, 1, 0, 'F', '0', '0',
        'project:milestone:submit', '#', 'admin', now(), '提交中期检查/结题验收材料');
insert into sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query,
                      is_frame, is_cache, menu_type, visible, status, perms, icon,
                      create_by, create_time, remark)
values (2134, '材料审核', 2131, 3, '', null, null, 1, 0, 'F', '0', '0',
        'project:milestone:audit', '#', 'admin', now(), '导师审核中期/结题材料，学院审核结题');

-- 授权：
--   118 学生    —— 能看自己的项目、能提交材料
--   115 辅导员  —— 能看自己指导的项目、能审材料
--   116 学院领导 / 117 学校领导 —— 看全校、能审结题
insert ignore into sys_role_menu (role_id, menu_id) values (118, 2130);
insert ignore into sys_role_menu (role_id, menu_id) values (118, 2131);
insert ignore into sys_role_menu (role_id, menu_id) values (118, 2132);
insert ignore into sys_role_menu (role_id, menu_id) values (118, 2133);

insert ignore into sys_role_menu (role_id, menu_id) values (115, 2130);
insert ignore into sys_role_menu (role_id, menu_id) values (115, 2131);
insert ignore into sys_role_menu (role_id, menu_id) values (115, 2132);
insert ignore into sys_role_menu (role_id, menu_id) values (115, 2134);

insert ignore into sys_role_menu (role_id, menu_id) values (116, 2130);
insert ignore into sys_role_menu (role_id, menu_id) values (116, 2131);
insert ignore into sys_role_menu (role_id, menu_id) values (116, 2132);
insert ignore into sys_role_menu (role_id, menu_id) values (116, 2134);

insert ignore into sys_role_menu (role_id, menu_id) values (117, 2130);
insert ignore into sys_role_menu (role_id, menu_id) values (117, 2131);
insert ignore into sys_role_menu (role_id, menu_id) values (117, 2132);
insert ignore into sys_role_menu (role_id, menu_id) values (117, 2134);
