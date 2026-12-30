-- =====================================================================
-- PMHub 异步导入导出任务 - 项目业务库
-- 日期：2026-12-16
-- 说明：任务数据跟随业务服务存放在 pmhub-project；前端任务中心统一交互。
--       结果文件保留 24 小时；用户下载成功后由应用立即删除物理文件和结果记录。
-- =====================================================================

CREATE TABLE IF NOT EXISTS `pmhub-project`.`pmhub_async_task` (
  `id`                    VARCHAR(64)    NOT NULL COMMENT '任务ID',
  `task_no`               VARCHAR(40)    NOT NULL COMMENT '任务编号',
  `user_id`               BIGINT         NOT NULL COMMENT '创建人用户ID',
  `project_id`            VARCHAR(64)    NULL COMMENT '关联项目ID；跨项目导出时为空',
  `biz_type`              VARCHAR(50)    NOT NULL COMMENT '业务类型：TASK_IMPORT/TASK_EXPORT等',
  `task_name`             VARCHAR(200)   NOT NULL COMMENT '任务名称',
  `status`                VARCHAR(20)    NOT NULL DEFAULT 'PENDING' COMMENT '状态：PENDING/RUNNING/SUCCESS/PARTIAL/FAILED',
  `total_count`           INT            NOT NULL DEFAULT 0 COMMENT '总条数',
  `success_count`         INT            NOT NULL DEFAULT 0 COMMENT '成功条数',
  `fail_count`            INT            NOT NULL DEFAULT 0 COMMENT '失败条数',
  `query_params`          TEXT           NULL COMMENT '创建任务时的查询参数JSON，执行时重新校验权限',
  `param_hash`            VARCHAR(64)    NULL COMMENT '运行中重复任务的参数指纹',
  `result_file_id`        VARCHAR(64)    NULL COMMENT '结果文件ID，关联pmhub_project_file.id',
  `error_file_id`         VARCHAR(64)    NULL COMMENT '错误报告文件ID，关联pmhub_project_file.id',
  `error_message`         VARCHAR(2000)  NULL COMMENT '任务级失败原因',
  `result_expire_time`    DATETIME       NULL COMMENT '结果文件过期时间，默认完成后24小时',
  `download_time`         DATETIME       NULL COMMENT '用户最近一次下载结果文件时间',
  `destroy_time`          DATETIME       NULL COMMENT '结果文件销毁时间',
  `destroyed`             TINYINT(1)     NOT NULL DEFAULT 0 COMMENT '结果文件是否已销毁：0否 1是',
  `start_time`            DATETIME       NULL COMMENT '开始执行时间',
  `finish_time`           DATETIME       NULL COMMENT '完成时间',
  `deleted`               TINYINT(1)     NOT NULL DEFAULT 0 COMMENT '逻辑删除：0否 1是',
  `create_by`             VARCHAR(64)    NULL COMMENT '创建人',
  `create_time`           DATETIME       NULL COMMENT '创建时间',
  `update_by`             VARCHAR(64)    NULL COMMENT '更新人',
  `update_time`           DATETIME       NULL COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_task_no` (`task_no`),
  KEY `idx_user_status` (`user_id`, `status`, `deleted`),
  KEY `idx_running_duplicate` (`user_id`, `biz_type`, `param_hash`, `status`, `deleted`),
  KEY `idx_project_biz` (`project_id`, `biz_type`, `deleted`),
  KEY `idx_status_start` (`status`, `start_time`),
  KEY `idx_expire_destroy` (`result_expire_time`, `destroyed`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='异步导入导出任务表';
