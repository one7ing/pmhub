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
  `work_item_type` varchar(20) NOT NULL DEFAULT 'TASK' COMMENT '工作项类型 REQUIREMENT/TASK/BUG',
  `identifier` varchar(64) DEFAULT NULL COMMENT '工作项编号，如 PM-1',
  `seq_no` int DEFAULT NULL COMMENT '项目内序号',
  `duration` int DEFAULT NULL COMMENT '工期（天），0 表示关键节点',
  `is_milestone` tinyint NOT NULL DEFAULT '0' COMMENT '是否关键节点任务',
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
  KEY `idx` (`id`,`project_id`,`user_id`) USING BTREE,
  KEY `idx_project_type_status` (`project_id`,`work_item_type`,`status`,`deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='项目-任务表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `pmhub_project_task`
--

LOCK TABLES `pmhub_project_task` WRITE;
/*!40000 ALTER TABLE `pmhub_project_task` DISABLE KEYS */;
INSERT INTO `pmhub_project_task` VALUES ('0ab03c30c8246a4c5e9e826864e48188','admin','2026-11-04 15:18:06','admin','2026-11-04 16:27:31','看板页面开发','fd0fbdd8979a68485e2d9006e889c48a',2,'TASK',NULL,NULL,26,0,301,'51d61a330c4b0680d03c2b350fc9c33d','','2026-12-03 09:00:00','2026-12-28 18:00:00','2026-12-22 18:00:00',NULL,NULL,2,2,100.00,1,'2026-11-26 16:38:46',NULL,NULL),('0af9a9f525c43b32216049ba5afd74e3','admin','2026-11-04 15:18:06','admin','2026-11-05 13:36:21','中期检查','fd0fbdd8979a68485e2d9006e889c48a',2,'TASK',NULL,NULL,0,1,301,'4674bc7895d29198ab5b3e716a61e978','','2027-01-30 09:00:00','2027-01-30 18:00:00','2027-01-15 18:00:00',NULL,NULL,1,1,65.00,1,'2026-11-26 16:38:46',NULL,NULL),('1497588f62a0085ce9588eba67e7b2dd','周滔','2026-11-27 11:21:33','admin','2026-11-27 15:14:26','完成项目测试管理模块开发','e8b0b14d9f02b4081ca67a8f8b37ed35',0,'TASK','MH2026-2',2,0,1,1,'cd25d581a85e4afd1ac2daa1504cc56d',NULL,'2026-11-27 09:00:00','2026-11-27 18:00:00','2026-11-27 00:00:00',NULL,NULL,2,2,100.00,0,NULL,NULL,NULL),('1a017bb708fcaff1d11f7e724c5f648a','admin','2026-11-04 15:05:43','admin','2026-11-06 11:33:25','系统方案设计','37364c555a8fbdc646c0e76327df1f7b',2,'TASK',NULL,NULL,3,0,1,'3d2deb896b240fd8b32f23941b4012b2',NULL,'2027-02-14 09:00:00','2027-02-16 18:00:00','2026-11-13 18:00:00',NULL,NULL,1,1,0.00,1,'2026-11-26 16:38:46',NULL,NULL),('24baa3442185fc1de92a5ab3b2187ac8','admin','2026-11-04 15:18:07','admin','2026-11-04 16:27:31','结题验收','fd0fbdd8979a68485e2d9006e889c48a',2,'TASK',NULL,NULL,0,1,301,'4674bc7895d29198ab5b3e716a61e978','','2027-04-30 09:00:00','2027-04-30 18:00:00','2027-04-28 18:00:00',NULL,NULL,2,2,100.00,1,'2026-11-26 16:38:46',NULL,NULL),('2abbcd8b8c912f0d8d97452ac4d9dbf2','admin','2026-11-27 12:39:48','admin','2026-11-27 15:14:26','需求管理模块','e8b0b14d9f02b4081ca67a8f8b37ed35',0,'TASK',NULL,NULL,0,1,1,'15691c7affe6ed64336943fd90213a49',NULL,'2026-11-27 09:00:00','2026-11-27 18:00:00','2026-11-30 00:00:00',NULL,NULL,0,0,0.00,1,'2026-12-15 16:16:38',NULL,NULL),('33ec93a502b35041d90eada1fdabff4e','admin','2026-11-27 11:01:50','admin','2026-11-27 11:01:50','y','e8b0b14d9f02b4081ca67a8f8b37ed35',2,'TASK',NULL,NULL,NULL,0,1,'fdfe6543ca752727298d46cda24d3b5a',NULL,NULL,NULL,NULL,NULL,NULL,0,0,0.00,1,'2026-11-27 11:15:01',NULL,NULL),('3585a6c78c3670e058564ec9b43d6aba','周滔','2026-11-27 11:20:28','admin','2026-11-27 15:14:26','完成AI智能体模块方案梳理','e8b0b14d9f02b4081ca67a8f8b37ed35',2,'TASK',NULL,NULL,0,1,1,'15691c7affe6ed64336943fd90213a49',NULL,'2026-11-27 09:00:00','2026-11-27 18:00:00','2026-12-06 00:00:00',NULL,NULL,0,0,0.00,1,'2026-12-15 16:16:36',NULL,NULL),('4c7da6a38a5e880f8f8b721e298c082d','admin','2026-12-17 14:55:10','admin','2026-12-18 14:24:52','子任务-梳理验收清单','e8b0b14d9f02b4081ca67a8f8b37ed35',0,'TASK','MH2026-4',4,NULL,0,1,'fdfe6543ca752727298d46cda24d3b5a','',NULL,NULL,NULL,'ea8e8ad67ffab717cb4039eaa8205999',NULL,1,1,99.00,0,NULL,NULL,NULL),('58c75954b1cdd82ec480ddba2d9fef08','admin','2026-11-04 15:05:43','student1','2026-11-06 11:33:25','结题验收','37364c555a8fbdc646c0e76327df1f7b',2,'TASK',NULL,NULL,2,0,1,'8d1018a8caffa1f1f317d28533e2ded0',NULL,'2027-02-25 09:00:00','2027-02-26 18:00:00','2026-11-26 18:00:00',NULL,NULL,1,1,0.00,1,'2026-11-26 16:38:46',NULL,NULL),('60522216093e249910f69e677916b6a1','周滔','2026-11-27 11:21:13','admin','2026-11-27 15:14:26','完成测试管理模块方案梳理','e8b0b14d9f02b4081ca67a8f8b37ed35',0,'TASK','MH2026-1',1,0,1,1,'cd25d581a85e4afd1ac2daa1504cc56d',NULL,'2026-11-28 09:00:00','2026-11-28 18:00:00','2026-11-27 00:00:00',NULL,NULL,2,2,100.00,0,NULL,NULL,NULL),('67e8cbca149eb2c65e1be88e73e5108e','admin','2026-12-16 15:30:05','admin','2026-12-16 15:30:05','异步导入联调任务-DELETE','e8b0b14d9f02b4081ca67a8f8b37ed35',2,'TASK',NULL,NULL,NULL,0,1,'fdfe6543ca752727298d46cda24d3b5a',NULL,'2026-12-16 00:00:00','2026-12-20 00:00:00','2026-12-21 18:00:00',NULL,NULL,0,0,0.00,1,'2026-12-16 15:31:23',NULL,NULL),('6f4a7ce8754a0aef58644e0a6c4dbc12','admin','2026-11-04 15:05:42','admin','2026-11-06 13:44:27','需求调研与分析','37364c555a8fbdc646c0e76327df1f7b',1,'TASK',NULL,NULL,5,0,1,'3d2deb896b240fd8b32f23941b4012b2',NULL,'2027-02-09 09:00:00','2027-02-13 18:00:00','2026-11-10 18:00:00',NULL,NULL,0,0,0.00,1,'2026-11-26 16:38:46',NULL,NULL),('7cc03809be3148a352ed600ef4cb7484','admin','2026-11-04 15:05:43','admin','2026-11-06 11:33:25','联调与测试','37364c555a8fbdc646c0e76327df1f7b',2,'TASK',NULL,NULL,3,0,1,'6d2230f9e1b5a71c9b643b58d89062ca',NULL,'2027-02-22 09:00:00','2027-02-24 18:00:00','2026-11-25 18:00:00',NULL,NULL,1,1,0.00,1,'2026-11-26 16:38:46',NULL,NULL),('815ce3c94349e337972493b71115d61c','admin','2026-12-21 14:40:15','admin','2026-12-22 11:25:19','我不知道','f5c66b4513de80e7db58be0f9560c0f5',2,'REQUIREMENT','MH2026-1',1,NULL,0,1,'8e8a77bf28eee5501b8a5a8436b50a5a','我u这似乎飒飒撒',NULL,NULL,NULL,NULL,NULL,1,1,10.00,0,NULL,NULL,NULL),('8e835f0f8b471c2a5674d1b780b3ae52','admin','2026-11-04 15:05:43','admin','2026-11-06 11:33:25','核心模块开发','37364c555a8fbdc646c0e76327df1f7b',2,'TASK',NULL,NULL,5,0,1,'6d2230f9e1b5a71c9b643b58d89062ca',NULL,'2027-02-17 09:00:00','2027-02-21 18:00:00','2026-11-20 18:00:00',NULL,NULL,1,1,0.00,1,'2026-11-26 16:38:46',NULL,NULL),('93fcd4482c66dadf1f71c58e881966fa','admin','2026-11-04 15:18:06','admin','2026-11-04 15:26:54','指标接口联调','fd0fbdd8979a68485e2d9006e889c48a',2,'TASK',NULL,NULL,32,0,301,'51d61a330c4b0680d03c2b350fc9c33d',NULL,'2026-12-29 09:00:00','2027-01-29 18:00:00','2027-01-05 18:00:00',NULL,NULL,1,1,0.00,1,'2026-11-26 16:38:46',NULL,NULL),('9778b8d9ed78dbb923c9b0bbfa47c63c','admin','2026-12-21 14:40:51','admin','2026-12-22 11:26:10','我没有实力','f5c66b4513de80e7db58be0f9560c0f5',2,'BUG','MH2026-3',3,NULL,0,1,'18a0f4e9ecd29b3fe551b52fea215741','的方法是第三方',NULL,NULL,NULL,NULL,NULL,2,2,100.00,0,NULL,NULL,NULL),('97de77dd4227858bdc940e8de2f0a315','admin','2026-11-04 15:18:05','admin','2026-11-04 16:14:13','需求调研与指标梳理','fd0fbdd8979a68485e2d9006e889c48a',2,'TASK',NULL,NULL,12,0,301,'827ffdcf6d6499023fc47f8c7ebbb2c1',NULL,'2026-11-05 09:00:00','2026-11-16 18:00:00','2026-11-14 18:00:00',NULL,NULL,1,1,0.00,1,'2026-11-26 16:38:46',NULL,NULL),('99f83ff7707de0cb1fba31bf14a58c0f','admin','2026-12-21 14:40:36','admin','2026-12-21 14:41:10','我要投简历','f5c66b4513de80e7db58be0f9560c0f5',2,'TASK','MH2026-2',2,NULL,0,1,'340a7eedf75dd4f628a971f2571dea98','水水水水水水水',NULL,NULL,NULL,NULL,NULL,2,2,100.00,0,NULL,NULL,NULL),('b99033d0c1c3368df51a99da9cedbdce','admin','2026-11-04 15:18:06','admin','2026-11-04 15:26:54','数据源接入与指标建模','fd0fbdd8979a68485e2d9006e889c48a',2,'TASK',NULL,NULL,16,0,301,'827ffdcf6d6499023fc47f8c7ebbb2c1',NULL,'2026-11-17 09:00:00','2026-12-02 18:00:00','2026-11-28 18:00:00',NULL,NULL,1,1,0.00,1,'2026-11-26 16:38:46',NULL,NULL),('cadd7308f2d385348ce120050df7510c','admin','2026-12-18 16:26:35','admin','2026-12-18 16:26:35','验收-新建卡片进度100','e33b80d1e2c9379c39f8e6950d3ae11b',2,'TASK','MH2026-1',1,NULL,0,1,'b34fafcb1a04ffcf194d7cf9e07adbb5','',NULL,NULL,NULL,NULL,NULL,2,0,100.00,1,'2026-12-18 16:28:24',NULL,NULL),('d118948c534a53cb761568f5db68038f','admin','2026-12-18 11:35:56','admin','2026-12-18 11:35:56','验收临时缺陷-UI测试','e8b0b14d9f02b4081ca67a8f8b37ed35',2,'BUG','MH2026-5',5,NULL,0,1,'fdfe6543ca752727298d46cda24d3b5a','',NULL,NULL,NULL,NULL,NULL,0,0,0.00,1,'2026-12-18 11:36:17',NULL,NULL),('deacfab0ee73bc8ad127339c5216f7cb','周滔','2026-11-27 11:15:26','admin','2026-11-27 11:18:37','完成测试管理模块','e8b0b14d9f02b4081ca67a8f8b37ed35',1,'TASK',NULL,NULL,1,0,1,'fdfe6543ca752727298d46cda24d3b5a',NULL,'2026-11-27 09:00:00','2026-11-27 18:00:00','2026-11-27 00:00:00',NULL,NULL,1,1,0.00,1,'2026-11-27 11:20:35',NULL,NULL),('ea8e8ad67ffab717cb4039eaa8205999','admin','2026-12-17 14:54:54','admin','2026-12-22 11:50:46','ONES改造验收测试需求','e8b0b14d9f02b4081ca67a8f8b37ed35',2,'REQUIREMENT','MH2026-3',3,NULL,0,1,'fdfe6543ca752727298d46cda24d3b5a','',NULL,NULL,NULL,NULL,NULL,2,2,100.00,0,NULL,NULL,NULL),('ec923a1dac73092f809f61f62534c4e6','admin','2026-12-22 11:47:11','admin','2026-12-22 11:47:11','1','f5c66b4513de80e7db58be0f9560c0f5',2,'TASK','MH2026-4',4,NULL,0,2,'340a7eedf75dd4f628a971f2571dea98','1',NULL,NULL,NULL,NULL,NULL,0,0,0.00,0,NULL,NULL,NULL),('f9e8220a8ef530539d5f41541e0d0d52','admin','2026-11-04 15:18:06','admin','2026-11-04 15:26:54','试运行与优化','fd0fbdd8979a68485e2d9006e889c48a',2,'TASK',NULL,NULL,89,0,301,'4674bc7895d29198ab5b3e716a61e978',NULL,'2027-01-31 09:00:00','2027-04-29 18:00:00','2027-03-31 18:00:00',NULL,NULL,1,1,0.00,1,'2026-11-26 16:38:46',NULL,NULL),('fa54fc2a3f427cfe837f9653bc1fd66d','admin','2026-12-18 16:27:17','admin','2026-12-18 16:27:55','验收-继续创建-进度45','e33b80d1e2c9379c39f8e6950d3ae11b',2,'TASK','MH2026-2',2,NULL,0,1,'b34fafcb1a04ffcf194d7cf9e07adbb5','',NULL,NULL,NULL,NULL,NULL,2,2,100.00,1,'2026-12-18 16:28:13',NULL,NULL),('t-001','admin','2026-11-16 10:00:00','admin','2026-11-26 16:38:46','整理设备手册与维修工单样本集','p-1001',0,'TASK',NULL,NULL,2,0,1,'s-p-1001-1','对齐设备分类与工单字段规范，补齐图像、语音样本的授权信息。','2026-11-18 09:00:00','2026-11-28 18:00:00','2026-11-28 18:00:00',NULL,'陈昊',1,1,70.00,1,'2026-11-27 11:19:01',NULL,NULL),('t-002','周雨薇','2026-11-20 15:12:00','admin','2026-11-27 12:27:41','跨模态检索召回率评测集搭建','p-1001',1,'TASK',NULL,NULL,6,0,2,'s-p-1001-2','构建 500 组“图-文-音”查询对，覆盖 6 类设备与工单场景。','2026-11-27 09:00:00','2026-12-05 18:00:00','2026-12-05 18:00:00',NULL,'周雨薇',1,1,40.00,1,'2026-12-14 11:20:28',NULL,NULL),('t-003','admin','2026-11-08 09:30:00','admin','2026-11-26 16:38:46','第 3 期研发工作坊排期与物料','p-1002',0,'TASK',NULL,NULL,12,0,3,'s-p-1002-3','确定 12 个部门的培训场地与讲师，输出课程包印刷稿。','2026-11-10 09:00:00','2026-11-22 18:00:00','2026-11-22 18:00:00',NULL,'李思远',3,1,45.00,1,'2026-11-27 11:43:22',NULL,NULL),('t-004','admin','2026-11-21 11:20:00','admin','2026-11-26 16:38:46','涪陵段第 4 批水样采集与送检','p-1003',2,'TASK',NULL,NULL,7,0,2,'s-p-1003-3','按 SOP 采集 6 个断面表层水样，冷链送实验室。','2026-11-24 09:00:00','2026-12-02 18:00:00','2026-12-02 18:00:00',NULL,'周雨薇',1,1,30.00,1,'2026-12-15 16:16:34',NULL,NULL),('t-005','admin','2026-11-06 14:00:00','admin','2026-11-26 16:38:46','RFID 读写器选型与压力测试','p-1005',1,'TASK',NULL,NULL,5,0,1,'s-p-1005-2','对比 3 家厂商读写器，完成 200 标签并发识别测试。','2026-11-10 09:00:00','2026-11-20 18:00:00','2026-11-20 18:00:00',NULL,'陈昊',2,2,100.00,1,'2026-11-27 11:19:06',NULL,NULL),('t-006','admin','2026-11-25 09:10:00','admin','2026-11-26 16:38:46','超期未归预警规则配置','p-1005',2,'TASK',NULL,NULL,11,0,5,'s-p-1005-3','按危化品类别配置归还时限，超期推送给安全员与直属主管。','2026-12-01 09:00:00','2026-12-12 18:00:00','2026-12-12 18:00:00',NULL,'孙可',0,0,0.00,1,'2026-12-15 16:16:30',NULL,NULL),('t-007','admin','2026-11-23 16:40:00','admin','2026-11-26 16:38:46','教材知识点抽取脚本联调','p-1007',1,'TASK',NULL,NULL,8,0,5,'s-p-1007-1','对 3 本教材做章节切分与实体识别，评估抽取准确率。','2026-11-25 09:00:00','2026-12-08 18:00:00','2026-12-08 18:00:00',NULL,'孙可',1,1,55.00,1,'2026-12-15 16:16:32',NULL,NULL),('t-008','王嘉禾','2026-11-25 10:00:00','admin','2026-11-27 11:07:56','检索接口鉴权与限流方案','p-1001',3,'TASK','MH2026-1',1,9,0,4,'s-p-1001-3','统一账号走网关鉴权，外部开放接口按 QPS 限流。','2026-12-10 09:00:00','2026-12-20 18:00:00','2026-12-20 18:00:00',NULL,'王嘉禾',0,0,0.00,0,NULL,NULL,NULL);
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
  `biz_type` varchar(16) NOT NULL DEFAULT 'TASK' COMMENT '业务类型：TASK 任务 / MATERIAL 材料节点',
  `biz_id` varchar(64) DEFAULT NULL COMMENT '业务对象 id：任务为 task_id，材料为 project_id',
  `notify_type` varchar(32) NOT NULL DEFAULT 'TASK_NEAR' COMMENT 'TASK_NEAR 待逾期 / TASK_OVERDUE 已逾期 / MATERIAL_MID 中期材料临期 / MATERIAL_FINISH 结题材料临期',
  `notify_level` tinyint NOT NULL DEFAULT '1' COMMENT '级别：1 提示 2 警告 3 严重',
  `title` varchar(200) DEFAULT NULL COMMENT '预警标题',
  `content` varchar(500) DEFAULT NULL COMMENT '预警内容',
  `read_status` tinyint NOT NULL DEFAULT '0' COMMENT '0 未读 1 已读',
  `handle_status` tinyint NOT NULL DEFAULT '0' COMMENT '0 未处理 1 已处理',
  `handle_time` datetime DEFAULT NULL COMMENT '处理时间',
  `handle_by` bigint DEFAULT NULL COMMENT '处理人',
  `notify_date` date DEFAULT NULL COMMENT '生成日期，用于同日去重',
  `created_time` datetime DEFAULT NULL COMMENT '生成时间',
  `updated_time` datetime DEFAULT NULL COMMENT '更新时间',
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE KEY `uk_notify_once` (`biz_type`,`biz_id`,`notify_type`,`notify_date`,`user_id`),
  KEY `idx_notify_user` (`user_id`,`read_status`,`created_time`),
  KEY `idx_notify_project` (`project_id`,`notify_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='任务提醒表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `pmhub_project_task_notify`
--

LOCK TABLES `pmhub_project_task_notify` WRITE;
/*!40000 ALTER TABLE `pmhub_project_task_notify` DISABLE KEYS */;
INSERT INTO `pmhub_project_task_notify` VALUES ('60e619baa2920e692b3e8c46066bd4b3',NULL,1,NULL,'p-1001',0,'2026-11-30 00:00:00','中期检查','MATERIAL','p-1001','MATERIAL_MID',2,'中期检查材料还有 3 天截止','项目【企业智能问答平台（一期）】的中期检查材料需在 2026-11-30 前提交，当前状态：尚未提交。',0,0,NULL,NULL,'2026-11-27','2026-11-27 12:53:57','2026-11-27 12:53:57'),('c4faf0ec33c65c58a5a452d6465e281a',NULL,1,NULL,'p-1007',0,'2026-12-20 00:00:00','中期检查','MATERIAL','p-1007','MATERIAL_MID',2,'中期检查材料还有 6 天截止','项目【基于知识图谱的运营素材智能推荐】的中期检查材料需在 2026-12-20 前提交，当前状态：尚未提交。',0,0,NULL,NULL,'2026-12-14','2026-12-14 11:20:13','2026-12-14 11:20:13'),('c8a9055f4149eae2323e3db0d2f45d07',NULL,1,NULL,'p-1003',0,'2026-12-01 00:00:00','中期检查','MATERIAL','p-1003','MATERIAL_MID',2,'中期检查材料还有 4 天截止','项目【核心业务链路可观测性与告警治理】的中期检查材料需在 2026-12-01 前提交，当前状态：尚未提交。',0,0,NULL,NULL,'2026-11-27','2026-11-27 12:53:57','2026-11-27 12:53:57'),('f1f93be260d16d2fbc2343b0de48a288',NULL,1,NULL,'p-1005',0,'2026-12-15 00:00:00','中期检查','MATERIAL','p-1005','MATERIAL_MID',2,'中期检查材料还有 1 天截止','项目【设备资产智能台账与预警系统】的中期检查材料需在 2026-12-15 前提交，当前状态：尚未提交。',0,0,NULL,NULL,'2026-12-14','2026-12-14 11:20:13','2026-12-14 11:20:13'),('n1','t-002',1,NULL,'p-1001',0,'2026-12-05 18:00:00','跨模态检索召回率评测集搭建','TASK','t-002','TASK_NEAR',2,'「跨模态检索召回率评测集搭建」将在 8 天后到期','任务当前进度 0%，负责人周雨薇，请及时跟进。',1,0,NULL,NULL,'2026-11-26','2026-11-26 08:30:00','2026-11-27 12:32:40'),('n2','t-003',1,NULL,'p-1002',1,'2026-11-22 18:00:00','第 3 期研发工作坊排期与物料','TASK','t-003','TASK_OVERDUE',3,'「第 3 期研发工作坊排期与物料」已逾期 5 天','任务截止 2026-11-22，当前进度 45%。',0,0,NULL,NULL,'2026-11-26','2026-11-26 08:00:00','2026-11-26 16:38:46'),('n3',NULL,1,NULL,'p-1001',0,NULL,NULL,'APPLY','a-2026-0521','APPLY_TODO',1,'刘一诺的申报单等待归口部门审核','申报单 SB202605170031 已停留 12 小时。',1,0,NULL,NULL,'2026-11-25','2026-11-25 09:12:00','2026-11-26 16:38:46'),('n4','t-002',1,NULL,'p-1001',0,'2026-12-05 18:00:00','中期检查材料已提交','MATERIAL','p-1001','MATERIAL_MID',1,'中期检查材料已提交，等待直属主管审核','项目「企业智能问答平台（一期）」的中期检查材料已提交，等待审核。',1,1,'2026-11-20 10:30:00',NULL,'2026-11-20','2026-11-20 10:30:00','2026-11-26 16:38:46'),('n5',NULL,1,NULL,NULL,0,NULL,NULL,'SYSTEM',NULL,'SYSTEM',1,'2026 年度项目结项验收工作安排','结项材料提交截止 2026-12-15，请各项目组提前准备。',1,1,'2026-12-14 16:32:52',1,'2026-11-18','2026-11-18 15:00:00','2026-12-14 16:32:52');
/*!40000 ALTER TABLE `pmhub_project_task_notify` ENABLE KEYS */;
UNLOCK TABLES;
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

-- Dump completed on 2026-12-22 13:40:39
