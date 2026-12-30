-- PmHub 演示数据：把前端 mock 中的项目 / 任务 / 成员 / 申报 / 预警落库
-- 执行时间：2026-11-26
-- 说明：保留原有账号与学院组织，补充 mock 中的演示人员；业务演示数据按 mock 重建

SET FOREIGN_KEY_CHECKS = 0;

-- ============================================================
-- 1. 系统：演示人员与部门（保留原学院账号）
-- ============================================================
USE pmhub-system;

INSERT INTO sys_dept (dept_id, parent_id, ancestors, dept_name, order_num, leader, phone, email, status, del_flag, create_by, create_time)
VALUES
 (101, 100, '0,100', '研发中心', 5, '陈昊', '13800000001', 'chenhao@pmhub.dev', '0', '0', 'admin', NOW()),
 (102, 100, '0,100', '产品中心', 6, '李思远', '13800000003', 'lisiyuan@pmhub.dev', '0', '0', 'admin', NOW()),
 (103, 100, '0,100', '市场中心', 7, '孙可', '13800000005', 'sunke@pmhub.dev', '0', '0', 'admin', NOW()),
 (104, 100, '0,100', '运维中心', 8, '王嘉禾', '13800000004', 'wangjiahe@pmhub.dev', '0', '0', 'admin', NOW()),
 (105, 100, '0,100', '交付中心', 9, '赵敏', '13800000006', 'zhaomin@pmhub.dev', '0', '0', 'admin', NOW())
ON DUPLICATE KEY UPDATE dept_name = VALUES(dept_name), leader = VALUES(leader), update_time = NOW();

SET @pwd = (SELECT password FROM sys_user WHERE user_id = 1);

INSERT INTO sys_user (user_id, dept_id, user_name, nick_name, user_type, email, phonenumber, sex, avatar, password, status, del_flag, create_by, create_time)
VALUES
 (2, 102, 'zhouyuwei', '周雨薇', '00', 'zhouyuwei@pmhub.dev', '13800000002', '1', '', @pwd, '0', '0', 'admin', '2026-02-11 10:20:00'),
 (3, 102, 'lisiyuan', '李思远', '00', 'lisiyuan@pmhub.dev', '13800000003', '0', '', @pwd, '0', '0', 'admin', '2026-02-11 10:22:00'),
 (4, 104, 'wangjiahe', '王嘉禾', '00', 'wangjiahe@pmhub.dev', '13800000004', '0', '', @pwd, '0', '0', 'admin', '2026-03-02 14:00:00'),
 (5, 103, 'sunke', '孙可', '00', 'sunke@pmhub.dev', '13800000005', '0', '', @pwd, '0', '0', 'admin', '2026-03-02 14:05:00'),
 (6, 105, 'zhaomin', '赵敏', '00', 'zhaomin@pmhub.dev', '13800000006', '1', '', @pwd, '0', '0', 'admin', '2026-03-18 09:40:00'),
 (7, 101, 'liuyinuo', '刘一诺', '00', 'liuyinuo@pmhub.dev', '13800000007', '1', '', @pwd, '0', '0', 'admin', '2026-04-06 11:10:00'),
 (8, 101, 'zhangzhuguan', '张主管', '00', 'zhang@pmhub.dev', '13800000008', '0', '', @pwd, '0', '0', 'admin', '2026-01-20 08:30:00'),
 (9, 105, 'wangyuanzhang', '王总监', '00', 'wang@pmhub.dev', '13800000009', '0', '', @pwd, '0', '0', 'admin', '2026-01-20 08:35:00')
ON DUPLICATE KEY UPDATE nick_name = VALUES(nick_name), dept_id = VALUES(dept_id), email = VALUES(email), phonenumber = VALUES(phonenumber), update_time = NOW();

INSERT INTO sys_user_role (user_id, role_id)
SELECT 2, 118 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_user_role WHERE user_id = 2 AND role_id = 118);
INSERT INTO sys_user_role (user_id, role_id)
SELECT 3, 118 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_user_role WHERE user_id = 3 AND role_id = 118);
INSERT INTO sys_user_role (user_id, role_id)
SELECT 4, 118 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_user_role WHERE user_id = 4 AND role_id = 118);
INSERT INTO sys_user_role (user_id, role_id)
SELECT 5, 118 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_user_role WHERE user_id = 5 AND role_id = 118);
INSERT INTO sys_user_role (user_id, role_id)
SELECT 6, 118 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_user_role WHERE user_id = 6 AND role_id = 118);
INSERT INTO sys_user_role (user_id, role_id)
SELECT 7, 118 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_user_role WHERE user_id = 7 AND role_id = 118);
INSERT INTO sys_user_role (user_id, role_id)
SELECT 8, 115 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_user_role WHERE user_id = 8 AND role_id = 115);
INSERT INTO sys_user_role (user_id, role_id)
SELECT 9, 116 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM sys_user_role WHERE user_id = 9 AND role_id = 116);
UPDATE sys_user_role SET role_id = 116 WHERE user_id = 9;

