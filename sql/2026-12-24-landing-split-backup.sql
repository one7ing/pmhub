-- 落地补偿拆分阶段 0：备份申报单和项目表
-- 执行顺序：backup -> schema -> backfill -> verify

create table if not exists `pmhub-workflow`.pmhub_apply_bak_20261224 as select * from `pmhub-workflow`.pmhub_apply;
create table if not exists `pmhub-project`.pmhub_project_bak_20261224 as select * from `pmhub-project`.pmhub_project;
create table if not exists `pmhub-project`.pmhub_project_budget_adjust_bak_20261224 as select * from `pmhub-project`.pmhub_project_budget_adjust;
