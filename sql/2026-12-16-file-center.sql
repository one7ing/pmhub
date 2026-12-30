-- =====================================================================
-- PMHub 文件中心重构 - 阶段 1
-- 日期：2026-12-16
-- 说明：旧文件均为本地测试数据，经确认直接 DROP 后按新模型重建。
--       本脚本只操作数据库；磁盘文件需人工确认后清理。
-- =====================================================================

-- ---------------------------------------------------------------------
-- 项目库：项目材料 / 任务交付物 / 模板 / 异步结果文件
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `pmhub-project`.`pmhub_project_file`;

CREATE TABLE `pmhub-project`.`pmhub_project_file` (
  `id`              VARCHAR(64)    NOT NULL COMMENT '文件ID',
  `original_name`   VARCHAR(255)   NOT NULL DEFAULT '' COMMENT '上传时的原始文件名（清洗后）',
  `biz_type`        VARCHAR(40)    NOT NULL DEFAULT 'other' COMMENT '业务类型：project/task/template/async_result',
  `project_id`      VARCHAR(64)    NOT NULL DEFAULT '' COMMENT '项目ID，权限锚点；个人异步产物可为空字符串',
  `task_id`         VARCHAR(64)    NULL COMMENT '任务ID',
  `biz_id`          VARCHAR(64)    NULL COMMENT '通用业务ID',
  `field_key`       VARCHAR(64)    NULL COMMENT '字段标识：deliverable/cover/result等',
  `category`        VARCHAR(32)    NOT NULL DEFAULT 'other' COMMENT '材料分类：apply_book/mid_report/final_report/other',
  `group_id`        VARCHAR(64)    NOT NULL COMMENT '文件族ID，同一逻辑文件的多个版本共享',
  `version_no`      INT            NOT NULL DEFAULT 1 COMMENT '文件族内版本号',
  `is_latest`       TINYINT(1)     NOT NULL DEFAULT 1 COMMENT '是否最新版本：1是 0历史',

  `file_name`       VARCHAR(255)   NOT NULL COMMENT '原始文件名',
  `stored_name`     VARCHAR(255)   NULL COMMENT '物理存储文件名',
  `storage_key`     VARCHAR(500)   NULL COMMENT '相对存储根目录的key',
  `path_name`       VARCHAR(500)   NULL COMMENT '服务器绝对路径，兼容旧下载工具',
  `file_url`        VARCHAR(500)   NOT NULL DEFAULT '' COMMENT '访问地址，新数据为下载接口地址',
  `file_size`       DECIMAL(12,2)  NULL COMMENT '兼容字段：KB大小；新逻辑使用size_bytes',
  `size_bytes`      BIGINT         NOT NULL DEFAULT 0 COMMENT '文件大小，单位字节',
  `content_type`    VARCHAR(128)   NULL COMMENT 'MIME类型',
  `extension`       VARCHAR(32)    NULL COMMENT '扩展名，不含点',
  `md5`             VARCHAR(64)    NULL COMMENT '文件摘要，一期仅记录',
  `audit_status`    TINYINT(1)     NOT NULL DEFAULT 0 COMMENT '审核状态：0未审核 1通过 2驳回',

  `uploader_id`     BIGINT         NULL COMMENT '上传人用户ID',
  `uploader_name`   VARCHAR(64)    NULL COMMENT '上传人姓名',
  `user_id`         BIGINT         NULL COMMENT '兼容旧字段：上传人ID',

  -- 旧版任务/模板执行器仍使用 type、pt_id，保留一个版本周期
  `type`            VARCHAR(20)    NOT NULL DEFAULT 'project' COMMENT '兼容字段：project/task/template',
  `pt_id`           VARCHAR(64)    NOT NULL DEFAULT '' COMMENT '兼容字段：项目ID或任务ID',

  `deleted`         TINYINT(1)     NOT NULL DEFAULT 0 COMMENT '逻辑删除：0否 1是',
  `deleted_time`    DATETIME       NULL COMMENT '删除时间',
  `created_by`      VARCHAR(64)    NULL COMMENT '创建人',
  `created_time`    DATETIME       NULL COMMENT '创建时间',
  `updated_by`      VARCHAR(64)    NULL COMMENT '更新人',
  `updated_time`    DATETIME       NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_project_latest` (`project_id`, `type`, `category`, `is_latest`, `deleted`),
  KEY `idx_group_version` (`group_id`, `version_no`),
  KEY `idx_task` (`task_id`),
  KEY `idx_biz` (`biz_type`, `biz_id`),
  KEY `idx_uploader` (`uploader_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='项目/任务通用文件表';

-- ---------------------------------------------------------------------
-- 工作流库：申报附件
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS `pmhub-workflow`.`pmhub_apply_file`;

CREATE TABLE `pmhub-workflow`.`pmhub_apply_file` (
  `id`              VARCHAR(64)    NOT NULL COMMENT '附件ID',
  `biz_type`        VARCHAR(40)    NOT NULL DEFAULT 'apply_attachment' COMMENT '业务类型',
  `apply_id`        VARCHAR(64)    NULL COMMENT '申报单ID；先传后绑时为空',
  `biz_id`          VARCHAR(64)    NULL COMMENT '通用业务ID，一期与apply_id一致',
  `field_key`       VARCHAR(64)    NULL COMMENT '附件字段标识',
  `category`        VARCHAR(32)    NULL COMMENT '附件分类',
  `group_id`        VARCHAR(64)    NOT NULL COMMENT '文件族ID',
  `version_no`      INT            NOT NULL DEFAULT 1 COMMENT '版本号',
  `is_latest`       TINYINT(1)     NOT NULL DEFAULT 1 COMMENT '是否最新：1是 0历史',

  `file_name`       VARCHAR(255)   NOT NULL COMMENT '原始文件名',
  `stored_name`     VARCHAR(255)   NULL COMMENT '物理存储文件名',
  `storage_key`     VARCHAR(500)   NULL COMMENT '相对存储根目录key',
  `path_name`       VARCHAR(500)   NULL COMMENT '服务器绝对路径',
  `url`             VARCHAR(500)   NOT NULL DEFAULT '' COMMENT '下载地址',
  `file_size`       BIGINT         NULL COMMENT '兼容字段：字节大小',
  `size_bytes`      BIGINT         NOT NULL DEFAULT 0 COMMENT '文件大小，单位字节',
  `content_type`    VARCHAR(128)   NULL COMMENT 'MIME类型',
  `extension`       VARCHAR(32)    NULL COMMENT '扩展名',
  `md5`             VARCHAR(64)    NULL COMMENT '文件摘要',

  `uploader_id`     BIGINT         NULL COMMENT '上传人ID',
  `uploader_name`   VARCHAR(64)    NULL COMMENT '上传人姓名',
  `bind_status`     TINYINT(1)     NOT NULL DEFAULT 0 COMMENT '绑定状态：0临时未绑定 1已绑定',

  `deleted`         TINYINT(1)     NOT NULL DEFAULT 0 COMMENT '逻辑删除：0否 1是',
  `deleted_time`    DATETIME       NULL COMMENT '删除时间',
  `created_by`      VARCHAR(64)    NULL COMMENT '创建人',
  `created_time`    DATETIME       NULL COMMENT '创建时间',
  `updated_by`      VARCHAR(64)    NULL COMMENT '更新人',
  `updated_time`    DATETIME       NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_apply` (`apply_id`, `deleted`),
  KEY `idx_group_version` (`group_id`, `version_no`),
  KEY `idx_uploader_status` (`uploader_id`, `bind_status`),
  KEY `idx_biz` (`biz_type`, `biz_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='申报通用附件表';

-- ---------------------------------------------------------------------
-- 清理说明：
-- 1. 以上 DROP 仅清理数据库记录；C:\data\uploadPath 下的历史物理文件需人工确认后删除。
-- 2. 若本机库已执行过早期版本脚本（版本列名为 version、缺少 original_name），执行：
--    ALTER TABLE `pmhub-project`.`pmhub_project_file`
--      ADD COLUMN `original_name` VARCHAR(255) NOT NULL DEFAULT '' COMMENT '上传时的原始文件名（清洗后）' AFTER `id`;
--    UPDATE `pmhub-project`.`pmhub_project_file` SET `original_name` = `file_name` WHERE `original_name` = '';
--    ALTER TABLE `pmhub-project`.`pmhub_project_file`
--      CHANGE COLUMN `version` `version_no` INT NOT NULL DEFAULT 1 COMMENT '文件族内版本号';
--    ALTER TABLE `pmhub-project`.`pmhub_project_file`
--      DROP INDEX `idx_group_version`,
--      ADD INDEX `idx_group_version` (`group_id`, `version_no`);
--    ALTER TABLE `pmhub-workflow`.`pmhub_apply_file`
--      CHANGE COLUMN `version` `version_no` INT NOT NULL DEFAULT 1 COMMENT '版本号';
-- 3. 可选清理项目上传动态：
--    DELETE FROM `pmhub-project`.`pmhub_project_log`
--    WHERE operate_type = 'uploadProjectFile';
-- ---------------------------------------------------------------------