UPDATE sys_user SET nick_name = '陈昊', dept_id = 101, email = 'chenhao@pmhub.dev', phonenumber = '13800000001', update_time = NOW() WHERE user_id = 1;

-- ============================================================
-- 2. 项目：按 mock 重建 8 个项目与阶段
-- ============================================================
USE pmhub-project;

UPDATE pmhub_project SET deleted = 1, deleted_time = NOW() WHERE id NOT LIKE 'p-100%';
UPDATE pmhub_project_task SET deleted = 1, deleted_time = NOW() WHERE id NOT LIKE 't-00%';
DELETE FROM pmhub_project_member;
DELETE FROM pmhub_project_file;
DELETE FROM pmhub_project_log;
DELETE FROM pmhub_project_collection;
DELETE FROM pmhub_project_stage WHERE project_id LIKE 'p-100%';

INSERT INTO pmhub_project
 (id, project_code, project_name, description, close_begin_time, close_end_time, stage_code, type, `prefix`, deleted, archived, published, project_process, created_by, created_time, updated_by, updated_time, user_id, status, run_stage, project_stage_id, apply_no, college_id, college_name, leader_name, advisor_name, category, budget, plan_mid_time, plan_finish_time)
VALUES
 ('p-1001','MH20260012','设备运维知识智能检索平台','整合设备手册、维修工单与巡检影像，构建多模态知识库，支持图像、语音与文本的跨模态检索。','2026-05-01 00:00:00','2027-04-30 00:00:00',1,0,'MH2026',0,0,1,62.00,'admin','2026-04-18 09:12:00','admin',NOW(),1,1,1,'s-1001-1','SB202604170012',300,'研发中心','陈昊','张主管','研发项目',24000.00,'2026-11-30 00:00:00','2027-04-30 00:00:00'),
 ('p-1002','MH20260007','研发效能平台与持续集成流水线重构','统一 12 个研发团队的构建发布流程，配套流水线模板与工程效能看板。','2026-04-01 00:00:00','2027-03-31 00:00:00',1,0,'MH2026',0,0,1,48.00,'admin','2026-03-30 14:20:00','admin',NOW(),1,1,2,'s-1002-1','SB202604170007',300,'产品中心','李思远','张主管','技改项目',18000.00,'2026-11-15 00:00:00','2027-03-31 00:00:00'),
 ('p-1003','MH20260003','核心业务链路可观测性与告警治理','覆盖 18 个核心服务，建立指标基线与告警分级策略，产出可复用的值班手册。','2026-05-10 00:00:00','2027-05-09 00:00:00',1,0,'MH2026',0,0,1,35.00,'admin','2026-04-02 10:05:00','admin',NOW(),1,1,1,'s-1003-1','SB202604170003',300,'数据智能中心','周雨薇','张主管','研发项目',30000.00,'2026-12-01 00:00:00','2027-05-09 00:00:00'),
 ('p-1004','MH20250086','面向门店的智能导购与库存协同应用','为 6 个区域门店提供智能导购与库存协同，累计服务顾客 3.2 万人次。','2025-05-01 00:00:00','2026-04-30 00:00:00',1,0,'MH2025',0,0,1,100.00,'admin','2025-04-15 08:40:00','admin',NOW(),1,2,3,'s-1004-1','SB202504170086',300,'运维中心','王嘉禾','陈主管','数字化项目',12000.00,'2025-11-01 00:00:00','2026-04-30 00:00:00'),
 ('p-1005','MH20260019','实验室设备资产智能台账与预警系统','用 RFID + 视觉识别做资产出入库自动登记，超期未归自动预警到设备管理员。','2026-06-01 00:00:00','2027-05-31 00:00:00',1,0,'MH2026',0,0,1,22.00,'admin','2026-05-06 16:32:00','admin',NOW(),1,1,1,'s-1005-1','SB202604170019',300,'研发中心','陈昊','张主管','研发项目',22000.00,'2026-12-15 00:00:00','2027-05-31 00:00:00'),
 ('p-1006','MH20250091','客户服务知识库与工单自动分派体系','因外部供应商合作终止，项目于 2026 年 3 月终止。','2025-05-01 00:00:00','2026-04-30 00:00:00',1,0,'MH2025',1,0,1,18.00,'admin','2025-04-20 11:10:00','admin',NOW(),1,1,9,'s-1006-1','SB202504170091',300,'交付中心','赵敏','刘主管','技改项目',16000.00,'2025-11-01 00:00:00','2026-04-30 00:00:00'),
 ('p-1007','MH20260024','基于知识图谱的运营素材智能推荐','抽取教材知识点与思政元素构建图谱，为编辑与教研人员提供素材推荐。','2026-06-10 00:00:00','2027-06-09 00:00:00',1,0,'MH2026',0,0,1,8.00,'admin','2026-05-20 09:00:00','admin',NOW(),1,1,1,'s-1007-1','SB202604170024',300,'市场中心','孙可','陈主管','研发项目',26000.00,'2026-12-20 00:00:00','2027-06-09 00:00:00'),
 ('p-1008','MH20250078','园区物资循环领用与碳积分激励平台','一学年内完成 1.8 万册二手书流转，累计碳积分 42 万分。','2025-04-20 00:00:00','2026-04-19 00:00:00',1,0,'MH2025',0,0,1,100.00,'admin','2025-04-02 13:00:00','admin',NOW(),1,2,3,'s-1008-1','SB202504170078',300,'交付中心','李思远','刘主管','数字化项目',20000.00,'2025-10-01 00:00:00','2026-04-19 00:00:00');

