-- 落地补偿拆分阶段 4：删除 pmhub_apply 旧落地补偿字段
-- 执行前置条件：历史已审批通过且需落地单据已迁入 pmhub_apply_landing_dispatch，并全部投递/落地成功
-- 备份表：pmhub_apply_bak_20261224（行数应与当前表一致）
alter table `pmhub-workflow`.pmhub_apply
    drop column project_sync_status,
    drop column project_sync_retry,
    drop column project_sync_next_time,
    drop column project_sync_error;