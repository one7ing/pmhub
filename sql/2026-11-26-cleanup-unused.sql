-- PmHub 二开清理：移除未使用的中间件与历史功能遗留表
-- 执行时间：2026-11-26
-- 影响：3 个业务库，共删除 56 张空表/无引用表，保留 44 张在用表
-- 前置：代码侧已删除 Seata / RocketMQ / Flowable / OAuth2 / 旧审批流相关类与依赖

SET FOREIGN_KEY_CHECKS = 0;

-- ============ pmhub-workflow：Flowable 引擎表（43 张，已无 Java 引用） ============
DROP TABLE IF EXISTS pmhub-workflow.act_evt_log;
DROP TABLE IF EXISTS pmhub-workflow.act_ge_bytearray;
DROP TABLE IF EXISTS pmhub-workflow.act_ge_property;
DROP TABLE IF EXISTS pmhub-workflow.act_hi_actinst;
DROP TABLE IF EXISTS pmhub-workflow.act_hi_attachment;
DROP TABLE IF EXISTS pmhub-workflow.act_hi_comment;
DROP TABLE IF EXISTS pmhub-workflow.act_hi_detail;
DROP TABLE IF EXISTS pmhub-workflow.act_hi_entitylink;
DROP TABLE IF EXISTS pmhub-workflow.act_hi_identitylink;
DROP TABLE IF EXISTS pmhub-workflow.act_hi_procinst;
DROP TABLE IF EXISTS pmhub-workflow.act_hi_taskinst;
DROP TABLE IF EXISTS pmhub-workflow.act_hi_tsk_log;
DROP TABLE IF EXISTS pmhub-workflow.act_hi_varinst;
DROP TABLE IF EXISTS pmhub-workflow.act_id_bytearray;
DROP TABLE IF EXISTS pmhub-workflow.act_id_priv;
DROP TABLE IF EXISTS pmhub-workflow.act_id_priv_mapping;
DROP TABLE IF EXISTS pmhub-workflow.act_id_property;
DROP TABLE IF EXISTS pmhub-workflow.act_id_token;
DROP TABLE IF EXISTS pmhub-workflow.act_procdef_info;
DROP TABLE IF EXISTS pmhub-workflow.act_re_deployment;
DROP TABLE IF EXISTS pmhub-workflow.act_re_model;
DROP TABLE IF EXISTS pmhub-workflow.act_re_procdef;
DROP TABLE IF EXISTS pmhub-workflow.act_ru_actinst;
DROP TABLE IF EXISTS pmhub-workflow.act_ru_deadletter_job;
DROP TABLE IF EXISTS pmhub-workflow.act_ru_entitylink;
DROP TABLE IF EXISTS pmhub-workflow.act_ru_event_subscr;
DROP TABLE IF EXISTS pmhub-workflow.act_ru_execution;
DROP TABLE IF EXISTS pmhub-workflow.act_ru_external_job;
DROP TABLE IF EXISTS pmhub-workflow.act_ru_history_job;
DROP TABLE IF EXISTS pmhub-workflow.act_ru_identitylink;
DROP TABLE IF EXISTS pmhub-workflow.act_ru_job;
DROP TABLE IF EXISTS pmhub-workflow.act_ru_suspended_job;
DROP TABLE IF EXISTS pmhub-workflow.act_ru_task;
DROP TABLE IF EXISTS pmhub-workflow.act_ru_timer_job;
DROP TABLE IF EXISTS pmhub-workflow.act_ru_variable;
DROP TABLE IF EXISTS pmhub-workflow.flw_channel_definition;
DROP TABLE IF EXISTS pmhub-workflow.flw_ev_databasechangelog;
DROP TABLE IF EXISTS pmhub-workflow.flw_ev_databasechangeloglock;
DROP TABLE IF EXISTS pmhub-workflow.flw_event_definition;
DROP TABLE IF EXISTS pmhub-workflow.flw_event_deployment;
DROP TABLE IF EXISTS pmhub-workflow.flw_event_resource;
DROP TABLE IF EXISTS pmhub-workflow.flw_ru_batch;
DROP TABLE IF EXISTS pmhub-workflow.flw_ru_batch_part;

-- ============ pmhub-workflow：旧审批流 / 物料 / 消息表（8 张） ============
DROP TABLE IF EXISTS pmhub-workflow.pmhub_wf_approval_set;
DROP TABLE IF EXISTS pmhub-workflow.pmhub_wf_category;
DROP TABLE IF EXISTS pmhub-workflow.pmhub_wf_copy;
DROP TABLE IF EXISTS pmhub-workflow.pmhub_wf_deploy_form;
DROP TABLE IF EXISTS pmhub-workflow.pmhub_wf_form;
DROP TABLE IF EXISTS pmhub-workflow.pmhub_wf_model_deploy;
DROP TABLE IF EXISTS pmhub-workflow.pmhub_materials_scrapped_process;
DROP TABLE IF EXISTS pmhub-workflow.pmhub_task_message_deal;

-- ============ pmhub-system：定时任务 / OAuth2（4 张） ============
DROP TABLE IF EXISTS pmhub-system.sys_job;
DROP TABLE IF EXISTS pmhub-system.sys_job_log;
DROP TABLE IF EXISTS pmhub-system.pmhub_oauth2_client;
DROP TABLE IF EXISTS pmhub-system.pmhub_oauth2_agree;

-- 定时任务相关字典项
DELETE FROM pmhub-system.sys_dict_data WHERE dict_type IN ('sys_job_status', 'sys_job_group');
DELETE FROM pmhub-system.sys_dict_type WHERE dict_type IN ('sys_job_status', 'sys_job_group');

-- ============ pmhub-project：Flowable 任务审批关联（1 张） ============
DROP TABLE IF EXISTS pmhub-project.pmhub_project_task_process;

SET FOREIGN_KEY_CHECKS = 1;
