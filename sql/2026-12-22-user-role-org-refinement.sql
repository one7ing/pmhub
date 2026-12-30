-- ============================================================================
-- 用户管理账号、角色与部门补齐脚本（2026-12-22）
-- 目标：清理 student/counselor/college/school/leader 等测试账号命名，
--       按真实姓名原地改名（保留 user_id，历史业务数据不断），
--       新增 pmo / qa_admin / tester / finance 四个角色与 308 财务部，
--       重新分配所有用户的部门与角色，回填部门负责人。
-- 说明：本脚本在 pmhub-system 库执行，事务内完成，可重复执行；
--       所有账号初始密码与原测试账号一致（本地开发默认 123456）。
-- ============================================================================

SET NAMES utf8mb4;
START TRANSACTION;

-- ----------------------------------------------------------------------------
-- 1. 部门：新增 308 财务部并调整一级部门顺序，回填全部负责人
-- ----------------------------------------------------------------------------
INSERT INTO sys_dept (dept_id, parent_id, ancestors, dept_name, order_num, leader, phone, email, status, del_flag, create_by, create_time)
VALUES (308, 100, '0,100', '财务部', 4, '陈静', '13800000006', 'chenjing@pmhub.dev', '0', '0', 'admin', NOW())
ON DUPLICATE KEY UPDATE
  parent_id = VALUES(parent_id),
  ancestors = VALUES(ancestors),
  dept_name = VALUES(dept_name),
  order_num = VALUES(order_num),
  leader = VALUES(leader),
  status = '0',
  del_flag = '0',
  update_by = 'admin',
  update_time = NOW();

UPDATE sys_dept SET order_num = 1, leader = '王宏', update_by = 'admin', update_time = NOW() WHERE dept_id = 300;
UPDATE sys_dept SET order_num = 2, leader = '赵磊', update_by = 'admin', update_time = NOW() WHERE dept_id = 305;
UPDATE sys_dept SET order_num = 3, leader = '李明', update_by = 'admin', update_time = NOW() WHERE dept_id = 101;
UPDATE sys_dept SET order_num = 5, leader = '周斌', update_by = 'admin', update_time = NOW() WHERE dept_id = 102;
UPDATE sys_dept SET order_num = 6, leader = '郑凯', update_by = 'admin', update_time = NOW() WHERE dept_id = 103;
UPDATE sys_dept SET order_num = 7, leader = '钱程', update_by = 'admin', update_time = NOW() WHERE dept_id = 104;
UPDATE sys_dept SET order_num = 8, leader = '王建国', update_by = 'admin', update_time = NOW() WHERE dept_id = 105;
UPDATE sys_dept SET leader = '周滔', update_by = 'admin', update_time = NOW() WHERE dept_id = 100;
UPDATE sys_dept SET leader = '刘洋', update_by = 'admin', update_time = NOW() WHERE dept_id = 301;
UPDATE sys_dept SET leader = '李娜', update_by = 'admin', update_time = NOW() WHERE dept_id = 302;
UPDATE sys_dept SET leader = '王强', update_by = 'admin', update_time = NOW() WHERE dept_id = 303;
UPDATE sys_dept SET leader = '李静', update_by = 'admin', update_time = NOW() WHERE dept_id = 304;
UPDATE sys_dept SET leader = '孙悦', update_by = 'admin', update_time = NOW() WHERE dept_id = 306;
UPDATE sys_dept SET leader = '徐峰', update_by = 'admin', update_time = NOW() WHERE dept_id = 307;

-- ----------------------------------------------------------------------------
-- 2. 角色：保留 5 个基础角色并调整数据范围，新增 4 个职能角色
-- ----------------------------------------------------------------------------
UPDATE sys_role SET data_scope = '4', remark = '本部门及下级部门项目与申报查看和初审，数据范围为本部门及以下', update_by = 'admin', update_time = NOW() WHERE role_id = 116;
UPDATE sys_role SET remark = '负责项目立项、排期、成员与成果管理，数据范围为本部门', update_by = 'admin', update_time = NOW() WHERE role_id = 115;
UPDATE sys_role SET remark = '公司级查看与申报终审，拥有全部数据范围', update_by = 'admin', update_time = NOW() WHERE role_id = 117;
UPDATE sys_role SET remark = '参与任务执行、材料提交与测试执行，数据范围为仅本人', update_by = 'admin', update_time = NOW() WHERE role_id = 118;

