-- 落地补偿拆分阶段 3：投递任务、落地任务菜单与按钮权限
-- 1. 原“落地补偿”菜单改为“投递任务”，复用已有菜单 id 与角色授权
update `pmhub-system`.sys_menu
set menu_name = '投递任务',
    parent_id = 1061,
    order_num = 3,
    path = 'dispatch-tasks',
    component = 'apply/dispatch-tasks/index',
    menu_type = 'C',
    visible = '0',
    status = '0',
    perms = 'workflow:landing:dispatch:list',
    icon = 'refresh',
    remark = '审批通过后的落地任务投递记录，失败可人工重新投递',
    update_by = 'admin',
    update_time = now()
where menu_id = 123;

-- 2. 项目管理下新增“落地任务”菜单
insert into `pmhub-system`.sys_menu
(menu_id, menu_name, parent_id, order_num, path, component, query, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark)
select 2331, '落地任务', 2130, 4, 'landing-tasks', 'project/landing-tasks/index', null, 1, 0, 'C', '0', '0',
       'project:landing:task:list', 'refresh', 'admin', now(), '', null, '项目服务接收后的立项/预算累加任务，失败可人工重试'
where not exists (select 1 from `pmhub-system`.sys_menu where menu_id = 2331);

-- 3. 按钮权限：重新投递
insert into `pmhub-system`.sys_menu
(menu_id, menu_name, parent_id, order_num, path, component, query, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark)
select 2332, '重新投递', 123, 1, '#', null, null, 1, 0, 'F', '0', '0',
       'workflow:landing:dispatch:resend', '#', 'admin', now(), '', null, null
where not exists (select 1 from `pmhub-system`.sys_menu where menu_id = 2332);

-- 4. 按钮权限：重试落地
insert into `pmhub-system`.sys_menu
(menu_id, menu_name, parent_id, order_num, path, component, query, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, update_by, update_time, remark)
select 2333, '重试落地', 2331, 1, '#', null, null, 1, 0, 'F', '0', '0',
       'project:landing:task:retry', '#', 'admin', now(), '', null, null
where not exists (select 1 from `pmhub-system`.sys_menu where menu_id = 2333);

-- 5. 给超级管理员角色补菜单授权（role_id=1），已有授权不重复插入
insert into `pmhub-system`.sys_role_menu (role_id, menu_id)
select 1, m.menu_id
from `pmhub-system`.sys_menu m
where m.menu_id in (2331, 2332, 2333)
  and not exists (
      select 1 from `pmhub-system`.sys_role_menu rm
      where rm.role_id = 1 and rm.menu_id = m.menu_id
  );