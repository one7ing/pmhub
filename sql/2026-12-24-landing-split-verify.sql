-- 落地补偿拆分阶段 0：校验
select 'dispatch_table' as item, count(*) as pass_flag
from information_schema.tables
where table_schema = 'pmhub-workflow' and table_name = 'pmhub_apply_landing_dispatch'
union all
select 'task_table', count(*)
from information_schema.tables
where table_schema = 'pmhub-project' and table_name = 'pmhub_project_landing_task'
union all
select 'project_apply_id_column', count(*)
from information_schema.columns
where table_schema = 'pmhub-project' and table_name = 'pmhub_project' and column_name = 'apply_id'
union all
select 'project_apply_id_unique', count(*)
from information_schema.statistics
where table_schema = 'pmhub-project' and table_name = 'pmhub_project' and index_name = 'uk_apply_id' and non_unique = 0;

select 'apply_backup_rows' as item, count(*) as cnt from `pmhub-workflow`.pmhub_apply_bak_20261224
union all
select 'apply_now_rows', count(*) from `pmhub-workflow`.pmhub_apply
union all
select 'project_backup_rows', count(*) from `pmhub-project`.pmhub_project_bak_20261224
union all
select 'project_now_rows', count(*) from `pmhub-project`.pmhub_project
union all
select 'project_apply_id_filled', count(*) from `pmhub-project`.pmhub_project where apply_id is not null;
