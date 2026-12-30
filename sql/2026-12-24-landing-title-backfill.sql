-- 回填预算申报历史投递/任务记录中为空的标题，只修展示字段，不影响状态与幂等
update `pmhub-workflow`.pmhub_apply_landing_dispatch d
join `pmhub-workflow`.pmhub_apply a on a.id = d.apply_id
set d.title = coalesce(nullif(a.title, ''), nullif(a.project_name, ''), nullif(a.biz_project_name, ''), d.title)
where d.title is null or d.title = '';

update `pmhub-project`.pmhub_project_landing_task t
join `pmhub-workflow`.pmhub_apply a on a.id = t.apply_id
set t.title = coalesce(nullif(a.title, ''), nullif(a.project_name, ''), nullif(a.biz_project_name, ''), t.title)
where t.title is null or t.title = '';