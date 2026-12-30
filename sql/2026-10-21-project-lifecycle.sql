-- =============================================================
-- 项目生命周期（执行阶段 + 里程碑）
-- 背景：原来的 pmhub_project 只有"项目诞生"，没有"项目推进"。
--       stage_code 那套是企业研发阶段（研发设计输入/研发实施/交付验收），
--       套在大创项目上语义不对，而且没有任何地方会去推进它，
--       导致所有项目永远停在 stage_code=0、status=0、project_process=0。
--
-- 本脚本做三件事：
--   1. 项目主表补执行阶段与业务字段（学院、导师、计划节点）
--   2. 新建里程碑表承载中期检查 / 结题验收的提交与审核
--   3. 把已有项目初始化为"在研"，并从申报单回填缺失字段
--
-- 执行库：pmhub-project
-- =============================================================

USE `pmhub-project`;

-- -------------------------------------------------------------
-- 1. 项目主表扩展
-- -------------------------------------------------------------
ALTER TABLE `pmhub_project`
    ADD COLUMN `run_stage`         TINYINT      NOT NULL DEFAULT 1 COMMENT '执行阶段 1在研 2中期已通过 3已结题 9已终止' AFTER `status`,
    ADD COLUMN `college_id`        BIGINT       NULL COMMENT '所属学院id' AFTER `apply_no`,
    ADD COLUMN `college_name`      VARCHAR(100) NULL COMMENT '所属学院名称' AFTER `college_id`,
    ADD COLUMN `advisor_id`        BIGINT       NULL COMMENT '指导教师用户id' AFTER `college_name`,
    ADD COLUMN `advisor_name`      VARCHAR(64)  NULL COMMENT '指导教师姓名' AFTER `advisor_id`,
    ADD COLUMN `category`          VARCHAR(64)  NULL COMMENT '项目类别' AFTER `advisor_name`,
    ADD COLUMN `budget`            DECIMAL(12, 2) NULL COMMENT '经费预算' AFTER `category`,
    ADD COLUMN `plan_mid_time`     DATETIME     NULL COMMENT '计划中期检查时间' AFTER `budget`,
    ADD COLUMN `plan_finish_time`  DATETIME     NULL COMMENT '计划结题时间' AFTER `plan_mid_time`,
    ADD COLUMN `finish_time`       DATETIME     NULL COMMENT '实际结题时间' AFTER `plan_finish_time`;

-- -------------------------------------------------------------
-- 2. 里程碑表
--    同一项目同一类型允许多行：驳回后重新提交是新的一行，
--    这样每一轮的提交材料和审核意见都留得住，详情页能画完整轨迹。
-- -------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `pmhub_project_milestone`
(
    `id`                    VARCHAR(64)  NOT NULL COMMENT '主键',
    `project_id`            VARCHAR(64)  NOT NULL COMMENT '项目id',
    `apply_no`              VARCHAR(32)  NULL COMMENT '来源申报单号',
    `milestone_type`        TINYINT      NOT NULL COMMENT '1中期检查 2结题验收',
    `status`                TINYINT      NOT NULL DEFAULT 0 COMMENT '0待提交 1待指导教师审核 2待学院审核 3已通过 4已驳回',
    `submit_round`          INT          NOT NULL DEFAULT 1 COMMENT '第几次提交',
    `title`                 VARCHAR(200) NULL COMMENT '材料标题',
    `content`               TEXT         NULL COMMENT '阶段总结/结题总结',
    `attachment_json`       TEXT         NULL COMMENT '附件 [{name,url}]',
    `submit_by`             BIGINT       NULL COMMENT '提交人id',
    `submit_by_name`        VARCHAR(64)  NULL COMMENT '提交人姓名',
    `submit_time`           DATETIME     NULL COMMENT '提交时间',
    `advisor_id`            BIGINT       NULL COMMENT '指导教师id（冗余，待办查询用）',
    `advisor_opinion`       VARCHAR(500) NULL COMMENT '指导教师意见',
    `advisor_time`          DATETIME     NULL COMMENT '指导教师审核时间',
    `college_reviewer_id`   BIGINT       NULL COMMENT '学院审核人id',
    `college_reviewer_name` VARCHAR(64)  NULL COMMENT '学院审核人姓名',
    `college_opinion`       VARCHAR(500) NULL COMMENT '学院审核意见',
    `college_time`          DATETIME     NULL COMMENT '学院审核时间',
    `reject_reason`         VARCHAR(500) NULL COMMENT '驳回原因',
    `deadline`              DATETIME     NULL COMMENT '该节点截止时间',
    `deleted`               TINYINT      NOT NULL DEFAULT 0,
    `created_time`          DATETIME     NULL,
    `updated_time`          DATETIME     NULL,
    PRIMARY KEY (`id`),
    KEY `idx_project` (`project_id`, `milestone_type`, `deleted`),
    KEY `idx_advisor_todo` (`advisor_id`, `status`),
    KEY `idx_status` (`status`),
    KEY `idx_college_todo` (`status`, `milestone_type`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='项目里程碑（中期检查/结题验收）';

-- -------------------------------------------------------------
-- 3. 存量项目初始化
--    7 个是这次审批通过自动建的，2 个是老数据。
--    统一置为"在研"，进度 20%（立项完成即 20%，中期后 65%，结题 100%）。
-- -------------------------------------------------------------
UPDATE `pmhub_project`
SET `run_stage`       = 1,
    `project_process` = 20.00
WHERE `run_stage` = 1;

-- 从申报单回填学院 / 导师 / 类别 / 预算（同一 MySQL 实例，跨库 join）
UPDATE `pmhub_project` p
    JOIN `pmhub-workflow`.`pmhub_apply` a ON p.`apply_no` = a.`apply_no`
SET p.`college_id`    = a.`college_id`,
    p.`college_name`  = a.`college_name`,
    p.`advisor_id`    = a.`advisor_id`,
    p.`advisor_name`  = a.`advisor_name`,
    p.`category`      = a.`category`,
    p.`budget`        = a.`budget`
WHERE p.`apply_no` IS NOT NULL;

-- 计划节点：中期 = 起止时间的中点；结题 = 结束时间
UPDATE `pmhub_project`
SET `plan_mid_time`    = DATE_ADD(`close_begin_time`,
                                 INTERVAL TIMESTAMPDIFF(SECOND, `close_begin_time`, `close_end_time`) / 2 SECOND),
    `plan_finish_time` = `close_end_time`
WHERE `close_end_time` IS NOT NULL
  AND `plan_mid_time` IS NULL;
