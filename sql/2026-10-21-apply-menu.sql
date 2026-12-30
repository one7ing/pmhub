-- =====================================================================
-- 申报审批模块的菜单数据
--
-- 背景：原来 121-124 是 flowable 的四个菜单（流程分类/表单设计/流程设计/部署管理），
-- 后端 flowable 已经整体移除，这些页面也删了。直接复用这几个 menu_id 改成申报审批的菜单，
-- 好处是 sys_role_menu 里已有的授权关系不用重建，角色不用重新点一遍菜单树。
--
-- 执行库：pmhub-system
-- 执行一次即可，重复执行不会报错（都是 update / delete by id / insert ignore）
-- =====================================================================

-- 1. 目录：流程管理 -> 申报审批
update sys_menu
set menu_name = '申报审批',
    path      = 'apply',
    component = null,
    icon      = 'form',
    order_num = 3
where menu_id = 1061;

-- 2. 三个页面。menu_type = 'C' 表示菜单项，component 指向 src/views 下的目录
update sys_menu
set menu_name = '项目申报',
    path      = 'my',
    component = 'apply/my/index',
    perms     = '',
    icon      = 'form',
    order_num = 1,
    visible   = '0'
where menu_id = 121;

update sys_menu
set menu_name = '待办审批',
    path      = 'todo',
    component = 'apply/todo/index',
    perms     = '',
    icon      = 'checkbox',
    order_num = 2,
    visible   = '0'
where menu_id = 122;

update sys_menu
set menu_name = '立项补偿',
    path      = 'project-sync',
    component = 'apply/project-sync/index',
    perms     = '',
    icon      = 'monitor',
    order_num = 3,
    visible   = '0'
where menu_id = 123;

-- 3. 删掉 flowable 剩下的菜单：124 部署管理、125-130 那六个"我的事务"、
--    1062 我的事务目录、115 表单构建（页面已删），以及挂在它们下面的按钮权限
delete from sys_role_menu where menu_id in (
  124, 125, 126, 127, 128, 129, 130, 1062, 115,
  1140, 1141, 1142, 1143, 1144,
  1150, 1151, 1152, 1153, 1154,
  1160, 1161, 1162, 1163, 1164, 1165, 1166, 1167, 1168,
  1170, 1171, 1172, 2154,
  1180, 1181, 1190, 1191, 1192, 1193,
  1200, 1201, 1210, 1211, 1220, 1221, 1230
);

delete from sys_menu where menu_id in (
  124, 125, 126, 127, 128, 129, 130, 1062, 115,
  1140, 1141, 1142, 1143, 1144,
  1150, 1151, 1152, 1153, 1154,
  1160, 1161, 1162, 1163, 1164, 1165, 1166, 1167, 1168,
  1170, 1171, 1172, 2154,
  1180, 1181, 1190, 1191, 1192, 1193,
  1200, 1201, 1210, 1211, 1220, 1221, 1230
);

-- 4. 学生角色。
--    原来 student1 这个账号一个角色都没有，登录进来侧边栏是空的。
--    数据范围给 3（本部门），够用：学生只能看自己提的单子，范围其实由 workflow 服务按角色算。
insert ignore into sys_role (role_id, role_name, role_key, role_sort, data_scope,
                             menu_check_strictly, dept_check_strictly, status, del_flag,
                             create_by, create_time, remark)
values (118, '学生', 'student', 5, '3', 1, 1, '0', '0', 'admin', now(), '创新创业项目申报的学生角色');

-- 5. 角色和菜单的授权
--    学生：只能看申报（没有待办，因为学生不是审批人）
insert ignore into sys_role_menu (role_id, menu_id) values (118, 1061), (118, 121);

--    辅导员 / 学院领导 / 学校领导：申报 + 待办 + 立项补偿
insert ignore into sys_role_menu (role_id, menu_id) values
  (115, 1061), (115, 121), (115, 122), (115, 123),
  (116, 1061), (116, 121), (116, 122), (116, 123),
  (117, 1061), (117, 121), (117, 122), (117, 123);

-- 6. 学生账号绑定学生角色
insert ignore into sys_user_role (user_id, role_id) values (301, 118);
