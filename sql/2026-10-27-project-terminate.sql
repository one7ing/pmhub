-- 项目终止/退出机制
-- 之前 TERMINATED(9) 只有枚举定义，没有任何接口能触发，项目一旦立项只能走到结题。
-- 现在：负责人（学生）或指导教师可发起终止申请；
--       学生发起的需要导师确认，导师/管理员发起的直接生效；
--       通过后 run_stage=9，项目不再接收里程碑材料。
USE `pmhub-project`;

CREATE TABLE IF NOT EXISTS `pmhub_project_terminate` (
  `id`            varchar(64)  NOT NULL                COMMENT '主键',
  `project_id`    varchar(64)  NOT NULL                COMMENT '项目ID',
  `apply_no`      varchar(32)  DEFAULT NULL            COMMENT '申报编号快照',
  `reason`        varchar(500) NOT NULL                COMMENT '终止原因',
  `status`        tinyint      NOT NULL DEFAULT 0      COMMENT '0待导师审核 1已通过(终止生效) 2已驳回',
  `applicant_id`  bigint       NOT NULL                COMMENT '发起人ID',
  `applicant_name` varchar(64) DEFAULT NULL            COMMENT '发起人姓名',
  `is_advisor_init` tinyint(1) NOT NULL DEFAULT 0      COMMENT '是否导师/管理员发起,1则直接生效',
  `auditor_id`    bigint       DEFAULT NULL            COMMENT '审核人ID',
  `auditor_name`  varchar(64)  DEFAULT NULL            COMMENT '审核人姓名',
  `audit_opinion` varchar(500) DEFAULT NULL            COMMENT '审核意见',
  `audit_time`    datetime     DEFAULT NULL            COMMENT '审核时间',
  `deleted`       tinyint(1)   NOT NULL DEFAULT 0      COMMENT '逻辑删除',
  `created_time`  datetime     DEFAULT NULL            COMMENT '发起时间',
  `updated_time`  datetime     DEFAULT NULL            COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_terminate_project` (`project_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='项目终止申请';

ALTER TABLE `pmhub_project`
  ADD COLUMN `terminate_reason` varchar(500) DEFAULT NULL COMMENT '终止原因' AFTER `run_stage`,
  ADD COLUMN `terminated_time` datetime DEFAULT NULL COMMENT '终止时间' AFTER `terminate_reason`;