INSERT INTO sys_role (role_id, role_name, role_key, role_sort, data_scope, menu_check_strictly, dept_check_strictly, status, del_flag, create_by, create_time, remark)
VALUES
(121, '项目管理专员', 'pmo', 6, '1', 1, 1, '0', '0', 'admin', NOW(), '项目管理办公室：跨部门项目/台账/预算查看与预警处理，申报待办审核'),
(122, '测试管理员', 'qa_admin', 7, '3', 1, 1, '0', '0', 'admin', NOW(), '测试管理全部权限，含测试设置与用例库、报告模板配置'),
(123, '测试工程师', 'tester', 8, '5', 1, 1, '0', '0', 'admin', NOW(), '测试用例查看、计划执行与报告查看，不含测试配置和用例编辑'),
(124, '财务专员', 'finance', 9, '1', 1, 1, '0', '0', 'admin', NOW(), '项目、台账、预算经费只读与汇总导出，不做支出登记删除')
ON DUPLICATE KEY UPDATE
  role_name = VALUES(role_name),
  role_sort = VALUES(role_sort),
  data_scope = VALUES(data_scope),
  status = '0',
  del_flag = '0',
  remark = VALUES(remark),
  update_by = 'admin',
  update_time = NOW();

-- ----------------------------------------------------------------------------
-- 3. 新角色菜单授权
-- ----------------------------------------------------------------------------
DELETE FROM sys_role_menu WHERE role_id IN (121, 122, 123, 124);

-- 3.1 pmo：复制管理层只读+审批组合，去掉监控中心，补预警处理、材料审核、取消归档
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 121, rm.menu_id FROM sys_role_menu rm
WHERE rm.role_id = 117 AND rm.menu_id NOT IN (2200, 2201);
INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES (121, 2162), (121, 2134), (121, 2330);

-- 3.2 finance：复制管理层，去掉申报审批、测试管理、监控中心，仅保留项目/台账/预算/提醒只读
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 124, rm.menu_id FROM sys_role_menu rm
WHERE rm.role_id = 117
  AND rm.menu_id NOT IN (121, 122, 123, 1061, 2326, 2200, 2201, 2300, 2301, 2302, 2308, 2313);

-- 3.3 qa_admin：项目基础只读 + 测试管理全部（含测试设置）+ 提醒中心
INSERT INTO sys_role_menu (role_id, menu_id) VALUES
(122, 2001), (122, 2002), (122, 2004), (122, 2016),
(122, 2030), (122, 2031), (122, 2033), (122, 2034), (122, 2035), (122, 2036),
(122, 2041), (122, 2042), (122, 2044), (122, 2047), (122, 2048), (122, 2050),
(122, 2051), (122, 2055), (122, 2056), (122, 2057), (122, 2058), (122, 2060),
(122, 2069), (122, 2074), (122, 2075), (122, 2076), (122, 2077), (122, 2078),
(122, 2130), (122, 2131), (122, 2132), (122, 2136), (122, 2137), (122, 2160), (122, 2161),
(122, 2300), (122, 2301), (122, 2302), (122, 2303), (122, 2304), (122, 2305), (122, 2306), (122, 2307),
(122, 2308), (122, 2309), (122, 2310), (122, 2311), (122, 2312), (122, 2313), (122, 2314), (122, 2315),
(122, 2316), (122, 2317), (122, 2318),
(122, 2320), (122, 2321), (122, 2322);

-- 3.4 tester：项目基础只读 + 测试查看与计划执行 + 提醒中心
INSERT INTO sys_role_menu (role_id, menu_id) VALUES
(123, 2001), (123, 2002), (123, 2004), (123, 2016),
(123, 2030), (123, 2031), (123, 2033), (123, 2034), (123, 2035), (123, 2036),
(123, 2041), (123, 2042), (123, 2044), (123, 2047), (123, 2048), (123, 2050),
(123, 2051), (123, 2055), (123, 2056), (123, 2057), (123, 2058), (123, 2060),
(123, 2069), (123, 2074), (123, 2075), (123, 2076), (123, 2077), (123, 2078),
(123, 2130), (123, 2131), (123, 2132), (123, 2136), (123, 2137), (123, 2160), (123, 2161),
(123, 2300), (123, 2301), (123, 2302), (123, 2308), (123, 2312), (123, 2313),
(123, 2320), (123, 2321), (123, 2322);

