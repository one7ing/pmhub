-- 2026-12-21 业务文件登记文件中心旁路状态
-- 适用库：pmhub-project、pmhub-workflow（库名含连字符，必须用反引号）
-- 说明：新增 4 列 + 1 个重试扫描索引；存量记录此前均为同步登记，迁移时直接标记为已登记（1），
--       避免上线后定时任务把历史文件全部重扫一遍。

ALTER TABLE `pmhub-project`.`pmhub_project_file`
  ADD COLUMN register_status TINYINT NOT NULL DEFAULT 0 COMMENT '文件中心登记状态：0待登记 1成功 2失败',
  ADD COLUMN register_retry_count INT NOT NULL DEFAULT 0 COMMENT '登记自动重试次数',
  ADD COLUMN register_error VARCHAR(500) NULL COMMENT '最近一次登记失败原因',
  ADD COLUMN registered_time DATETIME NULL COMMENT '最近一次登记尝试时间',
  ADD KEY idx_register_status (register_status, register_retry_count);

UPDATE `pmhub-project`.`pmhub_project_file`
   SET register_status = 1, registered_time = NOW()
 WHERE register_status = 0;

ALTER TABLE `pmhub-workflow`.`pmhub_apply_file`
  ADD COLUMN register_status TINYINT NOT NULL DEFAULT 0 COMMENT '文件中心登记状态：0待登记 1成功 2失败',
  ADD COLUMN register_retry_count INT NOT NULL DEFAULT 0 COMMENT '登记自动重试次数',
  ADD COLUMN register_error VARCHAR(500) NULL COMMENT '最近一次登记失败原因',
  ADD COLUMN registered_time DATETIME NULL COMMENT '最近一次登记尝试时间',
  ADD KEY idx_register_status (register_status, register_retry_count);

UPDATE `pmhub-workflow`.`pmhub_apply_file`
   SET register_status = 1, registered_time = NOW()
 WHERE register_status = 0;