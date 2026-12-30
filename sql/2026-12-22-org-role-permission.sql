-- ============================================================
-- 组织、角色与权限体系重构脚本
-- 日期：2026-12-22
-- 库：pmhub-system（同时同步 pmhub-project 中部门名称快照）
-- 说明：
--   1. 部门：100 名称不动；101 改名综合管理部；304 改名质量保障部；
--      306 挂到 102 产品中心；307 挂到 105 交付中心；负责人按真实账号回填。
--   2. 角色：保留 admin/management/dept_leader/project_manager/member，
--      清理测试角色 119/120；数据范围统一为 1全部/2自定义/3本部门/4本部门及以下/5仅本人。
--   3. 权限点：新增测试管理、提醒中心、申报审批、归档等菜单与权限点，重配五个角色授权。
--   4. 脚本可重复执行。
-- ============================================================

USE `pmhub-system`;

START TRANSACTION;

-- ---------- 1. 部门调整 ----------
-- 根节点 100 名称保持不变
UPDATE sys_dept SET dept_name = '我是大牛有限公司', leader = '周滔', update_by = 'admin', update_time = NOW()
WHERE dept_id = 100;

-- 101 研发中心 -> 综合管理部
UPDATE sys_dept SET dept_name = '综合管理部', leader = '李总', order_num = 3, parent_id = 100, ancestors = '0,100', update_by = 'admin', update_time = NOW()
WHERE dept_id = 101;

-- 304 研发管理部 -> 质量保障部
UPDATE sys_dept SET dept_name = '质量保障部', leader = '', order_num = 4, update_by = 'admin', update_time = NOW()
WHERE dept_id = 304;

-- 306 产品创新部 挂到 102 产品中心
UPDATE sys_dept SET parent_id = 102, ancestors = '0,100,102', order_num = 1, leader = '', update_by = 'admin', update_time = NOW()
WHERE dept_id = 306;

-- 307 客户成功部 挂到 105 交付中心
UPDATE sys_dept SET parent_id = 105, ancestors = '0,100,105', order_num = 1, leader = '', update_by = 'admin', update_time = NOW()
WHERE dept_id = 307;

-- 其他部门负责人按真实账号回填（无负责人角色的置空）
UPDATE sys_dept SET leader = '王宏', order_num = 1, update_by = 'admin', update_time = NOW() WHERE dept_id = 300;
UPDATE sys_dept SET leader = '', order_num = 1, update_by = 'admin', update_time = NOW() WHERE dept_id = 301;
UPDATE sys_dept SET leader = '', order_num = 2, update_by = 'admin', update_time = NOW() WHERE dept_id = 302;
UPDATE sys_dept SET leader = '', order_num = 3, update_by = 'admin', update_time = NOW() WHERE dept_id = 303;
UPDATE sys_dept SET leader = '周总', order_num = 4, update_by = 'admin', update_time = NOW() WHERE dept_id = 102;
UPDATE sys_dept SET leader = '郑总', order_num = 5, update_by = 'admin', update_time = NOW() WHERE dept_id = 103;
UPDATE sys_dept SET leader = '钱总', order_num = 6, update_by = 'admin', update_time = NOW() WHERE dept_id = 104;
UPDATE sys_dept SET leader = '王总监', order_num = 7, update_by = 'admin', update_time = NOW() WHERE dept_id = 105;
UPDATE sys_dept SET leader = '赵磊', order_num = 2, update_by = 'admin', update_time = NOW() WHERE dept_id = 305;

-- 历史快照同步：college_id=101 的部门名称由“研发中心”改为“综合管理部”
UPDATE `pmhub-project`.pmhub_project SET college_name = '综合管理部' WHERE college_id = 101;
UPDATE `pmhub-workflow`.pmhub_apply SET college_name = '综合管理部' WHERE college_id = 101;
UPDATE `pmhub-workflow`.pmhub_project_change SET college_name = '综合管理部' WHERE college_id = 101;

