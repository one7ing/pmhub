-- 落地补偿拆分阶段 4：历史已审批通过且需要落地的申报单迁入新投递链路
-- 幂等：按 apply_id 判断，已有投递记录不重复插入
-- 说明：只生成投递记录，由申报服务投递 Job 送到项目服务；项目服务按 apply_id 幂等执行，
--       历史已立项/已调整预算的单据会自动判定成功，未落地的会正常补落地。

insert into `pmhub-workflow`.pmhub_apply_landing_dispatch
(id, apply_id, apply_no, type_code, title, post_action, payload_json,
 status, retry_count, next_time, last_error, created_time, updated_time, delivered_time)
select md5(concat('legacy-landing-', a.id)) as id,
       a.id as apply_id,
       a.apply_no,
       a.type_code,
       coalesce(nullif(a.project_name, ''), nullif(a.biz_project_name, ''), a.apply_no) as title,
       f.post_action,
       json_object(
           'applyId', a.id,
           'applyNo', a.apply_no,
           'typeCode', a.type_code,
           'title', coalesce(nullif(a.project_name, ''), nullif(a.biz_project_name, ''), a.apply_no),
           'data',
           case f.post_action
               when 'CREATE_PROJECT' then json_object(
                   'projectName', a.project_name,
                   'description', a.description,
                   'leaderId', a.leader_id,
                   'leaderName', a.leader_name,
                   'collegeId', a.college_id,
                   'collegeName', a.college_name,
                   'budget', a.budget,
                   'beginTime', date_format(a.begin_time, '%Y-%m-%d %H:%i:%s'),
                   'endTime', date_format(a.end_time, '%Y-%m-%d %H:%i:%s')
               )
               when 'UPDATE_PROJECT_BUDGET' then json_object(
                   'projectId', coalesce(nullif(json_unquote(json_extract(a.form_data, '$.projectId')), 'null'), a.biz_project_id),
                   'projectName', a.biz_project_name,
                   'amount', cast(json_unquote(json_extract(a.form_data, '$.amount')) as decimal(18, 2)),
                   'adjustMode', coalesce(nullif(json_unquote(json_extract(f.post_config, '$.budgetMode')), 'null'), 'ADD'),
                   'createdBy', coalesce(nullif(a.created_by, ''), 'workflow')
               )
               else json_object()
           end
       ) as payload_json,
       0 as status,
       0 as retry_count,
       null as next_time,
       null as last_error,
       now() as created_time,
       now() as updated_time,
       null as delivered_time
from `pmhub-workflow`.pmhub_apply a
inner join `pmhub-workflow`.pmhub_approval_flow f
    on f.flow_key = a.type_code
where a.status = 'APPROVED'
  and f.post_action in ('CREATE_PROJECT', 'UPDATE_PROJECT_BUDGET')
  and not exists (
      select 1 from `pmhub-workflow`.pmhub_apply_landing_dispatch d
      where d.apply_id = a.id
  );