-- ----------------------------------------------------------------------------
-- 4. 用户：现有 21 个账号按 user_id 原地改账号、姓名、部门（保留业务数据关联）
-- ----------------------------------------------------------------------------
UPDATE sys_user SET user_name = 'admin', nick_name = '周滔', dept_id = 100, email = 'admin@pmhub.dev', phonenumber = '13800000001', update_by = 'admin', update_time = NOW() WHERE user_id = 1;
UPDATE sys_user SET user_name = 'zhouyuwei', nick_name = '周雨薇', dept_id = 102, email = 'zhouyuwei@pmhub.dev', phonenumber = '13800000002', update_by = 'admin', update_time = NOW() WHERE user_id = 2;
UPDATE sys_user SET user_name = 'lisiyuan', nick_name = '李思远', dept_id = 102, email = 'lisiyuan@pmhub.dev', phonenumber = '13800000003', update_by = 'admin', update_time = NOW() WHERE user_id = 3;
UPDATE sys_user SET user_name = 'wangjiahe', nick_name = '王嘉禾', dept_id = 304, email = 'wangjiahe@pmhub.dev', phonenumber = '13800000004', update_by = 'admin', update_time = NOW() WHERE user_id = 4;
UPDATE sys_user SET user_name = 'sunke', nick_name = '孙可', dept_id = 304, email = 'sunke@pmhub.dev', phonenumber = '13800000005', update_by = 'admin', update_time = NOW() WHERE user_id = 5;
UPDATE sys_user SET user_name = 'zhaomin', nick_name = '赵敏', dept_id = 104, email = 'zhaomin@pmhub.dev', phonenumber = '13800000006', update_by = 'admin', update_time = NOW() WHERE user_id = 6;
UPDATE sys_user SET user_name = 'limin', nick_name = '刘敏', dept_id = 101, email = 'limin@pmhub.dev', phonenumber = '13800000007', update_by = 'admin', update_time = NOW() WHERE user_id = 7;
UPDATE sys_user SET user_name = 'zhangwei', nick_name = '张伟', dept_id = 305, email = 'zhangwei@pmhub.dev', phonenumber = '13800000008', update_by = 'admin', update_time = NOW() WHERE user_id = 8;
UPDATE sys_user SET user_name = 'wangjianguo', nick_name = '王建国', dept_id = 105, email = 'wangjianguo@pmhub.dev', phonenumber = '13800000009', update_by = 'admin', update_time = NOW() WHERE user_id = 9;
UPDATE sys_user SET user_name = 'liuyang', nick_name = '刘洋', dept_id = 301, email = 'liuyang@pmhub.dev', phonenumber = '13800000010', update_by = 'admin', update_time = NOW() WHERE user_id = 301;
UPDATE sys_user SET user_name = 'lijing', nick_name = '李静', dept_id = 304, email = 'lijing@pmhub.dev', phonenumber = '13800000011', update_by = 'admin', update_time = NOW() WHERE user_id = 302;
UPDATE sys_user SET user_name = 'wanghong', nick_name = '王宏', dept_id = 300, email = 'wanghong@pmhub.dev', phonenumber = '13800000012', update_by = 'admin', update_time = NOW() WHERE user_id = 303;
UPDATE sys_user SET user_name = 'zhaolei', nick_name = '赵磊', dept_id = 305, email = 'zhaolei@pmhub.dev', phonenumber = '13800000013', update_by = 'admin', update_time = NOW() WHERE user_id = 304;
UPDATE sys_user SET user_name = 'lina', nick_name = '李娜', dept_id = 302, email = 'lina@pmhub.dev', phonenumber = '13800000014', update_by = 'admin', update_time = NOW() WHERE user_id = 305;
UPDATE sys_user SET user_name = 'wangqiang', nick_name = '王强', dept_id = 303, email = 'wangqiang@pmhub.dev', phonenumber = '13800000015', update_by = 'admin', update_time = NOW() WHERE user_id = 306;
UPDATE sys_user SET user_name = 'hejing', nick_name = '何静', dept_id = 103, email = 'hejing@pmhub.dev', phonenumber = '13800000016', update_by = 'admin', update_time = NOW() WHERE user_id = 307;
UPDATE sys_user SET user_name = 'sunyue', nick_name = '孙悦', dept_id = 306, email = 'sunyue@pmhub.dev', phonenumber = '13800000017', update_by = 'admin', update_time = NOW() WHERE user_id = 308;
UPDATE sys_user SET user_name = 'liming', nick_name = '李明', dept_id = 101, email = 'liming@pmhub.dev', phonenumber = '13800000018', update_by = 'admin', update_time = NOW() WHERE user_id = 309;
UPDATE sys_user SET user_name = 'zhoubin', nick_name = '周斌', dept_id = 102, email = 'zhoubin@pmhub.dev', phonenumber = '13800000019', update_by = 'admin', update_time = NOW() WHERE user_id = 310;
UPDATE sys_user SET user_name = 'zhengkai', nick_name = '郑凯', dept_id = 103, email = 'zhengkai@pmhub.dev', phonenumber = '13800000020', update_by = 'admin', update_time = NOW() WHERE user_id = 311;
UPDATE sys_user SET user_name = 'qiancheng', nick_name = '钱程', dept_id = 104, email = 'qiancheng@pmhub.dev', phonenumber = '13800000021', update_by = 'admin', update_time = NOW() WHERE user_id = 312;

