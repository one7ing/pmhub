-- MySQL dump 10.13  Distrib 8.0.40, for Win64 (x86_64)
--
-- Host: localhost    Database: pmhub-project
-- ------------------------------------------------------
-- Server version	8.0.40

/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8mb4 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;

--
-- Table structure for table `pmhub_project`
--

DROP TABLE IF EXISTS `pmhub_project`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `pmhub_project` (
  `id` varchar(64) NOT NULL COMMENT '主键id',
  `project_code` varchar(32) NOT NULL COMMENT '项目编码',
  `project_name` varchar(200) NOT NULL COMMENT '项目名称',
  `description` varchar(500) DEFAULT NULL COMMENT '描述',
  `close_begin_time` datetime DEFAULT NULL COMMENT '项目开始时间',
  `close_end_time` datetime DEFAULT NULL COMMENT '项目结束时间',
  `cover` varchar(255) DEFAULT NULL COMMENT '封面',
  `stage_code` int NOT NULL DEFAULT '0' COMMENT '项目阶段 默认是0',
  `type` tinyint(1) NOT NULL DEFAULT '0' COMMENT '项目类型 是否私有 0-公开 1-私有',
  `prefix` varchar(20) DEFAULT NULL COMMENT '项目编号前缀',
  `deleted` tinyint(1) NOT NULL DEFAULT '0' COMMENT '是否删除 0-否 1-删除',
  `deleted_time` datetime DEFAULT NULL COMMENT '删除时间',
  `archived` tinyint(1) DEFAULT NULL COMMENT '是否归档 0-否 1-归档',
  `archived_time` datetime DEFAULT NULL COMMENT '归档时间',
  `published` tinyint(1) NOT NULL DEFAULT '0' COMMENT '是否发布 0-否 1-发布',
  `project_process` decimal(5,2) NOT NULL DEFAULT '0.00' COMMENT '项目进度',
  `created_by` varchar(100) DEFAULT NULL COMMENT '创建人',
  `created_time` datetime DEFAULT NULL COMMENT '创建时间',
  `updated_by` varchar(100) DEFAULT NULL COMMENT '更新人',
  `updated_time` datetime DEFAULT NULL COMMENT '更新时间',
  `user_id` bigint DEFAULT NULL COMMENT '项目负责人',
  `status` tinyint(1) NOT NULL DEFAULT '0' COMMENT '项目状态 默认0-未开始',
  `run_stage` tinyint NOT NULL DEFAULT '1' COMMENT '执行阶段 1在研 2中期已通过 3已结题 9已终止',
  `auto_update_process` tinyint(1) NOT NULL DEFAULT '0' COMMENT '是否自动更新进度 0-否 1-是',
  `open_begin_time` tinyint(1) NOT NULL DEFAULT '0' COMMENT '是否开启任务开始时间',
  `open_task_private` tinyint(1) NOT NULL DEFAULT '0' COMMENT '是否开启新任务默认开启隐私模式',
  `msg_notify` tinyint(1) NOT NULL DEFAULT '0' COMMENT '是否开启消息提醒',
  `notify_day` int NOT NULL DEFAULT '2' COMMENT '提醒的天数',
  `open_prefix` tinyint(1) DEFAULT '0' COMMENT '是否开启项目前缀',
  `project_stage_id` varchar(64) DEFAULT NULL COMMENT '阶段id',
  `apply_no` varchar(32) DEFAULT NULL COMMENT '鏉ユ簮鐢虫姤缂栧彿锛岀敱瀹℃壒鏈嶅姟绔嬮」鏃跺啓鍏ワ紱鎵嬪伐寤虹殑椤圭洰涓虹┖',
  `college_id` bigint DEFAULT NULL COMMENT '所属学院id',
  `college_name` varchar(100) DEFAULT NULL COMMENT '所属学院名称',
  `leader_name` varchar(64) DEFAULT NULL COMMENT '负责人姓名',
  `advisor_id` bigint DEFAULT NULL COMMENT '指导教师用户id',
  `advisor_name` varchar(64) DEFAULT NULL COMMENT '指导教师姓名',
  `category` varchar(64) DEFAULT NULL COMMENT '项目类别',
  `budget` decimal(12,2) DEFAULT NULL COMMENT '经费预算',
  `plan_mid_time` datetime DEFAULT NULL COMMENT '计划中期检查时间',
  `plan_finish_time` datetime DEFAULT NULL COMMENT '计划结题时间',
  `finish_time` datetime DEFAULT NULL COMMENT '实际结题时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE KEY `uk_apply_no` (`apply_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='项目表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `pmhub_project`
--

LOCK TABLES `pmhub_project` WRITE;
/*!40000 ALTER TABLE `pmhub_project` DISABLE KEYS */;
INSERT INTO `pmhub_project` VALUES ('2518b9bda9333568a51ca531bb1bff8e','P20261021111930A002','辅导员专项：学业预警模型','基于成绩数据的学业预警','2026-12-01 00:00:00','2027-08-31 00:00:00',NULL,0,0,NULL,0,NULL,NULL,NULL,0,20.00,'李辅导员','2026-10-21 11:19:31','李辅导员','2026-10-21 11:19:31',302,0,1,0,0,0,0,2,0,'3a64eb0a8e1e85433e84d74e948c876a','SB202610210004',300,'大数据与智能工程学院','李辅导员',303,'王院长','教育研究',6000.00,'2027-04-16 12:00:00','2027-08-31 00:00:00',NULL),('37364c555a8fbdc646c0e76327df1f7b','P20261021111050A001','智慧农业环境监测系统','基于物联网的农业环境实时监测与预警平台','2026-11-01 00:00:00','2027-06-30 00:00:00',NULL,0,0,NULL,0,NULL,NULL,NULL,0,20.00,'张同学','2026-10-21 11:10:50','张同学','2026-10-21 11:10:50',301,0,1,0,0,0,0,2,0,'1e4010e8007c3fb231c431d72aa488eb','SB202610210001',300,'大数据与智能工程学院','张同学',303,'王院长','技术创新',5000.00,'2027-03-01 12:00:00','2027-06-30 00:00:00',NULL),('72fad7a594c97df784fc761b6366712f','P20261021113036A001','故障演练：立项补偿验证','用于验证 project 不可用时的补偿机制','2026-12-01 00:00:00','2027-06-30 00:00:00',NULL,0,0,NULL,0,NULL,NULL,NULL,0,20.00,'张同学','2026-10-21 11:30:37','张同学','2026-10-21 11:30:37',301,0,1,0,0,0,0,2,0,'faf6fc5d1019787dfe06d74b36d99b91','SB202610210007',300,'大数据与智能工程学院','张同学',303,'王院长','技术创新',1000.00,'2027-03-16 12:00:00','2027-06-30 00:00:00',NULL),('755790879c7195766eda5ddaf95a8b3a','P20261021111544A001','乡村教育数字化资源平台','面向乡镇中小学的课程资源共享平台','2026-11-15 00:00:00','2027-09-30 00:00:00',NULL,0,0,NULL,0,NULL,NULL,NULL,0,20.00,'张同学','2026-10-21 11:15:45','张同学','2026-10-21 11:15:45',301,0,1,0,0,0,0,2,0,'87b69e9cceb354f17e27a1e8ff9f551f','SB202610210002',300,'大数据与智能工程学院','张同学',303,'王院长','社会服务',8000.00,'2027-04-23 12:00:00','2027-09-30 00:00:00',NULL),('aa3a0a9c72c6322d893768c3b05615fa','P20240401145842A001','来个offer','🔥🔥 来个offer-开源实战项目,助力学生党和工作党拿个更好的offer💪🏻','2024-04-01 00:00:00','2024-05-08 00:00:00','/profile/cover/admin/20240602/pmhub-login-小图.jpg',0,0,NULL,0,NULL,NULL,NULL,1,20.00,'admin','2024-04-01 14:58:43','admin','2024-06-02 13:59:10',1,1,1,0,0,0,0,2,0,'936cf8a130ce76e39b73e6e0ebe36800',NULL,NULL,NULL,NULL,NULL,NULL,NULL,NULL,'2024-04-19 12:00:00','2024-05-08 00:00:00',NULL),('ac46293612a3b458697bbeee34732142','P20261021133424A002','长江师范项目管理平台','创建管理平台，为了收到offer','2026-10-21 00:00:00','2026-10-23 00:00:00',NULL,0,0,NULL,0,NULL,NULL,NULL,0,20.00,'张同学','2026-10-21 13:34:24','张同学','2026-10-21 13:34:24',301,0,1,0,0,0,0,2,0,'55170fc24fca9992b39c91ccc864eff1','SB202610210010',300,'大数据与智能工程学院','张同学',302,'李辅导员','创新训练',3000.00,'2026-10-22 00:00:00','2026-10-23 00:00:00',NULL),('c0762bbcff9fba041d85f9d926203c74','P20261021155255A001','前端联调测试项目','验证前端四个页面','2026-10-01 00:00:00','2027-10-01 00:00:00',NULL,0,0,NULL,0,NULL,1,'2026-10-21 16:59:59',0,100.00,'张同学','2026-10-21 15:52:56','张同学','2026-10-21 16:59:59',301,2,3,0,0,0,0,2,0,'3fe947a521c2030b6eef0f77f6bd781c','SB202610210008',300,'大数据与智能工程学院','张同学',302,'李辅导员','创新训练',5000.00,'2027-04-01 12:00:00','2027-10-01 00:00:00','2026-10-21 16:59:59'),('c3e462c400f66fe0b68d9d2c1bef9ffc','P20240401160110A002','222','',NULL,NULL,NULL,0,0,NULL,1,'2024-04-02 14:52:01',NULL,NULL,0,20.00,'admin','2024-04-01 16:01:10','admin','2024-04-02 14:52:01',1,0,1,0,0,0,0,2,0,'5a3eda6d32b85df82964021a7a042159',NULL,NULL,NULL,NULL,NULL,NULL,NULL,NULL,NULL,NULL,NULL),('efccbc4c1f6517ec786f60576b5e308e','P20261021155255A002','非法迁移测试2',NULL,'2026-12-01 00:00:00','2027-06-30 00:00:00',NULL,0,0,NULL,0,NULL,NULL,NULL,0,20.00,'张同学','2026-10-21 15:52:56','张同学','2026-10-21 15:52:56',301,0,1,0,0,0,0,2,0,'2a49b98cdc3e5ab5c71d20fbcbe3d6b5','SB202610210006',300,'大数据与智能工程学院','张同学',303,NULL,'技术创新',0.00,'2027-03-16 12:00:00','2027-06-30 00:00:00',NULL);
/*!40000 ALTER TABLE `pmhub_project` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `pmhub_project_collection`
--

DROP TABLE IF EXISTS `pmhub_project_collection`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `pmhub_project_collection` (
  `id` varchar(64) NOT NULL COMMENT '主键id',
  `created_by` varchar(64) DEFAULT NULL COMMENT '创建人',
  `created_time` datetime DEFAULT NULL COMMENT '创建时间',
  `updated_by` varchar(64) DEFAULT NULL COMMENT '更新人',
  `updated_time` datetime DEFAULT NULL COMMENT '更新时间',
  `project_id` varchar(64) DEFAULT NULL COMMENT '项目id',
  `user_id` bigint DEFAULT NULL COMMENT '用户id',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='项目-收藏表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `pmhub_project_collection`
--

LOCK TABLES `pmhub_project_collection` WRITE;
/*!40000 ALTER TABLE `pmhub_project_collection` DISABLE KEYS */;
/*!40000 ALTER TABLE `pmhub_project_collection` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `pmhub_project_file`
--

DROP TABLE IF EXISTS `pmhub_project_file`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `pmhub_project_file` (
  `id` varchar(64) NOT NULL COMMENT '主键id',
  `type` varchar(20) DEFAULT NULL COMMENT '文件归属类型 task 或者 project',
  `pt_id` varchar(64) NOT NULL COMMENT 'type是task 对应就是task的id type是project 对应就是project的id',
  `file_name` varchar(100) NOT NULL COMMENT '文件名称',
  `file_size` decimal(11,2) DEFAULT NULL COMMENT '文件大小',
  `extension` varchar(32) NOT NULL COMMENT '扩展名',
  `file_url` varchar(200) NOT NULL COMMENT '文件完整地址',
  `deleted` tinyint(1) NOT NULL DEFAULT '0' COMMENT '是否删除 0-否 1-删除',
  `deleted_time` datetime DEFAULT NULL COMMENT '删除时间',
  `created_by` varchar(64) DEFAULT NULL COMMENT '创建人',
  `created_time` datetime DEFAULT NULL COMMENT '创建时间',
  `updated_by` varchar(64) DEFAULT NULL COMMENT '更新人',
  `updated_time` datetime DEFAULT NULL COMMENT '更新时间',
  `user_id` bigint DEFAULT NULL COMMENT '上传人id',
  `project_id` varchar(64) NOT NULL COMMENT '项目id',
  `path_name` varchar(200) DEFAULT NULL,
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='项目或任务附件表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `pmhub_project_file`
--

LOCK TABLES `pmhub_project_file` WRITE;
/*!40000 ALTER TABLE `pmhub_project_file` DISABLE KEYS */;
/*!40000 ALTER TABLE `pmhub_project_file` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `pmhub_project_log`
--

DROP TABLE IF EXISTS `pmhub_project_log`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `pmhub_project_log` (
  `id` varchar(64) NOT NULL COMMENT '主键id',
  `user_id` bigint NOT NULL COMMENT '操作人id',
  `type` varchar(16) NOT NULL COMMENT '类型 project 或者 task',
  `operate_type` varchar(32) NOT NULL COMMENT '操作类型',
  `content` text COMMENT '操作内容',
  `remark` varchar(500) DEFAULT NULL COMMENT '备注',
  `pt_id` varchar(64) NOT NULL COMMENT '项目或者任务id',
  `to_user_id` bigint DEFAULT NULL,
  `created_by` varchar(64) DEFAULT NULL,
  `created_time` datetime DEFAULT NULL,
  `updated_by` varchar(64) DEFAULT NULL,
  `updated_time` datetime DEFAULT NULL,
  `log_type` tinyint(1) NOT NULL DEFAULT '1' COMMENT '1-动态 2-交付物 3-评论',
  `file_url` varchar(500) DEFAULT NULL COMMENT '文件地址',
  `icon` varchar(20) DEFAULT NULL,
  `project_id` varchar(64) NOT NULL COMMENT '项目id',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='项目-任务日志';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `pmhub_project_log`
--

LOCK TABLES `pmhub_project_log` WRITE;
/*!40000 ALTER TABLE `pmhub_project_log` DISABLE KEYS */;
INSERT INTO `pmhub_project_log` VALUES ('032fac95f33172ae8df72333ba257e6d',173,'task','addTask','f','参与了任务','0414ef914297d4bef45bf55ec6bba599',NULL,'laige','2024-05-31 13:58:25','laige','2024-05-31 13:58:25',1,NULL,NULL,'aa3a0a9c72c6322d893768c3b05615fa'),('07b1a38dfae7d38f8abbff308551f813',1,'task','editTask','[{\"field\":\"status\",\"fieldName\":\"任务状态\",\"newValue\":\"进行中\",\"oldValue\":\"未开始\"}]','更新了任务状态','6dab92bed8d03d904962cca5dace9893',NULL,'admin','2024-04-07 16:31:35','admin','2024-04-07 16:31:35',1,NULL,NULL,'aa3a0a9c72c6322d893768c3b05615fa'),('0a05e2fdbfa543eb51ec5a1088643c8c',1,'project','delete','222','删除了项目','c3e462c400f66fe0b68d9d2c1bef9ffc',NULL,'admin','2024-04-02 14:52:01','admin','2024-04-02 14:52:01',1,NULL,NULL,'c3e462c400f66fe0b68d9d2c1bef9ffc'),('0b22aabfc66eb9f88fff7e07d2254876',1,'project','create','来个offer','创建了项目','aa3a0a9c72c6322d893768c3b05615fa',NULL,'admin','2024-04-01 14:58:43','admin','2024-04-01 14:58:43',1,NULL,NULL,'aa3a0a9c72c6322d893768c3b05615fa'),('13b05ecff09164e096706c40ff392dde',1,'project','edit','来个offer','编辑了项目','aa3a0a9c72c6322d893768c3b05615fa',NULL,'admin','2024-05-31 15:26:47','admin','2024-05-31 15:26:47',1,NULL,NULL,'aa3a0a9c72c6322d893768c3b05615fa'),('1a99bd82bc42b36359b4e97a2d21963b',1,'project','edit','来个offer','编辑了项目','aa3a0a9c72c6322d893768c3b05615fa',NULL,'admin','2024-05-30 19:56:54','admin','2024-05-30 19:56:54',1,NULL,NULL,'aa3a0a9c72c6322d893768c3b05615fa'),('2ac181b10ceb37f2dd29024173fda4c0',301,'project','create','申报「非法迁移测试2」审批通过，自动立项（申报编号 SB202610210006）',NULL,'efccbc4c1f6517ec786f60576b5e308e',NULL,'张同学','2026-10-21 15:52:56','张同学','2026-10-21 15:52:56',1,NULL,NULL,'efccbc4c1f6517ec786f60576b5e308e'),('2aca1b1eb3854281ad02b3bbd68343c5',1,'task','addTask','212','参与了任务','99b6803d35b3b474568bebf0f97722dc',NULL,'admin','2024-04-01 16:01:33','admin','2024-04-01 16:01:33',1,NULL,NULL,'c3e462c400f66fe0b68d9d2c1bef9ffc'),('31d5cec856454899238054b485e3f66f',1,'task','editTask','[{\"field\":\"description\",\"fieldName\":\"描述\",\"newValue\":\"<p><span style=\\\"color: rgb(99, 108, 118);\\\">🚀来个offer，民间开源实战项目，助力学生党和工作党拿个更好的offer💪🏻，欢迎 Follow 关注我们 👉</span></p>\",\"oldValue\":\"<p><br></p>\"}]','更新了描述','6dab92bed8d03d904962cca5dace9893',NULL,'admin','2024-04-07 16:30:54','admin','2024-04-07 16:30:54',1,NULL,NULL,'aa3a0a9c72c6322d893768c3b05615fa'),('49d8fe1c298a2fdc21499907e6aa47e1',1,'task','addTask','第一个任务','参与了任务','6dab92bed8d03d904962cca5dace9893',NULL,'admin','2024-04-01 15:15:40','admin','2024-04-01 15:15:40',1,NULL,NULL,'aa3a0a9c72c6322d893768c3b05615fa'),('4b686f7ab59f8a13eb84853b7f472a40',1,'project','edit','来个offer','编辑了项目','aa3a0a9c72c6322d893768c3b05615fa',NULL,'admin','2024-05-30 19:56:17','admin','2024-05-30 19:56:17',1,NULL,NULL,'aa3a0a9c72c6322d893768c3b05615fa'),('4d5e5d764974bcaae9f0612031c15ae7',301,'project','create','申报「长江师范项目管理平台」审批通过，自动立项（申报编号 SB202610210010）',NULL,'ac46293612a3b458697bbeee34732142',NULL,'张同学','2026-10-21 13:34:24','张同学','2026-10-21 13:34:24',1,NULL,NULL,'ac46293612a3b458697bbeee34732142'),('6142aaca5b2a9c38b53ef63c97d754c1',1,'project','edit','来个offer','编辑了项目','aa3a0a9c72c6322d893768c3b05615fa',NULL,'admin','2024-06-02 13:59:10','admin','2024-06-02 13:59:10',1,NULL,NULL,'aa3a0a9c72c6322d893768c3b05615fa'),('6176f2e8aed6113671c092d23f352708',1,'task','editTask','[{\"field\":\"description\",\"fieldName\":\"描述\",\"newValue\":\"<p><br></p>\",\"oldValue\":\"<p>测试任务</p>\"}]','更新了描述','6dab92bed8d03d904962cca5dace9893',NULL,'admin','2024-04-07 16:30:39','admin','2024-04-07 16:30:39',1,NULL,NULL,'aa3a0a9c72c6322d893768c3b05615fa'),('70e87854c6b009445a87be0fb83ad4ca',301,'project','create','申报「故障演练：立项补偿验证」审批通过，自动立项（申报编号 SB202610210007）',NULL,'72fad7a594c97df784fc761b6366712f',NULL,'张同学','2026-10-21 11:30:37','张同学','2026-10-21 11:30:37',1,NULL,NULL,'72fad7a594c97df784fc761b6366712f'),('77e6f86d17e5d41428de8bc5c9455b02',1,'project','edit','来个offer','编辑了项目','aa3a0a9c72c6322d893768c3b05615fa',NULL,'admin','2024-04-04 01:33:11','admin','2024-04-04 01:33:11',1,NULL,NULL,'aa3a0a9c72c6322d893768c3b05615fa'),('78fa3f7c80ca583f09b2c4883dcdf54f',1,'project','inviteMember','超级管理员','加入了项目','c3e462c400f66fe0b68d9d2c1bef9ffc',1,'admin','2024-04-01 16:01:11','admin','2024-04-01 16:01:11',1,NULL,NULL,'c3e462c400f66fe0b68d9d2c1bef9ffc'),('87b36162857f9e2e75807b70adcd23ea',302,'project','create','申报「辅导员专项：学业预警模型」审批通过，自动立项（申报编号 SB202610210004）',NULL,'2518b9bda9333568a51ca531bb1bff8e',NULL,'李辅导员','2026-10-21 11:19:31','李辅导员','2026-10-21 11:19:31',1,NULL,NULL,'2518b9bda9333568a51ca531bb1bff8e'),('8ff312302c1a4ffc52665d8ef79f619d',1,'project','inviteMember','超级管理员','加入了项目','aa3a0a9c72c6322d893768c3b05615fa',1,'admin','2024-04-01 14:58:43','admin','2024-04-01 14:58:43',1,NULL,NULL,'aa3a0a9c72c6322d893768c3b05615fa'),('8ffa5aba31c27932b6fe12c9f89841d3',301,'project','create','申报「乡村教育数字化资源平台」审批通过，自动立项（申报编号 SB202610210002）',NULL,'755790879c7195766eda5ddaf95a8b3a',NULL,'张同学','2026-10-21 11:15:45','张同学','2026-10-21 11:15:45',1,NULL,NULL,'755790879c7195766eda5ddaf95a8b3a'),('9de41f9aac03d7230b4111d820dd2959',301,'project','create','申报「智慧农业环境监测系统」审批通过，自动立项（申报编号 SB202610210001）',NULL,'37364c555a8fbdc646c0e76327df1f7b',NULL,'张同学','2026-10-21 11:10:50','张同学','2026-10-21 11:10:50',1,NULL,NULL,'37364c555a8fbdc646c0e76327df1f7b'),('cbeb538a3ec25086f13927283967aa54',1,'project','create','222','创建了项目','c3e462c400f66fe0b68d9d2c1bef9ffc',NULL,'admin','2024-04-01 16:01:11','admin','2024-04-01 16:01:11',1,NULL,NULL,'c3e462c400f66fe0b68d9d2c1bef9ffc'),('d17607c17fb7cd146063fd6294cec099',301,'project','create','申报「前端联调测试项目」审批通过，自动立项（申报编号 SB202610210008）',NULL,'c0762bbcff9fba041d85f9d926203c74',NULL,'张同学','2026-10-21 15:52:56','张同学','2026-10-21 15:52:56',1,NULL,NULL,'c0762bbcff9fba041d85f9d926203c74'),('d22127f1e8baea4efb1706f923537f4a',1,'task','editTask','[{\"field\":\"executeStatus\",\"fieldName\":\"执行状态\",\"newValue\":\"进行中\",\"oldValue\":\"未开始\"}]','更新了执行状态','6dab92bed8d03d904962cca5dace9893',NULL,'admin','2024-04-07 16:31:32','admin','2024-04-07 16:31:32',1,NULL,NULL,'aa3a0a9c72c6322d893768c3b05615fa'),('de5710715cfd8793518e9ef69f5f64de',1,'task','addTask','第一个任务','参与了任务','f0ddb49790bba0cc58b833470de0d48c',NULL,'admin','2024-04-01 14:59:21','admin','2024-04-01 14:59:21',1,NULL,NULL,'aa3a0a9c72c6322d893768c3b05615fa'),('e77d004555f2ced2dce8b24d95b30560',1,'task','editTask','[{\"field\":\"description\",\"fieldName\":\"描述\",\"newValue\":\"🚀来个offer，民间开源实战项目，助力学生党和工作党拿个更好的offer💪🏻，欢迎 Follow 关注我们 👉﻿\",\"oldValue\":\"<p><span style=\\\"color: rgb(99, 108, 118);\\\">🚀来个offer，民间开源实战项目，助力学生党和工作党拿个更好的offer💪🏻，欢迎 Follow 关注我们 👉</span></p>\"}]','更新了描述','6dab92bed8d03d904962cca5dace9893',NULL,'admin','2024-06-02 13:31:28','admin','2024-06-02 13:31:28',1,NULL,NULL,'aa3a0a9c72c6322d893768c3b05615fa'),('f3583a743885d0c707a2154bbb868f9a',1,'task','addTask','第一个任务','参与了任务','4b3c00afaf7a6358b2108d465e0db48a',NULL,'admin','2024-04-01 14:59:40','admin','2024-04-01 14:59:40',1,NULL,NULL,'aa3a0a9c72c6322d893768c3b05615fa'),('f4d694793d04a4b12944517272b56862',1,'project','edit','来个offer','编辑了项目','aa3a0a9c72c6322d893768c3b05615fa',NULL,'admin','2024-04-04 01:32:44','admin','2024-04-04 01:32:44',1,NULL,NULL,'aa3a0a9c72c6322d893768c3b05615fa'),('f7b304aa2784877285cf5a66dc6c9bb6',1,'task','editTask','[{\"field\":\"description\",\"fieldName\":\"描述\",\"newValue\":\"🚀来个offer，民间开源实战项目，助力学生党和工作党拿个更好的offer💪🏻，欢迎 Follow 关注我们 👉﻿7\",\"oldValue\":\"🚀来个offer，民间开源实战项目，助力学生党和工作党拿个更好的offer💪🏻，欢迎 Follow 关注我们 👉﻿\"}]','更新了描述','6dab92bed8d03d904962cca5dace9893',NULL,'admin','2024-06-02 13:34:01','admin','2024-06-02 13:34:01',1,NULL,NULL,'aa3a0a9c72c6322d893768c3b05615fa');
/*!40000 ALTER TABLE `pmhub_project_log` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `pmhub_project_member`
--

DROP TABLE IF EXISTS `pmhub_project_member`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `pmhub_project_member` (
  `id` varchar(64) NOT NULL COMMENT '主键id',
  `pt_id` varchar(64) NOT NULL COMMENT '项目或者任务id',
  `user_id` bigint NOT NULL COMMENT '用户id',
  `joined_time` datetime DEFAULT NULL COMMENT '加入时间',
  `created_by` varchar(100) DEFAULT NULL COMMENT '创建人',
  `created_time` datetime DEFAULT NULL COMMENT '创建时间',
  `updated_by` varchar(100) DEFAULT NULL COMMENT '更新人',
  `updated_time` datetime DEFAULT NULL COMMENT '更新时间',
  `type` varchar(32) NOT NULL COMMENT '类型是项目还是任务 task project',
  `creator` tinyint(1) DEFAULT '0' COMMENT '是否创建者',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='项目-任务成员';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `pmhub_project_member`
--

LOCK TABLES `pmhub_project_member` WRITE;
/*!40000 ALTER TABLE `pmhub_project_member` DISABLE KEYS */;
INSERT INTO `pmhub_project_member` VALUES ('0c1d0483413d800a972f8f8598acc3d6','f0ddb49790bba0cc58b833470de0d48c',1,'2024-04-01 14:59:21','admin','2024-04-01 14:59:21','admin','2024-04-01 14:59:21','task',1),('1718474a29d7fb78ac9b1528050895cc','755790879c7195766eda5ddaf95a8b3a',301,'2026-10-21 11:15:45','张同学','2026-10-21 11:15:45','张同学','2026-10-21 11:15:45','project',1),('2e06225abac93ac6eb17eb88fad7ebd8','c0762bbcff9fba041d85f9d926203c74',301,'2026-10-21 15:52:56','张同学','2026-10-21 15:52:56','张同学','2026-10-21 15:52:56','project',1),('3de03dda428830dde4e8a573d293aa79','c3e462c400f66fe0b68d9d2c1bef9ffc',1,'2024-04-01 16:01:11','admin','2024-04-01 16:01:11','admin','2024-04-01 16:01:11','project',1),('42c2b685177dd040587626f3f206325e','aa3a0a9c72c6322d893768c3b05615fa',1,'2024-04-01 14:58:43','admin','2024-04-01 14:58:43','admin','2024-04-01 14:58:43','project',1),('56f79c2c50152a6daa0b1716b39e8bda','efccbc4c1f6517ec786f60576b5e308e',301,'2026-10-21 15:52:56','张同学','2026-10-21 15:52:56','张同学','2026-10-21 15:52:56','project',1),('57464cac7a69a254b6b718de60583123','ac46293612a3b458697bbeee34732142',301,'2026-10-21 13:34:24','张同学','2026-10-21 13:34:24','张同学','2026-10-21 13:34:24','project',1),('5994af218a7059cc08ca33cbd5605ce4','755790879c7195766eda5ddaf95a8b3a',303,'2026-10-21 11:15:45','张同学','2026-10-21 11:15:45','张同学','2026-10-21 11:15:45','project',0),('5d64e940bb99f2fa3f649df30104b614','aa3a0a9c72c6322d893768c3b05615fa',173,'2024-04-04 01:39:16','admin','2024-04-04 01:39:16','admin','2024-04-04 01:39:16','project',0),('8e3c1b48af1608c12b49b004c7580dc5','0414ef914297d4bef45bf55ec6bba599',173,'2024-05-31 13:58:25','laige','2024-05-31 13:58:25','laige','2024-05-31 13:58:25','task',1),('9142a2503746eb0dd082c8b9ef466df9','6dab92bed8d03d904962cca5dace9893',1,'2024-04-01 15:15:40','admin','2024-04-01 15:15:40','admin','2024-04-01 15:15:40','task',1),('930264fd8a05d037b265ec9f92c581fd','37364c555a8fbdc646c0e76327df1f7b',301,'2026-10-21 11:10:50','张同学','2026-10-21 11:10:50','张同学','2026-10-21 11:10:50','project',1),('936489d30d610e048cc4b9f8fd644401','99b6803d35b3b474568bebf0f97722dc',1,'2024-04-01 16:01:33','admin','2024-04-01 16:01:33','admin','2024-04-01 16:01:33','task',1),('967893f4fa0e429801b474e9410f2638','ac46293612a3b458697bbeee34732142',302,'2026-10-21 13:34:24','张同学','2026-10-21 13:34:24','张同学','2026-10-21 13:34:24','project',0),('9dac17d94f07e0db7e9a41b9774825ad','4b3c00afaf7a6358b2108d465e0db48a',1,'2024-04-01 14:59:40','admin','2024-04-01 14:59:40','admin','2024-04-01 14:59:40','task',1),('b15e790e3618918fbd9f14afb43efabb','72fad7a594c97df784fc761b6366712f',301,'2026-10-21 11:30:37','张同学','2026-10-21 11:30:37','张同学','2026-10-21 11:30:37','project',1),('b9d59938bf826fc2c53e030413935724','72fad7a594c97df784fc761b6366712f',303,'2026-10-21 11:30:37','张同学','2026-10-21 11:30:37','张同学','2026-10-21 11:30:37','project',0),('c68f7ea792be18a710fc031cd267c564','c0762bbcff9fba041d85f9d926203c74',302,'2026-10-21 15:52:56','张同学','2026-10-21 15:52:56','张同学','2026-10-21 15:52:56','project',0),('e587318a5a100ffcf56ce4ebc7587dfe','37364c555a8fbdc646c0e76327df1f7b',303,'2026-10-21 11:10:50','张同学','2026-10-21 11:10:50','张同学','2026-10-21 11:10:50','project',0),('ec2400c24f47cafafbdf7624d0596457','efccbc4c1f6517ec786f60576b5e308e',303,'2026-10-21 15:52:56','张同学','2026-10-21 15:52:56','张同学','2026-10-21 15:52:56','project',0),('f03d2d22fc706156af439e682cc8d340','2518b9bda9333568a51ca531bb1bff8e',302,'2026-10-21 11:19:31','李辅导员','2026-10-21 11:19:31','李辅导员','2026-10-21 11:19:31','project',1),('fd05b6e666d180c9fdac18d1eca9b027','2518b9bda9333568a51ca531bb1bff8e',303,'2026-10-21 11:19:31','李辅导员','2026-10-21 11:19:31','李辅导员','2026-10-21 11:19:31','project',0);
/*!40000 ALTER TABLE `pmhub_project_member` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `pmhub_project_milestone`
--

DROP TABLE IF EXISTS `pmhub_project_milestone`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `pmhub_project_milestone` (
  `id` varchar(64) NOT NULL COMMENT '主键',
  `project_id` varchar(64) NOT NULL COMMENT '项目id',
  `apply_no` varchar(32) DEFAULT NULL COMMENT '来源申报单号',
  `milestone_type` tinyint NOT NULL COMMENT '1中期检查 2结题验收',
  `status` tinyint NOT NULL DEFAULT '0' COMMENT '0待提交 1待指导教师审核 2待学院审核 3已通过 4已驳回',
  `submit_round` int NOT NULL DEFAULT '1' COMMENT '第几次提交',
  `title` varchar(200) DEFAULT NULL COMMENT '材料标题',
  `content` text COMMENT '阶段总结/结题总结',
  `attachment_json` text COMMENT '附件 [{name,url}]',
  `submit_by` bigint DEFAULT NULL COMMENT '提交人id',
  `submit_by_name` varchar(64) DEFAULT NULL COMMENT '提交人姓名',
  `submit_time` datetime DEFAULT NULL COMMENT '提交时间',
  `advisor_id` bigint DEFAULT NULL COMMENT '指导教师id（冗余，待办查询用）',
  `advisor_opinion` varchar(500) DEFAULT NULL COMMENT '指导教师意见',
  `advisor_time` datetime DEFAULT NULL COMMENT '指导教师审核时间',
  `college_reviewer_id` bigint DEFAULT NULL COMMENT '学院审核人id',
  `college_reviewer_name` varchar(64) DEFAULT NULL COMMENT '学院审核人姓名',
  `college_opinion` varchar(500) DEFAULT NULL COMMENT '学院审核意见',
  `college_time` datetime DEFAULT NULL COMMENT '学院审核时间',
  `reject_reason` varchar(500) DEFAULT NULL COMMENT '驳回原因',
  `deadline` datetime DEFAULT NULL COMMENT '该节点截止时间',
  `deleted` tinyint NOT NULL DEFAULT '0',
  `created_time` datetime DEFAULT NULL,
  `updated_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_project` (`project_id`,`milestone_type`,`deleted`),
  KEY `idx_advisor_todo` (`advisor_id`,`status`),
  KEY `idx_status` (`status`),
  KEY `idx_college_todo` (`status`,`milestone_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='项目里程碑（中期检查/结题验收）';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `pmhub_project_milestone`
--

LOCK TABLES `pmhub_project_milestone` WRITE;
/*!40000 ALTER TABLE `pmhub_project_milestone` DISABLE KEYS */;
INSERT INTO `pmhub_project_milestone` VALUES ('366a9ff4cb83f59ef8e58b23028878eb','ac46293612a3b458697bbeee34732142','SB202610210010',1,1,1,'中期检查报告（长江师范平台）','已完成申报审批三级流程与项目执行模块的落地，正在做数据看板。','[]',301,'张同学','2026-10-21 17:02:59',302,NULL,NULL,NULL,NULL,NULL,NULL,NULL,'2026-10-22 00:00:00',0,'2026-10-21 17:02:59','2026-10-21 17:02:59'),('4503da60de93a829034f709edbc00996','c0762bbcff9fba041d85f9d926203c74','SB202610210008',2,3,1,'结题验收报告','项目已按计划完成全部功能开发，完成申报审批与项目执行两条主线的联调，申请软件著作权一项。经费使用 4800 元，剩余 200 元按规定退回。','[{\"name\":\"结题报告.pdf\",\"url\":\"/upload/demo/jieti.pdf\"}]',301,'张同学','2026-10-21 16:59:39',302,'材料齐全，同意提交学院验收。','2026-10-21 16:59:44',303,'王院长','验收通过，同意结题。','2026-10-21 16:59:59',NULL,'2027-10-01 00:00:00',0,'2026-10-21 16:59:39','2026-10-21 16:59:59'),('ad7522f5e9de54eda2fecf0a9b37e96a','c0762bbcff9fba041d85f9d926203c74','SB202610210008',1,3,1,'中期检查报告','立项以来完成了需求调研、技术选型和基础框架搭建，已完成申报审批模块的开发与联调，正在进行项目执行模块。目前存在人员投入不足的问题。','[]',301,'张同学','2026-10-21 16:56:09',302,'进展符合计划，同意通过中期检查。后续注意补充测试用例。','2026-10-21 16:59:24',NULL,NULL,NULL,NULL,NULL,'2027-04-01 12:00:00',0,'2026-10-21 16:56:09','2026-10-21 16:59:24');
/*!40000 ALTER TABLE `pmhub_project_milestone` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `pmhub_project_stage`
--

DROP TABLE IF EXISTS `pmhub_project_stage`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `pmhub_project_stage` (
  `id` varchar(64) NOT NULL COMMENT '主键id',
  `stage_code` int NOT NULL COMMENT '阶段编码',
  `stage_name` varchar(100) NOT NULL COMMENT '阶段名称',
  `description` varchar(255) DEFAULT NULL COMMENT '阶段描述',
  `project_id` varchar(64) NOT NULL COMMENT '项目id',
  `deleted` tinyint(1) NOT NULL DEFAULT '0' COMMENT '是否删除 0-否 1-删除',
  `created_by` varchar(64) DEFAULT NULL COMMENT '创建人',
  `created_time` datetime DEFAULT NULL COMMENT '创建时间',
  `updated_by` varchar(64) DEFAULT NULL COMMENT '更新人',
  `updated_time` datetime DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='项目阶段';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `pmhub_project_stage`
--

LOCK TABLES `pmhub_project_stage` WRITE;
/*!40000 ALTER TABLE `pmhub_project_stage` DISABLE KEYS */;
INSERT INTO `pmhub_project_stage` VALUES ('0759c589dccfbf7d08db04b69130b19a',4,'新产品导出阶段',NULL,'ac46293612a3b458697bbeee34732142',0,'张同学','2026-10-21 13:34:24','张同学','2026-10-21 13:34:24'),('09d4ae592282d3d2304324f5d76a8de9',2,'研发实施阶段',NULL,'c0762bbcff9fba041d85f9d926203c74',0,'张同学','2026-10-21 15:52:56','张同学','2026-10-21 15:52:56'),('0daaf2b9de2b3c9bcb9d7c89eeff9c03',3,'交付验收阶段',NULL,'c3e462c400f66fe0b68d9d2c1bef9ffc',0,'admin','2024-04-01 16:01:10','admin','2024-04-01 16:01:10'),('1251fb7a029ecbf9cb99840c8e766bf2',4,'新产品导出阶段',NULL,'72fad7a594c97df784fc761b6366712f',0,'张同学','2026-10-21 11:30:37','张同学','2026-10-21 11:30:37'),('1e4010e8007c3fb231c431d72aa488eb',0,'项目立项阶段',NULL,'37364c555a8fbdc646c0e76327df1f7b',0,'张同学','2026-10-21 11:10:50','张同学','2026-10-21 11:10:50'),('21894a6e4c17739648d56f51b59145ed',2,'研发实施阶段',NULL,'2518b9bda9333568a51ca531bb1bff8e',0,'李辅导员','2026-10-21 11:19:31','李辅导员','2026-10-21 11:19:31'),('23e6d7e827dcfed53a0240f5ba60b7bd',4,'新产品导出阶段',NULL,'2518b9bda9333568a51ca531bb1bff8e',0,'李辅导员','2026-10-21 11:19:31','李辅导员','2026-10-21 11:19:31'),('2a49b98cdc3e5ab5c71d20fbcbe3d6b5',0,'项目立项阶段',NULL,'efccbc4c1f6517ec786f60576b5e308e',0,'张同学','2026-10-21 15:52:56','张同学','2026-10-21 15:52:56'),('31c3ebb2a493dbdd3737d9e9a194c130',2,'研发实施阶段',NULL,'72fad7a594c97df784fc761b6366712f',0,'张同学','2026-10-21 11:30:37','张同学','2026-10-21 11:30:37'),('340f96b1e7317c5a8bcb92a55dc00342',3,'交付验收阶段',NULL,'72fad7a594c97df784fc761b6366712f',0,'张同学','2026-10-21 11:30:37','张同学','2026-10-21 11:30:37'),('3a64eb0a8e1e85433e84d74e948c876a',0,'项目立项阶段',NULL,'2518b9bda9333568a51ca531bb1bff8e',0,'李辅导员','2026-10-21 11:19:31','李辅导员','2026-10-21 11:19:31'),('3d2deb896b240fd8b32f23941b4012b2',1,'研发设计输入阶段',NULL,'37364c555a8fbdc646c0e76327df1f7b',0,'张同学','2026-10-21 11:10:50','张同学','2026-10-21 11:10:50'),('3fe947a521c2030b6eef0f77f6bd781c',0,'项目立项阶段',NULL,'c0762bbcff9fba041d85f9d926203c74',0,'张同学','2026-10-21 15:52:56','张同学','2026-10-21 15:52:56'),('41bf9f43d90899798d930e289199a92e',2,'研发实施阶段',NULL,'ac46293612a3b458697bbeee34732142',0,'张同学','2026-10-21 13:34:24','张同学','2026-10-21 13:34:24'),('4220bb5cd00ac2dfcc1bea59529431f1',2,'研发实施阶段',NULL,'755790879c7195766eda5ddaf95a8b3a',0,'张同学','2026-10-21 11:15:45','张同学','2026-10-21 11:15:45'),('4325973a30ce9b9d7d5f1e4fa074891f',2,'研发实施阶段',NULL,'c3e462c400f66fe0b68d9d2c1bef9ffc',0,'admin','2024-04-01 16:01:10','admin','2024-04-01 16:01:10'),('55170fc24fca9992b39c91ccc864eff1',0,'项目立项阶段',NULL,'ac46293612a3b458697bbeee34732142',0,'张同学','2026-10-21 13:34:24','张同学','2026-10-21 13:34:24'),('5782f3aab32294a337a7e1e88d5178a0',3,'交付验收阶段',NULL,'ac46293612a3b458697bbeee34732142',0,'张同学','2026-10-21 13:34:24','张同学','2026-10-21 13:34:24'),('5a3eda6d32b85df82964021a7a042159',0,'项目立项阶段',NULL,'c3e462c400f66fe0b68d9d2c1bef9ffc',0,'admin','2024-04-01 16:01:10','admin','2024-04-01 16:01:10'),('5c40e5da93bd6fc343a0909a9f01c73c',3,'交付验收阶段',NULL,'aa3a0a9c72c6322d893768c3b05615fa',0,'admin','2024-04-01 14:58:43','admin','2024-04-01 14:58:43'),('5fda6edae443d0ec25cd06becd0e7654',4,'新产品导出阶段',NULL,'efccbc4c1f6517ec786f60576b5e308e',0,'张同学','2026-10-21 15:52:56','张同学','2026-10-21 15:52:56'),('6359652deefcbc760893e79f55b23a20',4,'新产品导出阶段',NULL,'aa3a0a9c72c6322d893768c3b05615fa',0,'admin','2024-04-01 14:58:43','admin','2024-04-01 14:58:43'),('64a586191a41de633fba33976af476ca',1,'研发设计输入阶段',NULL,'aa3a0a9c72c6322d893768c3b05615fa',0,'admin','2024-04-01 14:58:43','admin','2024-04-01 14:58:43'),('6d2230f9e1b5a71c9b643b58d89062ca',2,'研发实施阶段',NULL,'37364c555a8fbdc646c0e76327df1f7b',0,'张同学','2026-10-21 11:10:50','张同学','2026-10-21 11:10:50'),('83641c127c6514ff68222eb666f3cadf',1,'研发设计输入阶段',NULL,'c3e462c400f66fe0b68d9d2c1bef9ffc',0,'admin','2024-04-01 16:01:10','admin','2024-04-01 16:01:10'),('87b69e9cceb354f17e27a1e8ff9f551f',0,'项目立项阶段',NULL,'755790879c7195766eda5ddaf95a8b3a',0,'张同学','2026-10-21 11:15:45','张同学','2026-10-21 11:15:45'),('8c7441c41bcc7e824a7a4b3c1cd72d24',2,'研发实施阶段',NULL,'aa3a0a9c72c6322d893768c3b05615fa',0,'admin','2024-04-01 14:58:43','admin','2024-04-01 14:58:43'),('8d1018a8caffa1f1f317d28533e2ded0',3,'交付验收阶段',NULL,'37364c555a8fbdc646c0e76327df1f7b',0,'张同学','2026-10-21 11:10:50','张同学','2026-10-21 11:10:50'),('936cf8a130ce76e39b73e6e0ebe36800',0,'项目立项阶段',NULL,'aa3a0a9c72c6322d893768c3b05615fa',0,'admin','2024-04-01 14:58:43','admin','2024-04-01 14:58:43'),('a2e10f7ae3b25b82ad3a2f7949caac8f',4,'新产品导出阶段',NULL,'c0762bbcff9fba041d85f9d926203c74',0,'张同学','2026-10-21 15:52:56','张同学','2026-10-21 15:52:56'),('ad9fdbac2ff0b67c3fe8894f19f89074',3,'交付验收阶段',NULL,'c0762bbcff9fba041d85f9d926203c74',0,'张同学','2026-10-21 15:52:56','张同学','2026-10-21 15:52:56'),('b3dee2cf9f8575592b0eea894936eb05',4,'新产品导出阶段',NULL,'37364c555a8fbdc646c0e76327df1f7b',0,'张同学','2026-10-21 11:10:50','张同学','2026-10-21 11:10:50'),('bc40bbd44e04278eebb66f7c73008201',4,'新产品导出阶段',NULL,'755790879c7195766eda5ddaf95a8b3a',0,'张同学','2026-10-21 11:15:45','张同学','2026-10-21 11:15:45'),('c459c5b373983888cf0a98055a95451f',4,'新产品导出阶段',NULL,'c3e462c400f66fe0b68d9d2c1bef9ffc',0,'admin','2024-04-01 16:01:10','admin','2024-04-01 16:01:10'),('d28c85076613787fd02dd6dd322a5efd',2,'研发实施阶段',NULL,'efccbc4c1f6517ec786f60576b5e308e',0,'张同学','2026-10-21 15:52:56','张同学','2026-10-21 15:52:56'),('d483b743ba090031bc616b21ea1a7c9d',1,'研发设计输入阶段',NULL,'72fad7a594c97df784fc761b6366712f',0,'张同学','2026-10-21 11:30:37','张同学','2026-10-21 11:30:37'),('d96961880a9ffadbde205a8c9b7ceb16',3,'交付验收阶段',NULL,'2518b9bda9333568a51ca531bb1bff8e',0,'李辅导员','2026-10-21 11:19:31','李辅导员','2026-10-21 11:19:31'),('daa846a04d0d498d815a41ab6c4b0671',3,'交付验收阶段',NULL,'efccbc4c1f6517ec786f60576b5e308e',0,'张同学','2026-10-21 15:52:56','张同学','2026-10-21 15:52:56'),('e0331cfc15809248e74a6212476a940c',1,'研发设计输入阶段',NULL,'c0762bbcff9fba041d85f9d926203c74',0,'张同学','2026-10-21 15:52:56','张同学','2026-10-21 15:52:56'),('e2b5aa35da8078ae3edbddffbd9aa78e',1,'研发设计输入阶段',NULL,'efccbc4c1f6517ec786f60576b5e308e',0,'张同学','2026-10-21 15:52:56','张同学','2026-10-21 15:52:56'),('e5861b3cd67c3bdde11a9b31df7166fd',1,'研发设计输入阶段',NULL,'755790879c7195766eda5ddaf95a8b3a',0,'张同学','2026-10-21 11:15:45','张同学','2026-10-21 11:15:45'),('e7166af882a8f81ffbde9539165b9823',1,'研发设计输入阶段',NULL,'ac46293612a3b458697bbeee34732142',0,'张同学','2026-10-21 13:34:24','张同学','2026-10-21 13:34:24'),('e951b193b4cc4b4a37534f7052200301',1,'研发设计输入阶段',NULL,'2518b9bda9333568a51ca531bb1bff8e',0,'李辅导员','2026-10-21 11:19:31','李辅导员','2026-10-21 11:19:31'),('f70687298d0bad2cfb6c9aeff82d5bda',3,'交付验收阶段',NULL,'755790879c7195766eda5ddaf95a8b3a',0,'张同学','2026-10-21 11:15:45','张同学','2026-10-21 11:15:45'),('faf6fc5d1019787dfe06d74b36d99b91',0,'项目立项阶段',NULL,'72fad7a594c97df784fc761b6366712f',0,'张同学','2026-10-21 11:30:37','张同学','2026-10-21 11:30:37');
/*!40000 ALTER TABLE `pmhub_project_stage` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `pmhub_project_task`
--

DROP TABLE IF EXISTS `pmhub_project_task`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `pmhub_project_task` (
  `id` varchar(64) NOT NULL COMMENT '主键id',
  `created_by` varchar(64) DEFAULT NULL COMMENT '创建人',
  `created_time` datetime DEFAULT NULL COMMENT '创建时间',
  `updated_by` varchar(64) DEFAULT NULL COMMENT '更新人',
  `updated_time` datetime DEFAULT NULL COMMENT '更新时间',
  `task_name` varchar(100) DEFAULT NULL COMMENT '任务名称',
  `project_id` varchar(64) DEFAULT NULL COMMENT '项目id',
  `task_priority` tinyint(1) NOT NULL DEFAULT '0' COMMENT '任务优先级',
  `user_id` bigint NOT NULL COMMENT '用户id',
  `project_stage_id` varchar(64) NOT NULL COMMENT '项目阶段id',
  `description` varchar(500) DEFAULT NULL COMMENT '任务描述',
  `begin_time` datetime DEFAULT NULL COMMENT '预计开始时间',
  `end_time` datetime DEFAULT NULL COMMENT '预计结束时间',
  `close_time` datetime DEFAULT NULL COMMENT '截止时间',
  `task_pid` varchar(64) DEFAULT NULL COMMENT '任务父节点',
  `assign_to` varchar(64) DEFAULT NULL COMMENT '指派给谁',
  `status` tinyint(1) NOT NULL DEFAULT '0' COMMENT '任务状态',
  `execute_status` tinyint(1) NOT NULL DEFAULT '0' COMMENT '执行状态',
  `task_process` decimal(5,2) NOT NULL DEFAULT '0.00' COMMENT '任务进度',
  `deleted` tinyint(1) NOT NULL DEFAULT '0' COMMENT '是否删除',
  `deleted_time` datetime DEFAULT NULL,
  `task_flow` varchar(200) DEFAULT NULL COMMENT '所属流程',
  `task_type_id` varchar(64) DEFAULT NULL COMMENT '任务类型id',
  PRIMARY KEY (`id`) USING BTREE,
  KEY `idx` (`id`,`project_id`,`user_id`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='项目-任务表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `pmhub_project_task`
--

LOCK TABLES `pmhub_project_task` WRITE;
/*!40000 ALTER TABLE `pmhub_project_task` DISABLE KEYS */;
INSERT INTO `pmhub_project_task` VALUES ('0414ef914297d4bef45bf55ec6bba599','laige','2024-05-31 13:58:25','laige','2024-05-31 13:58:25','f','aa3a0a9c72c6322d893768c3b05615fa',4,173,'','',NULL,NULL,NULL,NULL,NULL,0,0,0.00,0,NULL,'',NULL),('4b3c00afaf7a6358b2108d465e0db48a','admin','2024-04-01 14:59:40','admin','2024-04-01 14:59:40','第一个任务','aa3a0a9c72c6322d893768c3b05615fa',0,1,'936cf8a130ce76e39b73e6e0ebe36800','<p>测试任务</p>',NULL,NULL,NULL,NULL,NULL,0,0,0.00,1,'2024-04-04 01:39:26','',NULL),('6dab92bed8d03d904962cca5dace9893','admin','2024-04-01 15:15:40','admin','2024-06-02 13:43:56','第一个任务','aa3a0a9c72c6322d893768c3b05615fa',0,1,'936cf8a130ce76e39b73e6e0ebe36800','🚀来个offer，民间开源实战项目，助力学生党和工作党拿个更好的offer💪🏻，欢迎 Follow 关注我们 👉﻿7',NULL,NULL,NULL,NULL,NULL,1,1,0.00,0,NULL,'',NULL),('99b6803d35b3b474568bebf0f97722dc','admin','2024-04-01 16:01:33','admin','2024-04-01 16:01:33','212','c3e462c400f66fe0b68d9d2c1bef9ffc',0,1,'','<p>12121</p>',NULL,NULL,NULL,NULL,NULL,0,0,0.00,1,'2024-04-02 14:51:49','',NULL),('f0ddb49790bba0cc58b833470de0d48c','admin','2024-04-01 14:59:21','admin','2024-04-01 14:59:21','第一个任务','aa3a0a9c72c6322d893768c3b05615fa',0,1,'936cf8a130ce76e39b73e6e0ebe36800','<p>测试任务</p>',NULL,NULL,NULL,NULL,NULL,0,0,0.00,1,'2024-04-04 01:39:33','',NULL);
/*!40000 ALTER TABLE `pmhub_project_task` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `pmhub_project_task_notify`
--

DROP TABLE IF EXISTS `pmhub_project_task_notify`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `pmhub_project_task_notify` (
  `id` varchar(64) NOT NULL,
  `task_id` varchar(64) DEFAULT NULL COMMENT '任务id',
  `user_id` int DEFAULT NULL COMMENT '用户id',
  `user_wx_name` varchar(64) DEFAULT NULL COMMENT '企业微信id',
  `project_id` varchar(64) DEFAULT NULL COMMENT '项目id',
  `overdue` tinyint(1) DEFAULT NULL COMMENT '是否逾期 0-否 1-是',
  `close_time` datetime DEFAULT NULL,
  `task_name` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='任务提醒表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `pmhub_project_task_notify`
--

LOCK TABLES `pmhub_project_task_notify` WRITE;
/*!40000 ALTER TABLE `pmhub_project_task_notify` DISABLE KEYS */;
/*!40000 ALTER TABLE `pmhub_project_task_notify` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `pmhub_project_task_process`
--

DROP TABLE IF EXISTS `pmhub_project_task_process`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `pmhub_project_task_process` (
  `id` varchar(64) NOT NULL,
  `extra_id` varchar(64) DEFAULT NULL COMMENT '项目任务id',
  `approved` varchar(10) DEFAULT NULL COMMENT '是否需要审批',
  `instance_id` varchar(64) DEFAULT NULL COMMENT '流程实例id',
  `deployment_id` varchar(64) DEFAULT NULL COMMENT '部署id',
  `definition_id` varchar(64) DEFAULT NULL COMMENT '流程定义id',
  `created_by` varchar(64) DEFAULT NULL,
  `created_time` datetime DEFAULT NULL,
  `updated_by` varchar(64) DEFAULT NULL,
  `updated_time` datetime DEFAULT NULL,
  `type` varchar(64) DEFAULT NULL COMMENT '类型task/project等',
  `task_id` varchar(64) DEFAULT NULL COMMENT '流程任务id',
  `url` varchar(1000) DEFAULT NULL COMMENT '详情地址',
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `pmhub_project_task_process`
--

LOCK TABLES `pmhub_project_task_process` WRITE;
/*!40000 ALTER TABLE `pmhub_project_task_process` DISABLE KEYS */;
/*!40000 ALTER TABLE `pmhub_project_task_process` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `pmhub_project_task_work_time`
--

DROP TABLE IF EXISTS `pmhub_project_task_work_time`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `pmhub_project_task_work_time` (
  `id` varchar(64) NOT NULL COMMENT '主键id',
  `project_task_id` varchar(64) NOT NULL COMMENT '任务id',
  `user_id` varchar(64) NOT NULL COMMENT '用户id',
  `work_time` decimal(5,2) DEFAULT NULL COMMENT '工时',
  `project_id` varchar(64) NOT NULL COMMENT '项目id',
  `created_by` varchar(64) DEFAULT NULL,
  `created_time` datetime DEFAULT NULL,
  `updated_by` varchar(64) DEFAULT NULL,
  `updated_time` datetime DEFAULT NULL,
  PRIMARY KEY (`id`) USING BTREE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='任务工时表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `pmhub_project_task_work_time`
--

LOCK TABLES `pmhub_project_task_work_time` WRITE;
/*!40000 ALTER TABLE `pmhub_project_task_work_time` DISABLE KEYS */;
/*!40000 ALTER TABLE `pmhub_project_task_work_time` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `undo_log`
--

DROP TABLE IF EXISTS `undo_log`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `undo_log` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `branch_id` bigint NOT NULL COMMENT 'branch transaction id',
  `xid` varchar(128) NOT NULL COMMENT 'global transaction id',
  `context` varchar(128) NOT NULL COMMENT 'undo_log context,such as serialization',
  `rollback_info` longblob NOT NULL COMMENT 'rollback info',
  `log_status` int NOT NULL COMMENT '0:normal status,1:defense status',
  `log_created` datetime(6) NOT NULL COMMENT 'create datetime',
  `log_modified` datetime(6) NOT NULL COMMENT 'modify datetime',
  PRIMARY KEY (`id`),
  UNIQUE KEY `ux_undo_log` (`xid`,`branch_id`),
  KEY `ix_log_created` (`log_created`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='AT transaction mode undo table';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `undo_log`
--

LOCK TABLES `undo_log` WRITE;
/*!40000 ALTER TABLE `undo_log` DISABLE KEYS */;
/*!40000 ALTER TABLE `undo_log` ENABLE KEYS */;
UNLOCK TABLES;
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

-- Dump completed on 2026-10-22  9:20:09