-- ---------- 2. 角色数据 ----------
-- 清理测试残留角色
UPDATE sys_role SET del_flag = '2', status = '1', update_by = 'admin', update_time = NOW()
WHERE role_id IN (119, 120) OR role_key IN ('acceptance_role_tmp', 'ceshi_member');

DELETE FROM sys_role_menu WHERE role_id IN (2, 119, 120);
DELETE FROM sys_user_role WHERE role_id IN (2, 119, 120);
DELETE FROM sys_role_dept WHERE role_id IN (2, 119, 120);

-- 五个业务角色：排序、数据范围（1全部 2自定义 3本部门 4本部门及以下 5仅本人）
UPDATE sys_role SET role_name = '超级管理员', role_key = 'admin', role_sort = 1, data_scope = '1', status = '0', del_flag = '0',
  remark = '系统最高权限，拥有全部菜单与数据范围', update_by = 'admin', update_time = NOW()
WHERE role_id = 1;

UPDATE sys_role SET role_name = '管理层', role_key = 'management', role_sort = 2, data_scope = '1', status = '0', del_flag = '0',
  remark = '公司级查看与申报终审，拥有全部数据范围', update_by = 'admin', update_time = NOW()
WHERE role_id = 117;

UPDATE sys_role SET role_name = '部门负责人', role_key = 'dept_leader', role_sort = 3, data_scope = '3', status = '0', del_flag = '0',
  remark = '本部门项目与申报的查看和初审，数据范围为本部门', update_by = 'admin', update_time = NOW()
WHERE role_id = 116;

UPDATE sys_role SET role_name = '项目经理', role_key = 'project_manager', role_sort = 4, data_scope = '3', status = '0', del_flag = '0',
  remark = '负责项目立项、排期、成员与成果管理，数据范围为本部门', update_by = 'admin', update_time = NOW()
WHERE role_id = 115;

UPDATE sys_role SET role_name = '项目成员', role_key = 'member', role_sort = 5, data_scope = '5', status = '0', del_flag = '0',
  remark = '参与任务执行、材料提交与测试执行，数据范围为仅本人', update_by = 'admin', update_time = NOW()
WHERE role_id = 118;

