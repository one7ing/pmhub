-- =====================================================================
-- P1：专家评审打分 + 材料多版本
-- 库：pmhub-project
-- 执行：mysql -uroot -p --default-character-set=utf8mb4 < 本文件
-- =====================================================================

USE `pmhub-project`;

-- ---------------------------------------------------------------------
-- 1. 评分项配置
--    category 为空表示通用项；按项目类别配置时优先取类别匹配的项
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `pmhub_review_item` (
  `id`           varchar(64)   NOT NULL                COMMENT '主键',
  `category`     varchar(32)   DEFAULT NULL            COMMENT '适用项目类别，空表示通用',
  `item_name`    varchar(100)  NOT NULL                COMMENT '评分项名称',
  `item_desc`    varchar(500)  DEFAULT NULL            COMMENT '评分说明，给专家看的口径',
  `weight`       decimal(5,2)  NOT NULL DEFAULT '1.00' COMMENT '权重，汇总时按权重加权平均',
  `max_score`    decimal(5,2)  NOT NULL DEFAULT '100.00' COMMENT '单项满分',
  `sort_no`      int           NOT NULL DEFAULT '0'    COMMENT '排序',
  `deleted`      tinyint(1)    NOT NULL DEFAULT '0'    COMMENT '是否删除 0-否 1-是',
  `created_by`   varchar(64)   DEFAULT NULL            COMMENT '创建人',
  `created_time` datetime      DEFAULT NULL            COMMENT '创建时间',
  `updated_by`   varchar(64)   DEFAULT NULL            COMMENT '更新人',
  `updated_time` datetime      DEFAULT NULL            COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_item_category` (`category`, `deleted`, `sort_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='评审评分项配置';

-- ---------------------------------------------------------------------
-- 2. 评审任务（项目 × 专家 × 轮次）
--    一行代表「某专家被指派评审某个项目」，也是专家侧待办的载体
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `pmhub_review_assign` (
  `id`            varchar(64)  NOT NULL               COMMENT '主键',
  `project_id`    varchar(64)  NOT NULL               COMMENT '被评项目id',
  `expert_id`     bigint       NOT NULL               COMMENT '专家用户id',
  `expert_name`   varchar(64)  DEFAULT NULL           COMMENT '专家姓名冗余，列表不用再查用户表',
  `round`         int          NOT NULL DEFAULT '1'   COMMENT '评审轮次',
  `status`        tinyint      NOT NULL DEFAULT '0'   COMMENT '0-待评 1-已提交',
  `total_score`   decimal(6,2) DEFAULT NULL           COMMENT '加权总分，提交时算好落库',
  `final_comment` varchar(500) DEFAULT NULL           COMMENT '总体评语',
  `assign_by`     varchar(64)  DEFAULT NULL           COMMENT '分配人',
  `assign_time`   datetime     DEFAULT NULL           COMMENT '分配时间',
  `finish_time`   datetime     DEFAULT NULL           COMMENT '提交时间',
  `deleted`       tinyint(1)   NOT NULL DEFAULT '0'   COMMENT '是否删除 0-否 1-是',
  `created_by`    varchar(64)  DEFAULT NULL           COMMENT '创建人',
  `created_time`  datetime     DEFAULT NULL           COMMENT '创建时间',
  `updated_by`    varchar(64)  DEFAULT NULL           COMMENT '更新人',
  `updated_time`  datetime     DEFAULT NULL           COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_assign_project_expert_round` (`project_id`, `expert_id`, `round`, `deleted`),
  KEY `idx_assign_expert` (`expert_id`, `status`, `deleted`),
  KEY `idx_assign_project` (`project_id`, `deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='评审任务指派';

-- ---------------------------------------------------------------------
-- 3. 打分明细
--    每个评分项一行，uk 保证同一份任务里一项只有一条，重复提交走覆盖而不是新增
-- ---------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `pmhub_review_score` (
  `id`           varchar(64)  NOT NULL              COMMENT '主键',
  `assign_id`    varchar(64)  NOT NULL              COMMENT '评审任务id',
  `project_id`   varchar(64)  NOT NULL              COMMENT '项目id，冗余便于按项目聚合',
  `expert_id`    bigint       NOT NULL              COMMENT '专家id',
  `item_id`      varchar(64)  NOT NULL              COMMENT '评分项id',
  `item_name`    varchar(100) DEFAULT NULL          COMMENT '评分项名称快照',
  `weight`       decimal(5,2) DEFAULT NULL          COMMENT '权重快照',
  `max_score`    decimal(5,2) DEFAULT NULL          COMMENT '满分快照',
  `score`        decimal(5,2) NOT NULL              COMMENT '得分',
  `comment`      varchar(500) DEFAULT NULL          COMMENT '单项评语',
  `deleted`      tinyint(1)   NOT NULL DEFAULT '0'  COMMENT '是否删除 0-否 1-是',
  `created_by`   varchar(64)  DEFAULT NULL          COMMENT '创建人',
  `created_time` datetime     DEFAULT NULL          COMMENT '创建时间',
  `updated_by`   varchar(64)  DEFAULT NULL          COMMENT '更新人',
  `updated_time` datetime     DEFAULT NULL          COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_score_assign_item` (`assign_id`, `item_id`),
  KEY `idx_score_project` (`project_id`, `deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='专家打分明细';

-- ---------------------------------------------------------------------
-- 4. 材料版本
--    version 从 1 开始，同一 (project_id, biz_type) 下自增；
--    is_latest 只留最新一条为 1，列表默认只查最新
-- ---------------------------------------------------------------------
ALTER TABLE `pmhub_project_file`
  ADD COLUMN `version`      int         NOT NULL DEFAULT '1'       COMMENT '版本号，同项目同类型从1自增' AFTER `path_name`,
  ADD COLUMN `is_latest`    tinyint(1)  NOT NULL DEFAULT '1'       COMMENT '是否最新版本 1-是 0-历史' AFTER `version`,
  ADD COLUMN `biz_type`     varchar(32) NOT NULL DEFAULT 'other'   COMMENT '材料类型：apply_book申报书/mid_report中期报告/final_report结题报告/other其他' AFTER `is_latest`,
  ADD COLUMN `audit_status` tinyint(1)  NOT NULL DEFAULT '0'       COMMENT '材料审核状态 0-未审核 1-通过 2-驳回' AFTER `biz_type`;

ALTER TABLE `pmhub_project_file`
  ADD INDEX `idx_file_project_biz` (`project_id`, `biz_type`, `is_latest`);

-- ---------------------------------------------------------------------
-- 5. 初始化评分项（学校场景常用四项，可在页面上增删改）
-- ---------------------------------------------------------------------
INSERT INTO `pmhub_review_item` (`id`, `category`, `item_name`, `item_desc`, `weight`, `max_score`, `sort_no`,
                                 `deleted`, `created_by`, `created_time`)
SELECT * FROM (
  SELECT 'RI001' AS id, NULL AS category, '选题价值' AS item_name,
         '选题是否符合专业方向、有无实际应用价值' AS item_desc,
         1.00 AS weight, 100.00 AS max_score, 1 AS sort_no, 0 AS deleted,
         'system' AS created_by, NOW() AS created_time
  UNION ALL SELECT 'RI002', NULL, '方案可行性', '技术路线是否清晰、进度安排是否合理', 1.20, 100.00, 2, 0, 'system', NOW()
  UNION ALL SELECT 'RI003', NULL, '创新性', '方法与成果是否有创新点', 1.20, 100.00, 3, 0, 'system', NOW()
  UNION ALL SELECT 'RI004', NULL, '材料规范性', '申报书填写完整、附件齐全、格式规范', 0.80, 100.00, 4, 0, 'system', NOW()
) t
WHERE NOT EXISTS (SELECT 1 FROM `pmhub_review_item` LIMIT 1);
