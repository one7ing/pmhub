-- 2026-11-27 测试管理模块：建表 + 演示数据
-- 1. 全部幂等：建表 IF NOT EXISTS，数据 INSERT IGNORE（重跑不会覆盖已有修改）。
-- 2. 执行：mysql -uroot -D pmhub-project < 本文件
-- 3. 口径：一个项目一个用例库；用例进计划时把标题/优先级/类型/模块/步骤整份快照到
--    tc_plan_case；报告生成时再冻结一份统计快照，历史报告不随用例改动变化。

CREATE TABLE IF NOT EXISTS `pmhub-project`.`tc_module` (
  `id` varchar(64) NOT NULL,
  `project_id` varchar(64) NOT NULL COMMENT '所属项目',
  `parent_id` varchar(64) DEFAULT NULL COMMENT '父模块，空为一级',
  `name` varchar(120) NOT NULL COMMENT '模块名称',
  `sort_no` int NOT NULL DEFAULT '0',
  `deleted` tinyint(1) NOT NULL DEFAULT '0',
  `created_by` varchar(64) DEFAULT NULL,
  `created_time` datetime DEFAULT NULL,
  `updated_by` varchar(64) DEFAULT NULL,
  `updated_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_project` (`project_id`,`deleted`,`sort_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='测试-模块树';

CREATE TABLE IF NOT EXISTS `pmhub-project`.`tc_case` (
  `id` varchar(64) NOT NULL,
  `project_id` varchar(64) NOT NULL COMMENT '所属项目（即用例库）',
  `module_id` varchar(64) DEFAULT NULL COMMENT '所属模块',
  `case_no` varchar(32) NOT NULL COMMENT '用例编号，项目内递增',
  `title` varchar(200) NOT NULL COMMENT '用例名称',
  `priority` varchar(4) NOT NULL DEFAULT 'P2' COMMENT 'P0/P1/P2/P3',
  `case_type` varchar(16) NOT NULL DEFAULT 'FUNC' COMMENT 'FUNC功能/API接口/PERF性能/COMPAT兼容',
  `precondition` varchar(1000) DEFAULT NULL COMMENT '前置条件',
  `remark` varchar(2000) DEFAULT NULL COMMENT '备注',
  `maintainer_id` bigint DEFAULT NULL,
  `maintainer_name` varchar(64) DEFAULT NULL,
  `enabled` tinyint(1) NOT NULL DEFAULT '1' COMMENT '1启用 0停用',
  `deleted` tinyint(1) NOT NULL DEFAULT '0',
  `created_by` varchar(64) DEFAULT NULL,
  `created_time` datetime DEFAULT NULL,
  `updated_by` varchar(64) DEFAULT NULL,
  `updated_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_project_no` (`project_id`,`case_no`),
  KEY `idx_project_module` (`project_id`,`module_id`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='测试用例';

CREATE TABLE IF NOT EXISTS `pmhub-project`.`tc_case_step` (
  `id` varchar(64) NOT NULL,
  `case_id` varchar(64) NOT NULL,
  `step_no` int NOT NULL DEFAULT '1',
  `action` varchar(1000) DEFAULT NULL COMMENT '步骤描述',
  `expected` varchar(1000) DEFAULT NULL COMMENT '预期结果',
  PRIMARY KEY (`id`),
  KEY `idx_case` (`case_id`,`step_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='测试用例步骤';

CREATE TABLE IF NOT EXISTS `pmhub-project`.`tc_plan` (
  `id` varchar(64) NOT NULL,
  `project_id` varchar(64) NOT NULL,
  `name` varchar(200) NOT NULL COMMENT '计划名称',
  `owner_id` bigint DEFAULT NULL,
  `owner_name` varchar(64) DEFAULT NULL,
  `stage` varchar(16) NOT NULL DEFAULT 'SYSTEM' COMMENT 'UNIT单元/INTEGRATION集成/SYSTEM系统/RELEASE验收/REGRESSION回归',
  `start_date` date DEFAULT NULL,
  `end_date` date DEFAULT NULL,
  `status` varchar(16) NOT NULL DEFAULT 'NOT_STARTED' COMMENT 'NOT_STARTED/IN_PROGRESS/DONE',
  `case_total` int NOT NULL DEFAULT '0' COMMENT '计划内用例总数',
  `case_executed` int NOT NULL DEFAULT '0' COMMENT '已执行数',
  `pass_rate` decimal(5,2) NOT NULL DEFAULT '0.00' COMMENT '通过率=通过/已执行',
  `remark` varchar(500) DEFAULT NULL,
  `deleted` tinyint(1) NOT NULL DEFAULT '0',
  `created_by` varchar(64) DEFAULT NULL,
  `created_time` datetime DEFAULT NULL,
  `updated_by` varchar(64) DEFAULT NULL,
  `updated_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_project` (`project_id`,`deleted`,`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='测试计划';

CREATE TABLE IF NOT EXISTS `pmhub-project`.`tc_plan_case` (
  `id` varchar(64) NOT NULL,
  `plan_id` varchar(64) NOT NULL,
  `case_id` varchar(64) DEFAULT NULL COMMENT '溯源用，展示与统计一律读快照',
  `case_no` varchar(32) DEFAULT NULL COMMENT '快照：用例编号',
  `case_title` varchar(200) NOT NULL COMMENT '快照：用例名称',
  `priority` varchar(4) DEFAULT NULL COMMENT '快照：优先级',
  `case_type` varchar(16) DEFAULT NULL COMMENT '快照：用例类型',
  `module_name` varchar(120) DEFAULT NULL COMMENT '快照：所属模块',
  `steps_json` longtext COMMENT '快照：步骤 JSON 数组',
  `executor_id` bigint DEFAULT NULL,
  `executor_name` varchar(64) DEFAULT NULL,
  `result` varchar(16) NOT NULL DEFAULT 'NOT_EXECUTED' COMMENT 'NOT_EXECUTED/PASS/FAIL/BLOCKED/SKIPPED',
  `actual_result` varchar(1000) DEFAULT NULL COMMENT '实际结果',
  `executed_at` datetime DEFAULT NULL,
  `remark` varchar(500) DEFAULT NULL,
  `sort_no` int NOT NULL DEFAULT '0',
  `created_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_plan` (`plan_id`,`sort_no`),
  KEY `idx_case` (`case_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='测试计划内用例与执行结果';

CREATE TABLE IF NOT EXISTS `pmhub-project`.`tc_report` (
  `id` varchar(64) NOT NULL,
  `project_id` varchar(64) NOT NULL,
  `name` varchar(200) NOT NULL COMMENT '报告名称',
  `tester_name` varchar(200) DEFAULT NULL COMMENT '测试人员，多人顿号分隔',
  `start_date` date DEFAULT NULL,
  `end_date` date DEFAULT NULL,
  `summary` text COMMENT '总结',
  `snapshot_json` longtext COMMENT '生成时冻结的统计快照',
  `deleted` tinyint(1) NOT NULL DEFAULT '0',
  `created_by` varchar(64) DEFAULT NULL,
  `created_time` datetime DEFAULT NULL,
  `updated_by` varchar(64) DEFAULT NULL,
  `updated_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_project` (`project_id`,`deleted`,`created_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='测试报告';

CREATE TABLE IF NOT EXISTS `pmhub-project`.`tc_report_plan` (
  `id` varchar(64) NOT NULL,
  `report_id` varchar(64) NOT NULL,
  `plan_id` varchar(64) NOT NULL,
  `plan_name` varchar(200) DEFAULT NULL COMMENT '快照：计划名称',
  PRIMARY KEY (`id`),
  KEY `idx_report` (`report_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='测试报告关联测试计划';

-- ================================================================ 演示数据
-- 项目一：智能项目管理平台 e8b0b14d9f02b4081ca67a8f8b37ed35
-- 项目二：企业智能问答平台（一期） p-1001

INSERT IGNORE INTO `pmhub-project`.`tc_module`
(`id`,`project_id`,`parent_id`,`name`,`sort_no`,`deleted`,`created_by`,`created_time`) VALUES
('tcm-e8b0-1','e8b0b14d9f02b4081ca67a8f8b37ed35',NULL,'登录与权限',1,0,'admin','2026-11-20 09:00:00'),
('tcm-e8b0-2','e8b0b14d9f02b4081ca67a8f8b37ed35',NULL,'项目与任务',2,0,'admin','2026-11-20 09:00:00'),
('tcm-e8b0-3','e8b0b14d9f02b4081ca67a8f8b37ed35',NULL,'报表统计',3,0,'admin','2026-11-20 09:00:00'),
('tcm-p1001-1','p-1001',NULL,'检索服务',1,0,'admin','2026-11-20 09:00:00'),
('tcm-p1001-2','p-1001',NULL,'对话接口',2,0,'admin','2026-11-20 09:00:00');

INSERT IGNORE INTO `pmhub-project`.`tc_case`
(`id`,`project_id`,`module_id`,`case_no`,`title`,`priority`,`case_type`,`precondition`,`remark`,`maintainer_id`,`maintainer_name`,`enabled`,`deleted`,`created_by`,`created_time`) VALUES
('tcc-e8b0-001','e8b0b14d9f02b4081ca67a8f8b37ed35','tcm-e8b0-1','TC-001','管理员账号密码登录','P0','FUNC','已存在 admin/123456 账号','',1,'周滔',1,0,'admin','2026-11-20 09:10:00'),
('tcc-e8b0-002','e8b0b14d9f02b4081ca67a8f8b37ed35','tcm-e8b0-1','TC-002','密码错误提示与锁定','P1','FUNC','账号未被锁定','',1,'周滔',1,0,'admin','2026-11-20 09:12:00'),
('tcc-e8b0-003','e8b0b14d9f02b4081ca67a8f8b37ed35','tcm-e8b0-1','TC-003','无权限账号访问项目台账','P1','FUNC','使用项目成员账号','',2,'周雨薇',1,0,'admin','2026-11-20 09:15:00'),
('tcc-e8b0-004','e8b0b14d9f02b4081ca67a8f8b37ed35','tcm-e8b0-2','TC-004','新建项目并进入详情','P0','FUNC','登录后从顶栏新建项目','',2,'周雨薇',1,0,'admin','2026-11-20 09:20:00'),
('tcc-e8b0-005','e8b0b14d9f02b4081ca67a8f8b37ed35','tcm-e8b0-2','TC-005','新建任务并指派负责人','P1','FUNC','项目内已有成员','',2,'周雨薇',1,0,'admin','2026-11-20 09:25:00'),
('tcc-e8b0-006','e8b0b14d9f02b4081ca67a8f8b37ed35','tcm-e8b0-2','TC-006','任务进度更新后项目进度联动','P2','FUNC','项目下有 3 条任务','',3,'李思远',1,0,'admin','2026-11-20 09:30:00'),
('tcc-e8b0-007','e8b0b14d9f02b4081ca67a8f8b37ed35','tcm-e8b0-2','TC-007','任务删除后列表与统计同步','P2','FUNC','存在可删除任务','',3,'李思远',1,0,'admin','2026-11-20 09:35:00'),
('tcc-e8b0-008','e8b0b14d9f02b4081ca67a8f8b37ed35','tcm-e8b0-3','TC-008','统计分析页分类柱状图数据正确','P1','FUNC','项目下有已完成与进行中任务','',3,'李思远',1,0,'admin','2026-11-20 09:40:00'),
('tcc-e8b0-009','e8b0b14d9f02b4081ca67a8f8b37ed35','tcm-e8b0-3','TC-009','驾驶舱按月趋势折线图','P2','FUNC','近 6 个月有任务数据','',1,'周滔',1,0,'admin','2026-11-20 09:45:00'),
('tcc-e8b0-010','e8b0b14d9f02b4081ca67a8f8b37ed35','tcm-e8b0-3','TC-010','台账导出 Excel 字段完整','P3','FUNC','已生成台账记录','',1,'周滔',1,0,'admin','2026-11-20 09:50:00'),
('tcc-p1001-001','p-1001','tcm-p1001-1','TC-001','知识库文档入库后可见','P0','FUNC','知识库中已有 5 篇文档','',2,'周雨薇',1,0,'admin','2026-11-21 10:00:00'),
('tcc-p1001-002','p-1001','tcm-p1001-1','TC-002','向量检索召回率达标','P0','API','评测集已就绪','',2,'周雨薇',1,0,'admin','2026-11-21 10:05:00'),
('tcc-p1001-003','p-1001','tcm-p1001-1','TC-003','检索结果为空时友好提示','P2','FUNC','知识库为空场景','',3,'李思远',1,0,'admin','2026-11-21 10:10:00'),
('tcc-p1001-004','p-1001','tcm-p1001-2','TC-004','问答接口返回带引用来源','P1','API','检索服务正常','',3,'李思远',1,0,'admin','2026-11-21 10:15:00'),
('tcc-p1001-005','p-1001','tcm-p1001-2','TC-005','多轮对话上下文保持','P1','FUNC','已进入会话页','',2,'周雨薇',1,0,'admin','2026-11-21 10:20:00'),
('tcc-p1001-006','p-1001','tcm-p1001-2','TC-006','接口超时降级提示','P2','PERF','可模拟上游超时','',3,'李思远',1,0,'admin','2026-11-21 10:25:00');

INSERT IGNORE INTO `pmhub-project`.`tc_case_step` (`id`,`case_id`,`step_no`,`action`,`expected`) VALUES
('tcs-e8b0-001-1','tcc-e8b0-001',1,'打开登录页，输入 admin / 123456','登录成功并进入工作台'),
('tcs-e8b0-001-2','tcc-e8b0-001',2,'查看右上角账号信息','显示当前用户昵称'),
('tcs-e8b0-002-1','tcc-e8b0-002',1,'输入正确账号与错误密码','提示账号或密码错误'),
('tcs-e8b0-002-2','tcc-e8b0-002',2,'连续错误 5 次','账号锁定并给出提示'),
('tcs-e8b0-003-1','tcc-e8b0-003',1,'用项目成员账号打开台账页','无权限提示或不可见入口'),
('tcs-e8b0-004-1','tcc-e8b0-004',1,'顶栏新建项目，填写名称与周期','项目创建成功'),
('tcs-e8b0-004-2','tcc-e8b0-004',2,'在项目列表点击该项目','进入项目详情，页签完整'),
('tcs-e8b0-005-1','tcc-e8b0-005',1,'项目详情新建任务，选择负责人','任务出现在列表并显示负责人'),
('tcs-e8b0-006-1','tcc-e8b0-006',1,'把一条任务进度改为 100%','项目进度按任务重新计算'),
('tcs-e8b0-007-1','tcc-e8b0-007',1,'删除一条任务','列表刷新且统计数量减一'),
('tcs-e8b0-008-1','tcc-e8b0-008',1,'打开统计分析页','各状态柱状图数量与任务列表一致'),
('tcs-e8b0-009-1','tcc-e8b0-009',1,'切换年度查看趋势','折线图按月数据连续'),
('tcs-e8b0-010-1','tcc-e8b0-010',1,'导出台账并打开文件','字段与页面一致，无乱码'),
('tcs-p1001-001-1','tcc-p1001-001',1,'上传文档后打开知识库列表','新文档出现在列表且可检索'),
('tcs-p1001-002-1','tcc-p1001-002',1,'用评测集调用检索接口','召回率不低于既定阈值'),
('tcs-p1001-003-1','tcc-p1001-003',1,'知识库为空时发起提问','返回空结果提示，不报错'),
('tcs-p1001-004-1','tcc-p1001-004',1,'调用问答接口并检查响应','响应包含引用片段与来源'),
('tcs-p1001-005-1','tcc-p1001-005',1,'连续追问两轮','上下文不丢失'),
('tcs-p1001-006-1','tcc-p1001-006',1,'模拟上游超时','接口在超时阈值内返回降级提示');

INSERT IGNORE INTO `pmhub-project`.`tc_plan`
(`id`,`project_id`,`name`,`owner_id`,`owner_name`,`stage`,`start_date`,`end_date`,`status`,`case_total`,`case_executed`,`pass_rate`,`remark`,`deleted`,`created_by`,`created_time`) VALUES
('tcp-e8b0-001','e8b0b14d9f02b4081ca67a8f8b37ed35','智能项目管理平台 · 系统测试',2,'周雨薇','SYSTEM','2026-11-24','2026-11-30','IN_PROGRESS',10,9,66.67,'覆盖登录、项目任务与报表三条主链路',0,'admin','2026-11-24 09:00:00'),
('tcp-p1001-001','p-1001','企业智能问答平台一期 · 回归测试',2,'周雨薇','REGRESSION','2026-11-28','2026-12-02','NOT_STARTED',6,0,0.00,'一期上线前回归',0,'admin','2026-11-25 09:00:00');

INSERT IGNORE INTO `pmhub-project`.`tc_plan_case`
(`id`,`plan_id`,`case_id`,`case_no`,`case_title`,`priority`,`case_type`,`module_name`,`steps_json`,`executor_id`,`executor_name`,`result`,`actual_result`,`executed_at`,`remark`,`sort_no`,`created_time`) VALUES
('tcpc-e8b0-01','tcp-e8b0-001','tcc-e8b0-001','TC-001','管理员账号密码登录','P0','FUNC','登录与权限','[{"action":"打开登录页，输入 admin / 123456","expected":"登录成功并进入工作台"},{"action":"查看右上角账号信息","expected":"显示当前用户昵称"}]',2,'周雨薇','PASS','登录成功，昵称为周滔','2026-11-24 10:05:00','',1,'2026-11-24 09:10:00'),
('tcpc-e8b0-02','tcp-e8b0-001','tcc-e8b0-002','TC-002','密码错误提示与锁定','P1','FUNC','登录与权限','[{"action":"输入正确账号与错误密码","expected":"提示账号或密码错误"},{"action":"连续错误 5 次","expected":"账号锁定并给出提示"}]',2,'周雨薇','PASS','提示文案正确，第 5 次后锁定','2026-11-24 10:20:00','',2,'2026-11-24 09:10:00'),
('tcpc-e8b0-03','tcp-e8b0-001','tcc-e8b0-003','TC-003','无权限账号访问项目台账','P1','FUNC','登录与权限','[{"action":"用项目成员账号打开台账页","expected":"无权限提示或不可见入口"}]',3,'李思远','FAIL','项目成员仍能看到其他项目台账','2026-11-24 14:10:00','需收口台账数据范围','3','2026-11-24 09:10:00'),
('tcpc-e8b0-04','tcp-e8b0-001','tcc-e8b0-004','TC-004','新建项目并进入详情','P0','FUNC','项目与任务','[{"action":"顶栏新建项目，填写名称与周期","expected":"项目创建成功"},{"action":"在项目列表点击该项目","expected":"进入项目详情，页签完整"}]',2,'周雨薇','PASS','项目创建成功，页签齐全','2026-11-24 15:00:00','',4,'2026-11-24 09:10:00'),
('tcpc-e8b0-05','tcp-e8b0-001','tcc-e8b0-005','TC-005','新建任务并指派负责人','P1','FUNC','项目与任务','[{"action":"项目详情新建任务，选择负责人","expected":"任务出现在列表并显示负责人"}]',2,'周雨薇','PASS','任务创建并正确显示负责人','2026-11-25 09:30:00','',5,'2026-11-24 09:10:00'),
('tcpc-e8b0-06','tcp-e8b0-001','tcc-e8b0-006','TC-006','任务进度更新后项目进度联动','P2','FUNC','项目与任务','[{"action":"把一条任务进度改为 100%","expected":"项目进度按任务重新计算"}]',3,'李思远','BLOCKED','项目进度未刷新，需确认计算口径','2026-11-25 11:00:00','依赖研发确认','6','2026-11-24 09:10:00'),
('tcpc-e8b0-07','tcp-e8b0-001','tcc-e8b0-007','TC-007','任务删除后列表与统计同步','P2','FUNC','项目与任务','[{"action":"删除一条任务","expected":"列表刷新且统计数量减一"}]',3,'李思远','PASS','删除后列表与统计同步','2026-11-25 14:00:00','',7,'2026-11-24 09:10:00'),
('tcpc-e8b0-08','tcp-e8b0-001','tcc-e8b0-008','TC-008','统计分析页分类柱状图数据正确','P1','FUNC','报表统计','[{"action":"打开统计分析页","expected":"各状态柱状图数量与任务列表一致"}]',1,'周滔','FAIL','柱状图数量比列表多 2 条，含已删除任务','2026-11-26 10:00:00','待修：统计未过滤已删除','8','2026-11-24 09:10:00'),
('tcpc-e8b0-09','tcp-e8b0-001','tcc-e8b0-009','TC-009','驾驶舱按月趋势折线图','P2','FUNC','报表统计','[{"action":"切换年度查看趋势","expected":"折线图按月数据连续"}]',1,'周滔','PASS','切换年度后数据连续','2026-11-26 11:00:00','',9,'2026-11-24 09:10:00'),
('tcpc-e8b0-10','tcp-e8b0-001','tcc-e8b0-010','TC-010','台账导出 Excel 字段完整','P3','FUNC','报表统计','[{"action":"导出台账并打开文件","expected":"字段与页面一致，无乱码"}]',NULL,NULL,'NOT_EXECUTED',NULL,NULL,'排期到 11-30 补测',10,'2026-11-24 09:10:00'),
('tcpc-p1001-01','tcp-p1001-001','tcc-p1001-001','TC-001','知识库文档入库后可见','P0','FUNC','检索服务','[{"action":"上传文档后打开知识库列表","expected":"新文档出现在列表且可检索"}]',NULL,NULL,'NOT_EXECUTED',NULL,NULL,'',1,'2026-11-25 09:10:00'),
('tcpc-p1001-02','tcp-p1001-001','tcc-p1001-002','TC-002','向量检索召回率达标','P0','API','检索服务','[{"action":"用评测集调用检索接口","expected":"召回率不低于既定阈值"}]',NULL,NULL,'NOT_EXECUTED',NULL,NULL,'',2,'2026-11-25 09:10:00'),
('tcpc-p1001-03','tcp-p1001-001','tcc-p1001-003','TC-003','检索结果为空时友好提示','P2','FUNC','检索服务','[{"action":"知识库为空时发起提问","expected":"返回空结果提示，不报错"}]',NULL,NULL,'NOT_EXECUTED',NULL,NULL,'',3,'2026-11-25 09:10:00'),
('tcpc-p1001-04','tcp-p1001-001','tcc-p1001-004','TC-004','问答接口返回带引用来源','P1','API','对话接口','[{"action":"调用问答接口并检查响应","expected":"响应包含引用片段与来源"}]',NULL,NULL,'NOT_EXECUTED',NULL,NULL,'',4,'2026-11-25 09:10:00'),
('tcpc-p1001-05','tcp-p1001-001','tcc-p1001-005','TC-005','多轮对话上下文保持','P1','FUNC','对话接口','[{"action":"连续追问两轮","expected":"上下文不丢失"}]',NULL,NULL,'NOT_EXECUTED',NULL,NULL,'',5,'2026-11-25 09:10:00'),
('tcpc-p1001-06','tcp-p1001-001','tcc-p1001-006','TC-006','接口超时降级提示','P2','PERF','对话接口','[{"action":"模拟上游超时","expected":"接口在超时阈值内返回降级提示"}]',NULL,NULL,'NOT_EXECUTED',NULL,NULL,'',6,'2026-11-25 09:10:00');

INSERT IGNORE INTO `pmhub-project`.`tc_report`
(`id`,`project_id`,`name`,`tester_name`,`start_date`,`end_date`,`summary`,`snapshot_json`,`deleted`,`created_by`,`created_time`) VALUES
('tcr-e8b0-001','e8b0b14d9f02b4081ca67a8f8b37ed35','智能项目管理平台 · 系统测试报告','周雨薇、李思远','2026-11-24','2026-11-26','本轮共执行 9 条用例，通过 6 条。失败项集中在报表统计与权限范围，已在计划内标注待修；台账导出用例因排期延后尚未执行，需在 11-30 前补测。','{"total":10,"executed":9,"passRate":66.67,"distribution":[{"name":"通过","value":6},{"name":"失败","value":2},{"name":"阻塞","value":1},{"name":"跳过","value":0},{"name":"未执行","value":1}],"moduleDist":[{"name":"登录与权限","value":3},{"name":"项目与任务","value":4},{"name":"报表统计","value":3}],"plans":[{"planId":"tcp-e8b0-001","planName":"智能项目管理平台 · 系统测试","passRate":66.67,"total":10,"executed":9,"pass":6,"fail":2,"blocked":1,"skipped":0,"notExecuted":1}]}',0,'admin','2026-11-26 16:00:00');

INSERT IGNORE INTO `pmhub-project`.`tc_report_plan` (`id`,`report_id`,`plan_id`,`plan_name`) VALUES
('tcrp-e8b0-001','tcr-e8b0-001','tcp-e8b0-001','智能项目管理平台 · 系统测试');