INSERT INTO pmhub_project_stage (id, stage_code, stage_name, description, project_id, deleted, created_by, created_time, updated_by, updated_time)
SELECT CONCAT('s-', p.id, '-', n.i), n.i, n.name, '', p.id, 0, 'admin', NOW(), 'admin', NOW()
FROM pmhub_project p
JOIN (SELECT 1 i, '需求调研' name UNION ALL SELECT 2, '方案设计' UNION ALL SELECT 3, '开发实现' UNION ALL SELECT 4, '测试验收') n
WHERE p.id LIKE 'p-100%';

-- ============================================================
-- 3. 任务：mock 中的 8 条工作项
-- ============================================================
INSERT INTO pmhub_project_task
 (id, created_by, created_time, updated_by, updated_time, task_name, project_id, task_priority, duration, is_milestone, user_id, project_stage_id, description, begin_time, end_time, close_time, task_pid, assign_to, status, execute_status, task_process, deleted, task_flow, task_type_id)
VALUES
 ('t-001','admin','2026-11-16 10:00:00','admin',NOW(),'整理设备手册与维修工单样本集','p-1001',0,2,0,1,'s-1001-1','对齐设备分类与工单字段规范，补齐图像、语音样本的授权信息。','2026-11-18 09:00:00','2026-11-28 18:00:00','2026-11-28 18:00:00',NULL,'陈昊',1,1,70.00,0,NULL,NULL),
 ('t-002','admin','2026-11-20 15:12:00','admin',NOW(),'跨模态检索召回率评测集搭建','p-1001',1,6,0,2,'s-1001-2','构建 500 组“图-文-音”查询对，覆盖 6 类设备与工单场景。','2026-11-27 09:00:00','2026-12-05 18:00:00','2026-12-05 18:00:00',NULL,'周雨薇',0,0,0.00,0,NULL,NULL),
 ('t-003','admin','2026-11-08 09:30:00','admin',NOW(),'第 3 期研发工作坊排期与物料','p-1002',0,12,0,3,'s-1002-3','确定 12 个部门的培训场地与讲师，输出课程包印刷稿。','2026-11-10 09:00:00','2026-11-22 18:00:00','2026-11-22 18:00:00',NULL,'李思远',3,1,45.00,0,NULL,NULL),
 ('t-004','admin','2026-11-21 11:20:00','admin',NOW(),'涪陵段第 4 批水样采集与送检','p-1003',2,7,0,2,'s-1003-3','按 SOP 采集 6 个断面表层水样，冷链送实验室。','2026-11-24 09:00:00','2026-12-02 18:00:00','2026-12-02 18:00:00',NULL,'周雨薇',1,1,30.00,0,NULL,NULL),
 ('t-005','admin','2026-11-06 14:00:00','admin',NOW(),'RFID 读写器选型与压力测试','p-1005',1,5,0,1,'s-1005-2','对比 3 家厂商读写器，完成 200 标签并发识别测试。','2026-11-10 09:00:00','2026-11-20 18:00:00','2026-11-20 18:00:00',NULL,'陈昊',2,2,100.00,0,NULL,NULL),
 ('t-006','admin','2026-11-25 09:10:00','admin',NOW(),'超期未归预警规则配置','p-1005',2,11,0,5,'s-1005-3','按危化品类别配置归还时限，超期推送给安全员与直属主管。','2026-12-01 09:00:00','2026-12-12 18:00:00','2026-12-12 18:00:00',NULL,'孙可',0,0,0.00,0,NULL,NULL),
 ('t-007','admin','2026-11-23 16:40:00','admin',NOW(),'教材知识点抽取脚本联调','p-1007',1,8,0,5,'s-1007-1','对 3 本教材做章节切分与实体识别，评估抽取准确率。','2026-11-25 09:00:00','2026-12-08 18:00:00','2026-12-08 18:00:00',NULL,'孙可',1,1,55.00,0,NULL,NULL),
 ('t-008','admin','2026-11-25 10:00:00','admin',NOW(),'检索接口鉴权与限流方案','p-1001',3,9,0,4,'s-1001-3','统一账号走网关鉴权，外部开放接口按 QPS 限流。','2026-12-10 09:00:00','2026-12-20 18:00:00','2026-12-20 18:00:00',NULL,'王嘉禾',0,0,0.00,0,NULL,NULL);