-- ---------- 3. 菜单与权限点 ----------
-- 测试管理分组（2300-2318）
INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, remark)
VALUES
(2300, '测试管理', 0, 3, 'test', NULL, NULL, 1, 0, 'M', '0', '0', '', 'bug', 'admin', NOW(), '测试用例、计划与报告'),
(2301, '测试概览', 2300, 1, 'overview', 'test/overview/index', NULL, 1, 0, 'C', '0', '0', 'test:overview:view', 'dashboard', 'admin', NOW(), NULL),
(2302, '用例管理', 2300, 2, 'cases', 'test/cases/index', NULL, 1, 0, 'C', '0', '0', 'test:case:list', 'list', 'admin', NOW(), NULL),
(2303, '用例新增', 2302, 1, '#', NULL, NULL, 1, 0, 'F', '0', '0', 'test:case:add', '#', 'admin', NOW(), NULL),
(2304, '用例编辑', 2302, 2, '#', NULL, NULL, 1, 0, 'F', '0', '0', 'test:case:edit', '#', 'admin', NOW(), NULL),
(2305, '用例删除', 2302, 3, '#', NULL, NULL, 1, 0, 'F', '0', '0', 'test:case:delete', '#', 'admin', NOW(), NULL),
(2306, '用例导入', 2302, 4, '#', NULL, NULL, 1, 0, 'F', '0', '0', 'test:case:import', '#', 'admin', NOW(), NULL),
(2307, '用例导出', 2302, 5, '#', NULL, NULL, 1, 0, 'F', '0', '0', 'test:case:export', '#', 'admin', NOW(), NULL),
(2308, '测试计划', 2300, 3, 'plans', 'test/plans/index', NULL, 1, 0, 'C', '0', '0', 'test:plan:list', 'date-range', 'admin', NOW(), NULL),
(2309, '计划新增', 2308, 1, '#', NULL, NULL, 1, 0, 'F', '0', '0', 'test:plan:add', '#', 'admin', NOW(), NULL),
(2310, '计划编辑', 2308, 2, '#', NULL, NULL, 1, 0, 'F', '0', '0', 'test:plan:edit', '#', 'admin', NOW(), NULL),
(2311, '计划删除', 2308, 3, '#', NULL, NULL, 1, 0, 'F', '0', '0', 'test:plan:delete', '#', 'admin', NOW(), NULL),
(2312, '计划执行', 2308, 4, '#', NULL, NULL, 1, 0, 'F', '0', '0', 'test:plan:execute', '#', 'admin', NOW(), NULL),
(2313, '测试报告', 2300, 4, 'reports', 'test/reports/index', NULL, 1, 0, 'C', '0', '0', 'test:report:list', 'documentation', 'admin', NOW(), NULL),
(2314, '报告新增', 2313, 1, '#', NULL, NULL, 1, 0, 'F', '0', '0', 'test:report:add', '#', 'admin', NOW(), NULL),
(2315, '报告编辑', 2313, 2, '#', NULL, NULL, 1, 0, 'F', '0', '0', 'test:report:edit', '#', 'admin', NOW(), NULL),
(2316, '报告删除', 2313, 3, '#', NULL, NULL, 1, 0, 'F', '0', '0', 'test:report:delete', '#', 'admin', NOW(), NULL),
(2317, '报告导出', 2313, 4, '#', NULL, NULL, 1, 0, 'F', '0', '0', 'test:report:export', '#', 'admin', NOW(), NULL),
(2318, '测试设置', 2300, 5, 'settings', 'test/settings/index', NULL, 1, 0, 'C', '0', '0', 'test:config:manage', 'set-up', 'admin', NOW(), NULL)
ON DUPLICATE KEY UPDATE
  menu_name = VALUES(menu_name), parent_id = VALUES(parent_id), order_num = VALUES(order_num), path = VALUES(path),
  component = VALUES(component), menu_type = VALUES(menu_type), visible = VALUES(visible), status = VALUES(status),
  perms = VALUES(perms), icon = VALUES(icon), update_by = 'admin', update_time = NOW();

-- 提醒中心分组（2320-2322）
INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, remark)
VALUES
(2320, '提醒中心', 0, 5, 'notify', NULL, NULL, 1, 0, 'M', '0', '0', '', 'bell', 'admin', NOW(), '审批与系统通知提醒'),
(2321, '通知列表', 2320, 1, 'all', 'notify/index', NULL, 1, 0, 'C', '0', '0', 'workflow:notify:list', 'message', 'admin', NOW(), NULL),
(2322, '标记已读', 2321, 1, '#', NULL, NULL, 1, 0, 'F', '0', '0', 'workflow:notify:read', '#', 'admin', NOW(), NULL)
ON DUPLICATE KEY UPDATE
  menu_name = VALUES(menu_name), parent_id = VALUES(parent_id), order_num = VALUES(order_num), path = VALUES(path),
  component = VALUES(component), menu_type = VALUES(menu_type), visible = VALUES(visible), status = VALUES(status),
  perms = VALUES(perms), icon = VALUES(icon), update_by = 'admin', update_time = NOW();