-- ----------------------------------------------------------------------------
-- 5. 新增 8 个账号（初始密码哈希与现有本地账号 123456 一致）
-- ----------------------------------------------------------------------------
INSERT IGNORE INTO sys_user (dept_id, user_name, nick_name, user_type, email, phonenumber, sex, avatar, password, status, del_flag, create_by, create_time, remark)
VALUES
(308, 'chenjing', '陈静', '00', 'chenjing@pmhub.dev', '13800000022', '1', '', '$2a$10$wSPYZT8odUQRWhWClYjutuD5LumuhYAcqERzYH8r/L2AWDdvtEF/q', '0', '0', 'admin', NOW(), '财务专员'),
(301, 'zhouting', '周婷', '00', 'zhouting@pmhub.dev', '13800000023', '1', '', '$2a$10$wSPYZT8odUQRWhWClYjutuD5LumuhYAcqERzYH8r/L2AWDdvtEF/q', '0', '0', 'admin', NOW(), '项目成员'),
(302, 'chenchen', '陈晨', '00', 'chenchen@pmhub.dev', '13800000024', '0', '', '$2a$10$wSPYZT8odUQRWhWClYjutuD5LumuhYAcqERzYH8r/L2AWDdvtEF/q', '0', '0', 'admin', NOW(), '项目成员'),
(303, 'zhaoyang', '赵阳', '00', 'zhaoyang@pmhub.dev', '13800000025', '0', '', '$2a$10$wSPYZT8odUQRWhWClYjutuD5LumuhYAcqERzYH8r/L2AWDdvtEF/q', '0', '0', 'admin', NOW(), '项目成员'),
(102, 'wangfang', '王芳', '00', 'wangfang@pmhub.dev', '13800000026', '1', '', '$2a$10$wSPYZT8odUQRWhWClYjutuD5LumuhYAcqERzYH8r/L2AWDdvtEF/q', '0', '0', 'admin', NOW(), '项目经理'),
(105, 'wuqian', '吴倩', '00', 'wuqian@pmhub.dev', '13800000027', '1', '', '$2a$10$wSPYZT8odUQRWhWClYjutuD5LumuhYAcqERzYH8r/L2AWDdvtEF/q', '0', '0', 'admin', NOW(), '项目经理'),
(105, 'linlin', '林琳', '00', 'linlin@pmhub.dev', '13800000028', '1', '', '$2a$10$wSPYZT8odUQRWhWClYjutuD5LumuhYAcqERzYH8r/L2AWDdvtEF/q', '0', '0', 'admin', NOW(), '项目成员'),
(307, 'xufeng', '徐峰', '00', 'xufeng@pmhub.dev', '13800000029', '0', '', '$2a$10$wSPYZT8odUQRWhWClYjutuD5LumuhYAcqERzYH8r/L2AWDdvtEF/q', '0', '0', 'admin', NOW(), '项目经理');
-- 若脚本重复执行，以上 insert 可能因 user_name 唯一键报错，改用忽略方式兜底
-- （重复执行时账号已存在，下面的 UPDATE 会保证部门与昵称最新）