-- ============================================================
-- 4. 成员 / 文件 / 动态 / 收藏
-- ============================================================
INSERT INTO pmhub_project_member (id, pt_id, user_id, joined_time, created_by, created_time, updated_by, updated_time, type, creator)
SELECT CONCAT('m-', p.id, '-', u.uid), p.id, u.uid, '2026-04-18 09:12:00', 'admin', NOW(), 'admin', NOW(), 'project', IF(u.uid = 1, 1, 0)
FROM pmhub_project p
JOIN (SELECT 1 uid UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6) u
WHERE p.id LIKE 'p-100%';

INSERT INTO pmhub_project_file (id, type, pt_id, file_name, file_size, extension, file_url, deleted, created_by, created_time, updated_by, updated_time, user_id, project_id, path_name, version, is_latest, biz_type, audit_status)
SELECT CONCAT('f', f.n, '-', p.id), 'file', p.id, f.name, f.size, f.ext, CONCAT('/profile/upload/demo/', f.name), 0, 'admin', f.ts, 'admin', NOW(), f.uid, p.id, f.name, f.ver, 1, f.biz, 0
FROM pmhub_project p
JOIN (
 SELECT 1 n,'立项申请书_终版.pdf' name,2411724 size,'pdf' ext,'2026-04-17 10:12:00' ts,1 uid,3 ver,'申报材料' biz
 UNION ALL SELECT 2,'中期检查报告.docx',812345,'docx','2026-11-20 10:30:00',2,1,'中期材料'
 UNION ALL SELECT 3,'检索接口设计_v1.1.pdf',1523456,'pdf','2026-11-24 11:05:00',4,2,'过程材料'
 UNION ALL SELECT 4,'经费使用明细.xlsx',45211,'xlsx','2026-11-18 16:40:00',1,1,'过程材料'
) f
WHERE p.id LIKE 'p-100%';

INSERT INTO pmhub_project_log (id, user_id, type, operate_type, content, remark, pt_id, to_user_id, created_by, created_time, updated_by, updated_time, log_type, project_id, icon)
SELECT CONCAT('l', l.n, '-', p.id), l.uid, 'project', l.op, l.remark, l.remark, p.id, NULL, 'admin', l.ts, 'admin', NOW(), 0, p.id, NULL
FROM pmhub_project p
JOIN (
 SELECT 1 n,1 uid,'edit' op,'更新了任务：整理设备手册与维修工单样本集，进度 55% → 70%' remark,'2026-11-25 18:20:00' ts
 UNION ALL SELECT 2,2,'create','新增了任务：跨模态检索召回率评测集搭建','2026-11-25 15:12:00'
 UNION ALL SELECT 3,4,'upload','上传了文件：检索接口设计_v1.1.pdf（2.4 MB）','2026-11-24 11:05:00'
 UNION ALL SELECT 4,1,'member','调整了成员：孙可加入项目','2026-11-20 09:30:00'
 UNION ALL SELECT 5,1,'create','创建了项目，来源申报单 SB202604170012','2026-04-18 09:12:00'
) l
WHERE p.id LIKE 'p-100%';