-- 申报审批 / 项目扩展权限点（2325-2330）
INSERT INTO sys_menu (menu_id, menu_name, parent_id, order_num, path, component, query, is_frame, is_cache, menu_type, visible, status, perms, icon, create_by, create_time, remark)
VALUES
(2325, '提交申报', 1061, 5, '#', NULL, NULL, 1, 0, 'F', '0', '0', 'workflow:apply:submit', '#', 'admin', NOW(), NULL),
(2326, '审批申报', 1061, 6, '#', NULL, NULL, 1, 0, 'F', '0', '0', 'workflow:apply:approve', '#', 'admin', NOW(), NULL),
(2327, '审批流配置', 2135, 1, '#', NULL, NULL, 1, 0, 'F', '0', '0', 'workflow:flow:manage', '#', 'admin', NOW(), NULL),
(2328, '通知发件箱管理', 124, 1, '#', NULL, NULL, 1, 0, 'F', '0', '0', 'workflow:notify:outbox', '#', 'admin', NOW(), NULL),
(2329, '通知模板管理', 2155, 1, '#', NULL, NULL, 1, 0, 'F', '0', '0', 'workflow:notify:template', '#', 'admin', NOW(), NULL),
(2330, '取消归档', 2002, 90, '#', NULL, NULL, 1, 0, 'F', '0', '0', 'project:manage:cancelArchive', '#', 'admin', NOW(), NULL),
(2137, '预算经费', 2130, 3, 'budget', 'project/budget/index', NULL, 1, 0, 'C', '0', '0', 'project:expense:list', 'Money', 'admin', NOW(), '项目预算与支出汇总'),
(2138, '登记支出', 2137, 1, '#', NULL, NULL, 1, 0, 'F', '0', '0', 'project:expense:add', '#', 'admin', NOW(), NULL),
(2139, '删除支出', 2137, 2, '#', NULL, NULL, 1, 0, 'F', '0', '0', 'project:expense:delete', '#', 'admin', NOW(), NULL)
ON DUPLICATE KEY UPDATE
  menu_name = VALUES(menu_name), parent_id = VALUES(parent_id), order_num = VALUES(order_num), path = VALUES(path),
  menu_type = VALUES(menu_type), visible = VALUES(visible), status = VALUES(status), perms = VALUES(perms),
  update_by = 'admin', update_time = NOW();

-- 为已有页面补上权限标识，供侧边栏按权限隐藏与后端接口校验使用
UPDATE sys_menu SET perms = 'workflow:apply:list', update_by = 'admin', update_time = NOW() WHERE menu_id = 121;
UPDATE sys_menu SET perms = 'workflow:apply:todo', update_by = 'admin', update_time = NOW() WHERE menu_id = 122;
UPDATE sys_menu SET perms = 'workflow:apply:sync', update_by = 'admin', update_time = NOW() WHERE menu_id = 123;
UPDATE sys_menu SET perms = 'workflow:notify:outbox', update_by = 'admin', update_time = NOW() WHERE menu_id = 124;
UPDATE sys_menu SET perms = 'workflow:flow:manage', update_by = 'admin', update_time = NOW() WHERE menu_id = 2135;
UPDATE sys_menu SET perms = 'workflow:notify:template', update_by = 'admin', update_time = NOW() WHERE menu_id = 2155;

-- 清理已删除角色的菜单关联，并重配五个业务角色
DELETE FROM sys_role_menu WHERE role_id IN (1, 115, 116, 117, 118);

-- 超级管理员：全部菜单
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT 1, menu_id FROM sys_menu;

-- 管理层（117）：全局查看 + 申报终审 + 台账/监控只读
INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(117,2074),(117,2075),(117,2076),(117,2077),(117,2078),
(117,2001),(117,2002),(117,2016),(117,2030),(117,2031),(117,2033),(117,2034),(117,2035),(117,2036),(117,2041),(117,2042),(117,2044),(117,2060),(117,2069),(117,2070),(117,2071),(117,2115),
(117,2004),(117,2047),(117,2048),(117,2050),(117,2051),(117,2055),(117,2056),(117,2057),(117,2058),(117,2122),(117,2126),(117,2127),
(117,2130),(117,2131),(117,2132),(117,2136),(117,2137),
(117,1061),(117,121),(117,122),(117,123),(117,2326),
(117,2320),(117,2321),(117,2322),
(117,2170),
(117,2200),(117,2201),
(117,2300),(117,2301),(117,2302),(117,2308),(117,2313);

