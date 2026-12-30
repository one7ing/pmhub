-- 落地补偿拆分阶段 0：新表和项目表 apply_id 唯一索引
-- 仅建表/加字段，不删除旧 project_sync_* 字段

create table if not exists `pmhub-workflow`.pmhub_apply_landing_dispatch
(
    id             varchar(64)  not null comment '主键',
    apply_id       varchar(64)  not null comment '申报单 id',
    apply_no       varchar(32)  not null comment '申报单号快照',
    type_code      varchar(32)  not null comment '审批类型编码快照',
    title          varchar(200) not null comment '申报标题快照',
    post_action    varchar(32)  not null comment '终审动作：CREATE_PROJECT/UPDATE_PROJECT_BUDGET',
    payload_json   json         not null comment '落地业务数据快照',
    status         tinyint      not null default 0 comment '0待投递 1已接收 2投递失败待人工',
    retry_count    int          not null default 0 comment '投递重试次数',
    next_time      datetime              default null comment '下次投递时间',
    last_error     varchar(500)          default null comment '最后一次投递失败原因',
    created_time   datetime     not null comment '创建时间',
    updated_time   datetime     not null comment '更新时间',
    delivered_time datetime              default null comment '项目服务确认接收时间',
    primary key (id),
    unique key uk_apply_id (apply_id),
    key idx_status_next (status, next_time)
) engine = InnoDB default charset = utf8mb4 comment = '申报审批通过后落地任务投递表';

create table if not exists `pmhub-project`.pmhub_project_landing_task
(
    id            varchar(64)  not null comment '主键',
    apply_id      varchar(64)  not null comment '申报单 id',
    apply_no      varchar(32)  not null comment '申报单号快照',
    type_code     varchar(32)  not null comment '审批类型编码快照',
    title         varchar(200) not null comment '申报标题快照',
    post_action   varchar(32)  not null comment 'CREATE_PROJECT/UPDATE_PROJECT_BUDGET',
    payload_json  json         not null comment '落地业务数据快照',
    status        tinyint      not null default 0 comment '0待处理 1成功 2失败转人工',
    retry_count   int          not null default 0 comment '已失败次数',
    next_time     datetime              default null comment '下次可执行时间/抢占时间',
    last_error    varchar(500)          default null comment '最后失败原因',
    project_id    varchar(64)           default null comment '立项结果项目id或预算目标项目id',
    created_time  datetime     not null comment '创建时间',
    updated_time  datetime     not null comment '更新时间',
    finished_time datetime              default null comment '进入终态时间',
    primary key (id),
    unique key uk_apply_id (apply_id),
    key idx_status_next (status, next_time),
    key idx_apply_no (apply_no)
) engine = InnoDB default charset = utf8mb4 comment = '项目服务审批落地任务表';

alter table `pmhub-project`.pmhub_project
    add column apply_id varchar(64) default null comment '来源申报单 id，手工项目为空' after apply_no,
    add unique key uk_apply_id (apply_id);