INSERT INTO pmhub_project_collection (id, created_by, created_time, updated_by, updated_time, project_id, user_id)
VALUES ('c-p-1001','admin',NOW(),'admin',NOW(),'p-1001',1),
       ('c-p-1003','admin',NOW(),'admin',NOW(),'p-1003',1),
       ('c-p-1007','admin',NOW(),'admin',NOW(),'p-1007',1);

-- ============================================================
-- 5. 申报单：mock 中的 5 条
-- ============================================================
USE pmhub-workflow;
UPDATE pmhub_apply SET deleted = 1, updated_time = NOW() WHERE id NOT LIKE 'a-2026-%';

INSERT INTO pmhub_apply
 (id, apply_no, project_name, category, description, college_id, college_name, leader_id, leader_name, advisor_id, advisor_name, member_json, budget, begin_time, end_time, attachment_ids, status, current_node, current_approver_id, round, version, last_comment, submitted_time, finished_time, created_by, created_time, updated_by, updated_time, deleted)
VALUES
 ('a-2026-0412','SB202604170012','设备运维知识智能检索平台','研发项目','整合设备手册、维修工单与巡检影像，构建多模态知识库。',300,'研发中心',1,'陈昊',8,'张主管','[]',24000.00,'2026-05-01','2027-04-30','','APPROVED','SCHOOL',9,1,1,'综合评分 86.5，同意立项。','2026-04-17 10:30:00','2026-04-26 17:00:00','admin','2026-04-17 10:22:00','admin',NOW(),0),
 ('a-2026-0521','SB202605170031','面向新员工的 AI 编程训练课程包','技改项目','面向入职 1 年内员工的分层编程训练课程与实战题库。',300,'研发中心',7,'刘一诺',8,'张主管','[]',18000.00,'2026-06-01','2027-05-31','','PENDING','COLLEGE',9,1,1,NULL,'2026-05-17 09:30:00',NULL,'liuyinuo','2026-05-17 09:05:00','liuyinuo',NOW(),0),
 ('a-2026-0603','SB202606170044','园区夜间出行安全热力图与巡防调度','研发项目','融合门禁、照明与巡防轨迹，输出夜间安全热力图。',300,'产品中心',3,'李思远',8,'张主管','[]',12000.00,'2026-07-01','2027-06-30','','REJECTED','COUNSELOR',8,1,1,'预算科目中设备费占比超过 60%，请调整后重新提交。','2026-06-17 16:00:00','2026-06-18 09:20:00','lisiyuan','2026-06-17 15:40:00','lisiyuan',NOW(),0),
 ('a-2026-0611','SB202606170052','土家织锦纹样数字化保护与文创转化','数字化项目','对土家织锦纹样做高清采集、矢量化与文创衍生设计。',300,'市场中心',2,'周雨薇',8,'张主管','[]',30000.00,'2026-12-01','2027-11-30','','DRAFT',NULL,NULL,1,1,NULL,NULL,NULL,'zhouyuwei','2026-11-24 20:10:00','zhouyuwei',NOW(),0),
 ('a-2026-0620','SB202607170063','员工心理测评与干预助手','研发项目','基于量表与对话数据的心理风险识别与干预建议。',300,'交付中心',6,'赵敏',9,'王总监','[]',22000.00,'2026-08-01','2027-07-31','','PENDING','SCHOOL',9,1,1,NULL,'2026-07-17 11:30:00',NULL,'zhaomin','2026-07-17 11:00:00','zhaomin',NOW(),0);

-- ============================================================
-- 6. 预警提醒：mock 中的 5 条（project 服务读取 pmhub_project_task_notify）
-- ============================================================
USE pmhub-project;
DELETE FROM pmhub_project_task_notify;
INSERT INTO pmhub_project_task_notify
 (id, task_id, user_id, project_id, overdue, close_time, task_name, biz_type, biz_id, notify_type, notify_level, title, content, read_status, handle_status, handle_time, notify_date, created_time, updated_time)
