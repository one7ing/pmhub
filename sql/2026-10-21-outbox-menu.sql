-- =====================================================================
-- 通知发件箱菜单
--
-- 后端接口：NotifyOutboxController（GET /workflow/notify/outbox/page、
--           POST /workflow/notify/outbox/{id}/resend）
-- 前端页面：src/views/apply/notify-outbox/index.vue
--
-- menu_id 用 124：原来是 flowable 的"部署管理"，页面和后端都已删除，
-- 编号空着，直接复用不用新占号。
--
-- 执行库：pmhub-system
-- 重复执行安全（delete by id + insert）
-- =====================================================================

use `pmhub-system`;

delete from sys_role_menu where menu_id = 124;
delete from sys_menu where menu_id = 124;

insert into sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query,
                      is_frame, is_cache, menu_type, visible, status, perms, icon,
                      create_by, create_time, remark)
values (124, '通知发件箱', 1061, 4, 'notify-outbox', 'apply/notify-outbox/index', null,
        1, 0, 'C', '0', '0', '', 'email',
        'admin', now(), '外部通知（邮件/钉钉）投递记录，可查看失败原因并人工重发');

-- 授权：给两个管理岗看。这是运维视角的页面，学生和辅导员看不到。
--   admin（role_id=1）是超级管理员，菜单树返回全部，不需要单独授权；
--   116 学院领导 / 117 学校领导 是实际会处理"通知发不出去"的人。
insert ignore into sys_role_menu (role_id, menu_id) values (116, 124);
insert ignore into sys_role_menu (role_id, menu_id) values (117, 124);
