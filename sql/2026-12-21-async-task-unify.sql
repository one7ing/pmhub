-- =============================================================
-- 2026-12-21 异步任务统一模型（阶段 2）
-- 1) project: pmhub_async_task 收敛字段与去重索引
-- 2) workflow: pmhub_workflow_async_task 对齐统一模型
-- 3) system: 新建 sys_async_task
-- 说明：线上由 DBA/运维按顺序执行，本地开发库可用于联调；执行前请先备份三张表。
-- =============================================================

-- 1) project: pmhub_async_task 收敛字段与去重索引
ALTER TABLE `pmhub-project`.pmhub_async_task
  DROP INDEX uk_task_no,
  DROP COLUMN task_no,
  DROP INDEX idx_running_duplicate,
  DROP COLUMN param_hash,
  ADD COLUMN dedup_key VARCHAR(64) NULL COMMENT '运行中去重键，终态置 NULL' AFTER query_params,
  ADD UNIQUE KEY uk_dedup_key (dedup_key),
  ADD KEY idx_user_time (user_id, create_time);

-- 2) workflow: pmhub_workflow_async_task 对齐统一模型
ALTER TABLE `pmhub-workflow`.pmhub_workflow_async_task
  DROP COLUMN task_no,
  ADD COLUMN project_id VARCHAR(64) NULL COMMENT '关联项目ID' AFTER user_name,
  ADD COLUMN dedup_key VARCHAR(64) NULL COMMENT '运行中去重键，终态置 NULL' AFTER query_params,
  ADD COLUMN error_file_id VARCHAR(64) NULL COMMENT '错误报告文件ID' AFTER result_file_id,
  MODIFY COLUMN error_message VARCHAR(2000) NULL COMMENT '任务级失败原因',
  ADD COLUMN create_by VARCHAR(64) NULL COMMENT '创建人账号' AFTER deleted,
  ADD COLUMN update_by VARCHAR(64) NULL COMMENT '更新人账号' AFTER create_by,
  ADD UNIQUE KEY uk_dedup_key (dedup_key),
  ADD KEY idx_user_time (user_id, create_time);

-- 3) system: sys_async_task（结构同统一任务模型）
CREATE TABLE IF NOT EXISTS `pmhub-system`.sys_async_task (
  id VARCHAR(64) NOT NULL COMMENT '任务ID',
  user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  project_id VARCHAR(64) NULL COMMENT '关联项目ID',
  biz_type VARCHAR(64) NOT NULL COMMENT '业务类型',
  task_name VARCHAR(200) NOT NULL COMMENT '任务名称',
  status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/RUNNING/SUCCESS/PARTIAL/FAILED',
  total_count INT NOT NULL DEFAULT 0 COMMENT '总条数',
  success_count INT NOT NULL DEFAULT 0 COMMENT '成功条数',
  fail_count INT NOT NULL DEFAULT 0 COMMENT '失败条数',
  query_params TEXT NULL COMMENT '查询参数JSON',
  dedup_key VARCHAR(64) NULL COMMENT '运行中去重键，终态置 NULL',
  result_file_id VARCHAR(64) NULL COMMENT '结果文件ID（sys_file_record.id）',
  error_file_id VARCHAR(64) NULL COMMENT '错误报告文件ID（sys_file_record.id）',
  error_message VARCHAR(2000) NULL COMMENT '任务级失败原因',
  result_expire_time DATETIME NULL COMMENT '结果文件过期时间',
  download_time DATETIME NULL COMMENT '下载时间',
  destroy_time DATETIME NULL COMMENT '销毁时间',
  destroyed TINYINT NOT NULL DEFAULT 0 COMMENT '结果文件是否已销毁：0否 1是',
  start_time DATETIME NULL COMMENT '开始执行时间',
  finish_time DATETIME NULL COMMENT '完成时间',
  deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除：0否 1是',
  create_by VARCHAR(64) NULL COMMENT '创建人',
  create_time DATETIME NOT NULL COMMENT '创建时间',
  update_by VARCHAR(64) NULL COMMENT '更新人',
  update_time DATETIME NULL COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_dedup_key (dedup_key),
  KEY idx_user_time (user_id, create_time),
  KEY idx_expire_destroy (result_expire_time, destroyed)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统异步任务';

-- 历史数据说明：
-- 上线时若存在 PENDING/RUNNING 的旧任务，旧 task_no / param_hash 不保留；新 dedup_key 由运行中任务按新算法回填
-- （需要由发布脚本按业务参数单独计算，避免旧参数与 canonical 参数不一致导致误去重）；终态历史行保持 NULL。