VALUES
 ('n1','t-002',1,'p-1001',0,'2026-12-05 18:00:00','跨模态检索召回率评测集搭建','TASK','t-002','TASK_NEAR',2,'「跨模态检索召回率评测集搭建」将在 3 天后到期','任务当前进度 0%，负责人周雨薇，请及时跟进。',0,0,NULL,'2026-11-26','2026-11-26 08:30:00',NOW()),
 ('n2','t-003',1,'p-1002',1,'2026-11-22 18:00:00','第 3 期研发工作坊排期与物料','TASK','t-003','TASK_OVERDUE',3,'「第 3 期研发工作坊排期与物料」已逾期 4 天','任务截止 2026-11-22，当前进度 45%。',0,0,NULL,'2026-11-26','2026-11-26 08:00:00',NOW()),
 ('n3',NULL,1,'p-1001',0,NULL,NULL,'APPLY','a-2026-0521','APPLY_TODO',1,'刘一诺的申报单等待归口部门审核','申报单 SB202605170031 已停留 12 小时。',1,0,NULL,'2026-11-25','2026-11-25 09:12:00',NOW()),
 ('n4','t-002',1,'p-1001',0,'2026-12-05 18:00:00','中期检查材料已提交','MATERIAL','p-1001','MATERIAL_MID',1,'中期检查材料已提交，等待直属主管审核','项目「设备运维知识智能检索平台」已提交 6 份材料。',1,1,'2026-11-20 10:30:00','2026-11-20','2026-11-20 10:30:00',NOW()),
 ('n5',NULL,1,NULL,0,NULL,NULL,'SYSTEM',NULL,'SYSTEM',1,'2026 年度项目结项验收工作安排','结项材料提交截止 2026-12-15，请各项目组提前准备。',1,0,NULL,'2026-11-18','2026-11-18 15:00:00',NOW());

-- ============================================================
-- 7. 通知发件箱：mock 中的 5 条
-- ============================================================
USE pmhub-workflow;
DELETE FROM pmhub_notify_outbox;
INSERT INTO pmhub_notify_outbox
 (id, msg_key, biz_type, biz_id, round, channel, receiver_id, receiver_name, receiver_addr, title, content, status, retry_count, next_time, error_msg, sent_time, created_time, updated_time)
VALUES
 (9001,'APPLY_TODO:12:1','APPLY_TODO','12',1,'EMAIL',8,'张主管','zhang@pmhub.dev','【待办】SB202604170012 等待你初审','陈昊提交的「设备运维知识智能检索平台」已进入直属主管初审节点，请在 3 个工作日内处理。',1,0,'2026-11-26 10:12:00','','2026-11-26 10:12:05','2026-11-26 10:12:00','2026-11-26 10:12:05'),
 (9002,'APPLY_TODO:12:2','APPLY_TODO','12',2,'WECOM',9,'王总监','wang@pmhub.dev','【待办】SB202604170012 等待你审核','申报单已通过初审，进入归口部门审核节点。',2,5,'2026-11-26 09:40:00','企业微信接口返回 45009：接口调用超过限制，重试 5 次后放弃','','2026-11-26 09:10:00','2026-11-26 09:40:00'),
 (9003,'APPLY_REJECT:15:1','APPLY_REJECT','15',1,'EMAIL',5,'孙可','sun@pmhub.dev','【驳回】SB202604170031 被驳回','驳回节点：直属主管初审；意见：预算明细缺少三项询价记录。',1,1,'2026-11-25 17:22:00','','2026-11-25 17:22:31','2026-11-25 17:20:00','2026-11-25 17:22:31'),
 (9004,'APPLY_PASS:9:1','APPLY_PASS','9',1,'LOG',2,'周雨薇','zhou@pmhub.dev','【通过】SB202604170003 已立项','全部审批节点通过，已生成立项单，项目编号 MH20260003。',1,0,'2026-11-24 15:00:00','','2026-11-24 15:00:02','2026-11-24 15:00:00','2026-11-24 15:00:02'),
 (9005,'APPLY_TODO:18:1','APPLY_TODO','18',1,'EMAIL',8,'张主管','zhang@pmhub.dev','【待办】SB202604170045 等待你初审','李思远提交的「研发效能平台与持续集成流水线重构」等待初审。',0,0,'2026-11-26 14:00:00','','','2026-11-26 13:58:00','2026-11-26 13:58:00');

SET FOREIGN_KEY_CHECKS = 1;
