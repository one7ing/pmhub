-- 落地补偿拆分阶段 0：历史项目 apply_id 回填
-- 本地两个库在同一 MySQL 实例，按 apply_no 关联回填

update `pmhub-project`.pmhub_project p
join `pmhub-workflow`.pmhub_apply a on a.apply_no = p.apply_no
set p.apply_id = a.id
where p.apply_id is null
  and p.apply_no is not null
  and p.apply_no <> '';