-- 部门负责人（116）：本部门查看 + 材料审核 + 申报初审
INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(116,2074),(116,2075),(116,2076),(116,2077),(116,2078),
(116,2001),(116,2002),(116,2016),(116,2030),(116,2031),(116,2033),(116,2034),(116,2035),(116,2036),(116,2041),(116,2042),(116,2044),(116,2060),(116,2069),(116,2070),(116,2071),(116,2115),
(116,2004),(116,2047),(116,2048),(116,2050),(116,2051),(116,2055),(116,2056),(116,2057),(116,2058),(116,2122),(116,2126),(116,2127),
(116,2130),(116,2131),(116,2132),(116,2133),(116,2134),(116,2136),(116,2137),(116,2160),(116,2161),
(116,1061),(116,121),(116,122),(116,123),(116,2326),
(116,2320),(116,2321),(116,2322),
(116,2170),
(116,2300),(116,2301),(116,2302),(116,2308),(116,2313);

-- 项目经理（115）：本部门项目全流程管理 + 申报提交/审核 + 测试执行（不含配置）
INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(115,2074),(115,2075),(115,2076),(115,2077),(115,2078),
(115,2001),(115,2002),(115,2003),(115,2016),(115,2028),(115,2029),(115,2030),(115,2031),(115,2033),(115,2034),(115,2035),(115,2036),(115,2037),(115,2038),(115,2039),(115,2040),(115,2041),(115,2042),(115,2043),(115,2044),(115,2045),(115,2046),(115,2060),(115,2061),(115,2062),(115,2063),(115,2064),(115,2065),(115,2066),(115,2067),(115,2068),(115,2069),(115,2070),(115,2071),(115,2115),(115,2330),
(115,2004),(115,2047),(115,2048),(115,2049),(115,2050),(115,2051),(115,2052),(115,2053),(115,2054),(115,2055),(115,2056),(115,2057),(115,2058),(115,2059),(115,2122),(115,2123),(115,2124),(115,2126),(115,2127),
(115,2130),(115,2131),(115,2132),(115,2133),(115,2136),(115,2137),(115,2138),(115,2139),(115,2160),(115,2161),(115,2162),
(115,1061),(115,121),(115,122),(115,123),(115,2325),(115,2326),
(115,2320),(115,2321),(115,2322),
(115,2300),(115,2301),(115,2302),(115,2303),(115,2304),(115,2305),(115,2306),(115,2307),(115,2308),(115,2309),(115,2310),(115,2311),(115,2312),(115,2313),(115,2314),(115,2315),(115,2316),(115,2317),
(115,2170);

-- 项目成员（118）：仅本人相关项目/任务 + 材料提交 + 测试执行 + 提醒只读
INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(118,2074),(118,2075),(118,2076),(118,2077),(118,2078),
(118,2001),(118,2002),(118,2003),(118,2016),(118,2028),(118,2030),(118,2031),(118,2033),(118,2034),(118,2035),(118,2036),(118,2040),(118,2041),(118,2042),(118,2043),(118,2044),(118,2060),(118,2066),(118,2067),(118,2069),(118,2070),(118,2071),(118,2115),
(118,2004),(118,2047),(118,2048),(118,2050),(118,2051),(118,2052),(118,2053),(118,2054),(118,2055),(118,2056),(118,2057),(118,2058),(118,2122),(118,2126),(118,2127),
(118,2130),(118,2131),(118,2132),(118,2133),(118,2136),(118,2137),(118,2138),(118,2139),(118,2160),(118,2161),
(118,1061),(118,121),(118,2325),
(118,2320),(118,2321),(118,2322),
(118,2300),(118,2301),(118,2302),(118,2308),(118,2312),(118,2313),
(118,2170);

COMMIT;