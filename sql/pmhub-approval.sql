-- ============================================================
-- 三级审批（学生 -> 辅导员 -> 学院领导 -> 学校领导）
--
-- 执行前先确认库名！项目里存在两套库名（pmhub-* 和 laigeoffer-pmhub-*），
-- 用下面的语句看服务实际连的是哪个，对不上就把下面的 USE 改掉：
--   SELECT database();
-- 或者在 nacos 里看 pmhub-workflow-dev.yml 的 url。
--
-- 执行顺序：
--   第 1 段 在 workflow 库执行（3 张表）
--   第 2 段 在 system  库执行（3 个角色）
-- 时间：2026-10-21
-- ============================================================

-- ============================================================
-- 第 1 段：pmhub-workflow 库
-- ============================================================
USE `pmhub-workflow`;

-- ------------------------------------------------------------
-- 1. 项目申报单
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `pmhub_apply`;
CREATE TABLE `pmhub_apply` (
  `id` varchar(64) NOT NULL COMMENT '主键',
  `apply_no` varchar(32) NOT NULL COMMENT '申报编号',
  `project_name` varchar(200) NOT NULL COMMENT '项目名称',
  `category` varchar(32) NOT NULL DEFAULT '创新训练' COMMENT '项目类别：创新训练/创业训练/创业实践',
  `description` varchar(2000) DEFAULT NULL COMMENT '项目简介',
  `college_id` bigint(20) DEFAULT NULL COMMENT '所属学院 dept_id',
  `college_name` varchar(64) DEFAULT NULL COMMENT '学院名称快照',
  `leader_id` bigint(20) NOT NULL COMMENT '项目负责人 user_id',
  `leader_name` varchar(64) DEFAULT NULL COMMENT '负责人姓名',
  `advisor_id` bigint(20) DEFAULT NULL COMMENT '指导教师 user_id',
  `advisor_name` varchar(64) DEFAULT NULL COMMENT '指导教师姓名',
  `member_json` text COMMENT '成员列表 JSON',
  `budget` decimal(10,2) NOT NULL DEFAULT '0.00' COMMENT '申请经费',
  `begin_time` date DEFAULT NULL COMMENT '计划开始',
  `end_time` date DEFAULT NULL COMMENT '计划结束',
  `attachment_ids` varchar(1000) DEFAULT NULL COMMENT '附件 id，逗号分隔',
  `status` varchar(24) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/PENDING_COUNSELOR/PENDING_COLLEGE/PENDING_SCHOOL/APPROVED/REJECTED',
  `current_node` varchar(24) DEFAULT NULL COMMENT '当前节点 COUNSELOR/COLLEGE/SCHOOL',
  `current_approver_id` bigint(20) DEFAULT NULL COMMENT '当前待审人 user_id',
  `round` int(11) NOT NULL DEFAULT '1' COMMENT '第几轮提交，驳回重交 +1',
  `version` int(11) NOT NULL DEFAULT '0' COMMENT '乐观锁',
  `project_id` varchar(64) DEFAULT NULL COMMENT '立项后生成的正式项目 id',
  `project_sync_status` tinyint(4) NOT NULL DEFAULT '0' COMMENT '立项同步状态 0-待立项 1-已立项 2-重试耗尽待人工',
  `project_sync_retry` int(11) NOT NULL DEFAULT '0' COMMENT '立项已重试次数',
  `project_sync_next_time` datetime DEFAULT NULL COMMENT '下次重试时间，空表示立即可试',
  `project_sync_error` varchar(500) DEFAULT NULL COMMENT '最后一次立项失败原因，给人工排查用',
  `last_comment` varchar(500) DEFAULT NULL COMMENT '最近一条审批意见',
  `submitted_time` datetime DEFAULT NULL COMMENT '首次提交时间',
  `finished_time` datetime DEFAULT NULL COMMENT '终审完成时间',
  `created_by` varchar(64) DEFAULT NULL,
  `created_time` datetime DEFAULT NULL,
  `updated_by` varchar(64) DEFAULT NULL,
  `updated_time` datetime DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT '0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_apply_no` (`apply_no`),
  KEY `idx_leader` (`leader_id`,`status`),
  KEY `idx_college` (`college_id`,`status`),
  KEY `idx_todo` (`current_approver_id`,`status`),
  KEY `idx_project_sync` (`project_sync_status`,`project_sync_next_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='项目申报单';

-- ------------------------------------------------------------
-- 2. 审批节点（一次提交生成 3 条，只增不删）
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `pmhub_approval_node`;
CREATE TABLE `pmhub_approval_node` (
  `id` varchar(64) NOT NULL,
  `apply_id` varchar(64) NOT NULL COMMENT '申报单 id',
  `round` int(11) NOT NULL DEFAULT '1' COMMENT '第几轮',
  `seq` tinyint(4) NOT NULL COMMENT '第几级：1辅导员 2学院 3学校',
  `node_code` varchar(24) NOT NULL COMMENT 'COUNSELOR/COLLEGE/SCHOOL',
  `node_name` varchar(32) NOT NULL COMMENT '节点名称',
  `approver_id` bigint(20) DEFAULT NULL COMMENT '审批人 user_id',
  `approver_name` varchar(64) DEFAULT NULL COMMENT '审批人姓名快照',
  `status` tinyint(4) NOT NULL DEFAULT '0' COMMENT '0待审 1通过 2驳回 3跳过',
  `comment` varchar(500) DEFAULT NULL COMMENT '审批意见',
  `handle_time` datetime DEFAULT NULL COMMENT '处理时间',
  `created_time` datetime DEFAULT NULL COMMENT '节点生成时间',
  PRIMARY KEY (`id`),
  KEY `idx_apply` (`apply_id`,`round`,`seq`),
  KEY `idx_todo` (`approver_id`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批节点/流转记录';

-- ------------------------------------------------------------
-- 3. 站内信（审批通知 + 后续任务提醒都能用）
-- ------------------------------------------------------------
DROP TABLE IF EXISTS `pmhub_notify_message`;
CREATE TABLE `pmhub_notify_message` (
  `id` varchar(64) NOT NULL,
  `user_id` bigint(20) NOT NULL COMMENT '接收人',
  `title` varchar(200) NOT NULL,
  `content` varchar(1000) DEFAULT NULL,
  `biz_type` varchar(32) NOT NULL COMMENT 'APPLY_TODO/APPLY_REJECT/APPLY_PASS',
  `biz_id` varchar(64) NOT NULL COMMENT '业务 id，这里是 apply_id',
  `read_flag` tinyint(4) NOT NULL DEFAULT '0' COMMENT '0未读 1已读',
  `send_status` tinyint(4) NOT NULL DEFAULT '0' COMMENT '0待发 1已发 2失败',
  `retry_count` int(11) NOT NULL DEFAULT '0' COMMENT '重试次数',
  `created_time` datetime DEFAULT NULL,
  `read_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_user` (`user_id`,`read_flag`),
  KEY `idx_retry` (`send_status`,`retry_count`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='站内信';


-- ============================================================
-- 第 2 段：pmhub-system 库（3 个角色）
-- ============================================================
USE `pmhub-system`;

INSERT INTO sys_role (role_name, role_key, role_sort, data_scope, menu_check_strictly,
                      dept_check_strictly, status, del_flag, create_by, create_time, remark)
SELECT '辅导员', 'counselor', 10, '3', 1, 1, '0', '0', 'admin', NOW(), '三级审批第 1 级'
WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE role_key = 'counselor' AND del_flag = '0');

INSERT INTO sys_role (role_name, role_key, role_sort, data_scope, menu_check_strictly,
                      dept_check_strictly, status, del_flag, create_by, create_time, remark)
SELECT '学院领导', 'college_leader', 11, '3', 1, 1, '0', '0', 'admin', NOW(), '三级审批第 2 级'
WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE role_key = 'college_leader' AND del_flag = '0');

INSERT INTO sys_role (role_name, role_key, role_sort, data_scope, menu_check_strictly,
                      dept_check_strictly, status, del_flag, create_by, create_time, remark)
SELECT '学校领导', 'school_leader', 12, '1', 1, 1, '0', '0', 'admin', NOW(), '三级审批第 3 级'
WHERE NOT EXISTS (SELECT 1 FROM sys_role WHERE role_key = 'school_leader' AND del_flag = '0');

-- ------------------------------------------------------------
-- 给已有测试账号绑角色（把 user_name 换成你自己的账号）
-- 辅导员挂在学院 dept 下，学院领导同理，学校领导挂学校根 dept
-- ------------------------------------------------------------
-- INSERT INTO sys_user_role (user_id, role_id)
-- SELECT u.user_id, r.role_id FROM sys_user u, sys_role r
-- WHERE u.user_name = 'counselor01' AND r.role_key = 'counselor'
--   AND NOT EXISTS (SELECT 1 FROM sys_user_role x WHERE x.user_id = u.user_id AND x.role_id = r.role_id);
--
-- INSERT INTO sys_user_role (user_id, role_id)
-- SELECT u.user_id, r.role_id FROM sys_user u, sys_role r
-- WHERE u.user_name = 'college01' AND r.role_key = 'college_leader'
--   AND NOT EXISTS (SELECT 1 FROM sys_user_role x WHERE x.user_id = u.user_id AND x.role_id = r.role_id);
--
-- INSERT INTO sys_user_role (user_id, role_id)
-- SELECT u.user_id, r.role_id FROM sys_user u, sys_role r
-- WHERE u.user_name = 'school01' AND r.role_key = 'school_leader'
--   AND NOT EXISTS (SELECT 1 FROM sys_user_role x WHERE x.user_id = u.user_id AND x.role_id = r.role_id);
--
-- -- 确认辅导员所在部门（候选人查询按 dept_id 过滤，必须是学院这一层）
-- UPDATE sys_user SET dept_id = (SELECT dept_id FROM sys_dept WHERE dept_name = '大数据与智能工程学院' LIMIT 1)
-- WHERE user_name IN ('counselor01', 'college01');


-- ============================================================
-- 第 3 段：验证
-- ============================================================
-- 角色是否齐（在 pmhub-system 执行）
-- SELECT role_id, role_name, role_key FROM sys_role WHERE role_key IN ('counselor','college_leader','school_leader');
--
-- 候选人查询（模拟前端下拉框，把 deptId 换成学院 id）
-- SELECT u.user_id, u.nick_name, u.dept_id, d.dept_name
-- FROM sys_user u
-- JOIN sys_user_role ur ON ur.user_id = u.user_id
-- JOIN sys_role r      ON r.role_id = ur.role_id
-- LEFT JOIN sys_dept d ON d.dept_id = u.dept_id
-- WHERE r.role_key = 'counselor' AND r.status = '0' AND r.del_flag = '0'
--   AND u.status = '0' AND u.del_flag = '0'
--   AND u.dept_id = 103;
--
-- 表是否建好（在 pmhub-workflow 执行）
-- SHOW TABLES LIKE 'pmhub_%apply%';
-- SHOW TABLES LIKE 'pmhub_approval_node';
-- SHOW TABLES LIKE 'pmhub_notify_message';

-- ============================================================
-- 第 4 段：增量（已经在 pmhub-workflow 建过表才需要执行）
-- 全新执行上面 CREATE TABLE 的话跳过这一段
-- ============================================================
-- ALTER TABLE `pmhub_apply`
--   ADD COLUMN `project_sync_status` tinyint(4) NOT NULL DEFAULT '0' COMMENT '立项同步状态 0-待立项 1-已立项 2-重试耗尽待人工' AFTER `project_id`,
--   ADD COLUMN `project_sync_retry` int(11) NOT NULL DEFAULT '0' COMMENT '立项已重试次数' AFTER `project_sync_status`,
--   ADD COLUMN `project_sync_next_time` datetime DEFAULT NULL COMMENT '下次重试时间' AFTER `project_sync_retry`,
--   ADD COLUMN `project_sync_error` varchar(500) DEFAULT NULL COMMENT '最后一次立项失败原因' AFTER `project_sync_next_time`,
--   ADD KEY `idx_project_sync` (`project_sync_status`,`project_sync_next_time`);

-- 查立项没成功的单子（运维日常就用这条）
-- SELECT apply_no, project_name, project_sync_status, project_sync_retry,
--        project_sync_error, project_sync_next_time, finished_time
-- FROM pmhub_apply
-- WHERE status = 'APPROVED' AND project_id IS NULL AND deleted = 0
-- ORDER BY finished_time DESC;