-- 更新新增账号信息（保证重复执行幂等）
UPDATE sys_user SET dept_id = 308, nick_name = '陈静', update_by = 'admin', update_time = NOW() WHERE user_name = 'chenjing';
UPDATE sys_user SET dept_id = 301, nick_name = '周婷', update_by = 'admin', update_time = NOW() WHERE user_name = 'zhouting';
UPDATE sys_user SET dept_id = 302, nick_name = '陈晨', update_by = 'admin', update_time = NOW() WHERE user_name = 'chenchen';
UPDATE sys_user SET dept_id = 303, nick_name = '赵阳', update_by = 'admin', update_time = NOW() WHERE user_name = 'zhaoyang';
UPDATE sys_user SET dept_id = 102, nick_name = '王芳', update_by = 'admin', update_time = NOW() WHERE user_name = 'wangfang';
UPDATE sys_user SET dept_id = 105, nick_name = '吴倩', update_by = 'admin', update_time = NOW() WHERE user_name = 'wuqian';
UPDATE sys_user SET dept_id = 105, nick_name = '林琳', update_by = 'admin', update_time = NOW() WHERE user_name = 'linlin';
UPDATE sys_user SET dept_id = 307, nick_name = '徐峰', update_by = 'admin', update_time = NOW() WHERE user_name = 'xufeng';

-- ----------------------------------------------------------------------------
-- 6. 重建全部用户角色关联（按账号映射，保证每个账号角色唯一确定）
-- ----------------------------------------------------------------------------
DELETE ur FROM sys_user_role ur JOIN sys_user u ON ur.user_id = u.user_id
WHERE u.user_name IN ('admin','zhouyuwei','lisiyuan','wangjiahe','sunke','zhaomin','limin','zhangwei','wangjianguo','liuyang','lijing','wanghong','zhaolei','lina','wangqiang','hejing','sunyue','liming','zhoubin','zhengkai','qiancheng','chenjing','zhouting','chenchen','zhaoyang','wangfang','wuqian','linlin','xufeng');

INSERT INTO sys_user_role (user_id, role_id)
SELECT u.user_id, r.role_id
FROM sys_user u
JOIN (
  SELECT 'admin' AS user_name, 'admin' AS role_key
  UNION ALL SELECT 'zhouyuwei', 'member'
  UNION ALL SELECT 'lisiyuan', 'member'
  UNION ALL SELECT 'wangjiahe', 'tester'
  UNION ALL SELECT 'sunke', 'tester'
  UNION ALL SELECT 'zhaomin', 'project_manager'
  UNION ALL SELECT 'limin', 'member'
  UNION ALL SELECT 'zhangwei', 'pmo'
  UNION ALL SELECT 'wangjianguo', 'dept_leader'
  UNION ALL SELECT 'liuyang', 'project_manager'
  UNION ALL SELECT 'lijing', 'dept_leader'
  UNION ALL SELECT 'lijing', 'qa_admin'
  UNION ALL SELECT 'wanghong', 'dept_leader'
  UNION ALL SELECT 'zhaolei', 'management'
  UNION ALL SELECT 'lina', 'project_manager'
  UNION ALL SELECT 'wangqiang', 'project_manager'
  UNION ALL SELECT 'hejing', 'project_manager'
  UNION ALL SELECT 'sunyue', 'project_manager'
  UNION ALL SELECT 'liming', 'dept_leader'
  UNION ALL SELECT 'zhoubin', 'dept_leader'
  UNION ALL SELECT 'zhengkai', 'dept_leader'
  UNION ALL SELECT 'qiancheng', 'dept_leader'
  UNION ALL SELECT 'chenjing', 'finance'
  UNION ALL SELECT 'zhouting', 'member'
  UNION ALL SELECT 'chenchen', 'member'
  UNION ALL SELECT 'zhaoyang', 'member'
  UNION ALL SELECT 'wangfang', 'project_manager'
  UNION ALL SELECT 'wuqian', 'project_manager'
  UNION ALL SELECT 'linlin', 'member'
  UNION ALL SELECT 'xufeng', 'project_manager'
) m ON u.user_name = m.user_name
JOIN sys_role r ON r.role_key = m.role_key AND r.del_flag = '0' AND r.status = '0';

-- 保证本次整理的 29 个账号全部处于启用、未删除状态（原 user_id=7 曾被逻辑删除）
UPDATE sys_user SET status = '0', del_flag = '0', update_by = 'admin', update_time = NOW()
WHERE user_name IN ('admin','zhouyuwei','lisiyuan','wangjiahe','sunke','zhaomin','limin','zhangwei','wangjianguo','liuyang','lijing','wanghong','zhaolei','lina','wangqiang','hejing','sunyue','liming','zhoubin','zhengkai','qiancheng','chenjing','zhouting','chenchen','zhaoyang','wangfang','wuqian','linlin','xufeng');

COMMIT;