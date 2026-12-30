# 审批落地补偿拆分・数据模型设计



* 日期：2026-12-24

* 状态：待评审

* 涉及库：`pmhub-workflow`（申报 / 审批服务）、`pmhub-project`（项目服务）

* 说明：示例中的 id 用 `A0001`、`D0001`、`T0001` 这类短编号方便阅读，实际库里仍是 UUID；金额单位为元。



***

## 1. 设计口径

把 “审批通过后的业务落地” 从申报单表里拆出来，申报服务和项目服务各自维护自己的表：



| 服务                    | 表                              | 职责                        | 类比     |
| --------------------- | ------------------------------ | ------------------------- | ------ |
| 申报服务 `pmhub-workflow` | `pmhub_apply`                  | 只存申报单业务数据、审批结果、页面展示       | 申报单本身  |
| 申报服务 `pmhub-workflow` | `pmhub_apply_landing_dispatch` | 审批通过后生成投递任务，保证把任务可靠送到项目服务 | 生产者发件箱 |
| 项目服务 `pmhub-project`  | `pmhub_project_landing_task`   | 接收任务后自己执行立项或预算累加，失败重试、转人工 | 消费者任务表 |

一句话：**申报服务保证送达，项目服务保证办成。**

所有跨表、跨服务的幂等和唯一约束统一使用 `apply_id`（申报单内部主键）；`apply_no` 只作为申报编号快照用于展示、搜索和人工排查，不参与幂等判断。

`pmhub_apply` 不再存 `project_sync_status / project_sync_retry / project_sync_next_time / project_sync_error`。

`pmhub_apply.project_id` 保留，但含义改成纯展示关联字段：项目申报立项成功后由项目服务回填，只用于申报记录展示，不参与补偿判断。预算申报仍然用 `biz_project_id` 关联目标项目，`project_id` 为空。



***

## 2. 表关系



```
pmhub-workflow 库

pmhub_apply（申报单）
  │ 1:1（只有终审动作是立项/预算累加的申报单才有）
  ▼
pmhub_apply_landing_dispatch（投递表）
  │ 内部接口投递，按 apply_id 幂等
  ▼
pmhub-project 库

pmhub_project_landing_task（落地任务表）
  ├─ CREATE_PROJECT            → pmhub_project（按 apply_id 幂等建项目）
  └─ UPDATE_PROJECT_BUDGET     → pmhub_project_budget_adjust + pmhub_project.budget
```



***

## 3. 改造表：`pmhub_apply`（申报单）

**库**：`pmhub-workflow`

**变更**：



* 删除 `project_sync_status`

* 删除 `project_sync_retry`

* 删除 `project_sync_next_time`

* 删除 `project_sync_error`

* 保留 `project_id`：只做项目申报立项成功后的展示关联，不表达落地执行状态

* 保留 `biz_project_id / biz_project_name`：预算申报关联的目标项目

改造后与落地相关的字段只剩：



| 字段                 | 类型           | 说明                                           |
| ------------------ | ------------ | -------------------------------------------- |
| `type_code`        | varchar(32)  | 审批类型编码                                       |
| `status`           | varchar(24)  | 审批状态：`DRAFT / PENDING / APPROVED / REJECTED` |
| `project_id`       | varchar(64)  | 项目申报立项成功后的项目 id，仅展示关联                        |
| `biz_project_id`   | varchar(64)  | 预算申报关联的项目 id                                 |
| `biz_project_name` | varchar(200) | 关联项目名称快照                                     |
| `finished_time`    | datetime     | 终审完成时间                                       |

### 示例数据



| id    | apply\_no      | type\_code     | title       | status   | project\_id | biz\_project\_id | biz\_project\_name | finished\_time      |
| ----- | -------------- | -------------- | ----------- | -------- | ----------- | ---------------- | ------------------ | ------------------- |
| A0002 | SB202612240002 | PROJECT\_APPLY | 校园二手书平台     | APPROVED | P0002       | NULL             | NULL               | 2026-12-24 09:30:00 |
| A0003 | SB202612240003 | BUDGET\_APPLY  | 智慧校园平台追加预算  | APPROVED | NULL        | P0001            | 智慧校园平台             | 2026-12-24 10:00:00 |
| A0004 | SB202612240004 | BUDGET\_APPLY  | 旧校区改造项目追加预算 | APPROVED | NULL        | P0003            | 旧校区改造项目            | 2026-12-24 10:05:00 |
| A0005 | SB202612240005 | PROJECT\_APPLY | 智能问答知识库     | APPROVED | NULL        | NULL             | NULL               | 2026-12-24 10:10:00 |

说明：



* `A0002` 已经立项成功，所以 `project_id = P0002`

* `A0003` 预算落地还在重试，预算任务本身不会回填 `project_id`

* `A0004` 关联的项目 `P0003` 已不存在，后面会进入人工处理

* `A0005` 项目服务当时不可用，任务还没送到，`project_id` 自然为空



***

## 4. 新增表：`pmhub_apply_landing_dispatch`（投递表）

**库**：`pmhub-workflow`

**作用**：审批通过时在同一个审批事务里写一条投递记录，事务提交后异步投递给项目服务。申报服务只负责把任务送到，不关心项目服务后面建没建成。

### 字段设计



| 字段               | 类型           | 可空 | 默认   | 说明                                              |
| ---------------- | ------------ | -- | ---- | ----------------------------------------------- |
| `id`             | varchar(64)  | 否  | -    | 主键                                              |
| `apply_id`       | varchar(64)  | 否  | -    | 申报单 id，唯一，一张申报单只投递一次终审动作                        |
| `apply_no`       | varchar(32)  | 否  | -    | 申报单号快照                                          |
| `type_code`      | varchar(32)  | 否  | -    | 审批类型编码快照                                        |
| `title`          | varchar(200) | 否  | -    | 申报标题快照，方便排查                                     |
| `post_action`    | varchar(32)  | 否  | -    | 终审动作：`CREATE_PROJECT` / `UPDATE_PROJECT_BUDGET` |
| `payload_json`   | json         | 否  | -    | 落地所需业务数据快照，见下方示例                                |
| `status`         | tinyint      | 否  | 0    | `0` 待投递，`1` 项目服务已接收，`2` 投递失败待人工                 |
| `retry_count`    | int          | 否  | 0    | 投递重试次数                                          |
| `next_time`      | datetime     | 是  | NULL | 下次投递时间                                          |
| `last_error`     | varchar(500) | 是  | NULL | 最后一次投递失败原因                                      |
| `created_time`   | datetime     | 否  | -    | 创建时间                                            |
| `updated_time`   | datetime     | 否  | -    | 更新时间                                            |
| `delivered_time` | datetime     | 是  | NULL | 项目服务确认接收时间                                      |

**索引**：



* `PRIMARY KEY (id)`

* `UNIQUE KEY uk_apply_id (apply_id)`：一张申报单只生成一条投递记录

* `KEY idx_status_next (status, next_time)`：投递 Job 扫描待投递记录

### 示例数据



| id    | apply\_id | apply\_no      | type\_code     | title       | post\_action            | status | retry\_count | next\_time          | last\_error                | delivered\_time     |
| ----- | --------- | -------------- | -------------- | ----------- | ----------------------- | ------ | ------------ | ------------------- | -------------------------- | ------------------- |
| D0002 | A0002     | SB202612240002 | PROJECT\_APPLY | 校园二手书平台     | CREATE\_PROJECT         | 1 已接收  | 0            | NULL                | NULL                       | 2026-12-24 09:30:01 |
| D0003 | A0003     | SB202612240003 | BUDGET\_APPLY  | 智慧校园平台追加预算  | UPDATE\_PROJECT\_BUDGET | 1 已接收  | 0            | NULL                | NULL                       | 2026-12-24 10:00:01 |
| D0004 | A0004     | SB202612240004 | BUDGET\_APPLY  | 旧校区改造项目追加预算 | UPDATE\_PROJECT\_BUDGET | 1 已接收  | 0            | NULL                | NULL                       | 2026-12-24 10:05:01 |
| D0005 | A0005     | SB202612240005 | PROJECT\_APPLY | 智能问答知识库     | CREATE\_PROJECT         | 0 待投递  | 2            | 2026-12-24 10:12:15 | 调用项目服务超时：connect timed out | NULL                |

说明：



* `D0002 / D0003 / D0004` 项目服务已经接收，后面成败都和投递表无关

* `D0005` 项目服务当时不可用，申报服务还在重试投递；此时项目服务表里还没有 `A0005` 的任务记录

### `payload_json` 示例

项目立项（`D0002`）：



```
{
  "applyId": "A0002",
  "applyNo": "SB202612240002",
  "typeCode": "PROJECT_APPLY",
  "title": "校园二手书平台",
  "data": {
    "projectName": "校园二手书平台",
    "description": "校内二手教材流转平台",
    "leaderId": 1001,
    "leaderName": "张三",
    "collegeId": 101,
    "collegeName": "计算机学院",
    "budget": 20000.00,
    "beginTime": "2027-01-01",
    "endTime": "2027-06-30"
  }
}
```

预算累加（`D0003`）：



```
{
  "applyId": "A0003",
  "applyNo": "SB202612240003",
  "typeCode": "BUDGET_APPLY",
  "title": "智慧校园平台追加预算",
  "data": {
    "projectId": "P0001",
    "projectName": "智慧校园平台",
    "amount": 50000.00,
    "adjustMode": "ADD"
  }
}
```

说明：`payload_json` 是审批通过时的业务快照。后面审批类型配置被修改、项目名称变化，都不影响已经审批通过的单据按当时数据落地。



***

## 5. 新增表：`pmhub_project_landing_task`（落地任务表）

**库**：`pmhub-project`

**作用**：项目服务自己的任务队列和执行记录。项目服务收到投递后按 `apply_id` 幂等写入，然后自己扫描任务、自己执行立项或预算累加、自己重试、自己转人工。

### 字段设计



| 字段              | 类型           | 可空 | 默认   | 说明                                         |
| --------------- | ------------ | -- | ---- | ------------------------------------------ |
| `id`            | varchar(64)  | 否  | -    | 主键                                         |
| `apply_id`      | varchar(64)  | 否  | -    | 申报单 id，唯一，重复投递只保留一条任务                      |
| `apply_no`      | varchar(32)  | 否  | -    | 申报单号快照                                     |
| `type_code`     | varchar(32)  | 否  | -    | 审批类型编码快照                                   |
| `title`         | varchar(200) | 否  | -    | 申报标题快照                                     |
| `post_action`   | varchar(32)  | 否  | -    | `CREATE_PROJECT` / `UPDATE_PROJECT_BUDGET` |
| `payload_json`  | json         | 否  | -    | 申报服务投递过来的业务快照                              |
| `status`        | tinyint      | 否  | 0    | `0` 待处理（含自动重试中），`1` 成功，`2` 失败转人工           |
| `retry_count`   | int          | 否  | 0    | 已失败次数                                      |
| `next_time`     | datetime     | 是  | NULL | 下次可执行时间，同时兼作抢占时间                           |
| `last_error`    | varchar(500) | 是  | NULL | 最后失败原因                                     |
| `project_id`    | varchar(64)  | 是  | NULL | 立项成功后的新项目 id；预算任务可记目标项目 id                 |
| `created_time`  | datetime     | 否  | -    | 任务创建时间                                     |
| `updated_time`  | datetime     | 否  | -    | 更新时间                                       |
| `finished_time` | datetime     | 是  | NULL | 进入终态的时间（成功或转人工）                            |

**索引**：



* `PRIMARY KEY (id)`

* `UNIQUE KEY uk_apply_id (apply_id)`：投递重试不会生成重复任务

* `KEY idx_status_next (status, next_time)`：项目服务 Job 扫描待处理任务

* `KEY idx_apply_no (apply_no)`：排查问题时按申报单号查

### 示例数据



| id    | apply\_id | apply\_no      | type\_code     | title       | post\_action            | status  | retry\_count | next\_time          | last\_error    | project\_id | finished\_time      |
| ----- | --------- | -------------- | -------------- | ----------- | ----------------------- | ------- | ------------ | ------------------- | -------------- | ----------- | ------------------- |
| T0002 | A0002     | SB202612240002 | PROJECT\_APPLY | 校园二手书平台     | CREATE\_PROJECT         | 1 成功    | 0            | NULL                | NULL           | P0002       | 2026-12-24 09:30:02 |
| T0003 | A0003     | SB202612240003 | BUDGET\_APPLY  | 智慧校园平台追加预算  | UPDATE\_PROJECT\_BUDGET | 0 待处理   | 1            | 2026-12-24 10:01:02 | 预算累加失败：连接项目库超时 | P0001       | NULL                |
| T0004 | A0004     | SB202612240004 | BUDGET\_APPLY  | 旧校区改造项目追加预算 | UPDATE\_PROJECT\_BUDGET | 2 失败转人工 | 8            | NULL                | 关联项目不存在或已删除    | P0003       | 2026-12-24 11:05:00 |

说明：



* `T0002` 第一次执行就成功，项目 `P0002` 已建出来，同时触发回填 `pmhub_apply.project_id`

* `T0003` 第一次执行失败，`retry_count = 1`，计划 1 分钟后重试；`next_time` 未到期前 Job 不会重复捞它

* `T0004` 连续失败 8 次，状态转 `2`，`next_time` 置空，Job 不再处理，等人工在落地补偿页面点重试



***

## 6. 同一批数据串起来的流转示例

以预算申报 `A0003`（智慧校园平台追加 50000）为例：



```
1. 终审通过（2026-12-24 10:00:00）
   pmhub_apply：
     A0003 status = APPROVED，biz_project_id = P0001

   同一个事务写投递表：
     D0003 status = 0 待投递，post_action = UPDATE_PROJECT_BUDGET
     payload_json 记录 projectId = P0001，amount = 50000.00

2. 提交后异步投递（10:00:01）
   调用项目服务 POST /project/inner/landing/submit
   项目服务按 apply_id = A0003 插入任务：
     T0003 status = 0 待处理
   返回“已接收”
   申报服务更新：
     D0003 status = 1，delivered_time = 10:00:01
   申报服务到此结束，不再关心后面结果

3. 项目服务 Job 第一次执行（10:00:02）
   抢占 T0003 → 调用项目服务内部预算累加逻辑
   失败：连接项目库超时
   更新 T0003：
     status 仍为 0
     retry_count = 1
     next_time = 10:01:02
     last_error = 预算累加失败：连接项目库超时

4. 10:01:02 后再执行
   成功：
     pmhub_project P0001.budget 100000 → 150000
     pmhub_project_budget_adjust 新增一条 apply_id = A0003 的记录
     T0003 status = 1，finished_time = 10:01:03，last_error 清空
```

再看看没送到的情况 `A0005`：



```
1. 终审通过，写 D0005 status = 0，payload 为“智能问答知识库”立项数据
2. 投递项目服务失败：connect timed out
   D0005 retry_count + 1，next_time = 下次重试时间
3. 此时 pmhub_project_landing_task 里没有 A0005 的记录
4. 项目服务恢复后，申报服务重试投递成功：
   D0005 status = 1
   项目服务插入 T0005 status = 0
5. 后续由项目服务自己执行立项，申报服务不再参与
```



***

## 7. 关键约束汇总



| 约束                                          | 作用                                                    |
| ------------------------------------------- | ----------------------------------------------------- |
| `pmhub_apply_landing_dispatch.apply_id` 唯一  | 一张申报单只生成一条投递记录，重试投递不会重复写                              |
| `pmhub_project_landing_task.apply_id` 唯一    | 申报服务重复投递时，项目服务返回已有任务，不重复建任务                           |
| `pmhub_project.apply_id` 唯一（允许 NULL）      | 立项重复执行不会重复建项目；手工项目 `apply_id` 为空，不受影响               |
| `pmhub_project_budget_adjust.apply_id` 唯一   | 预算重复执行不会重复累加                                          |
| 投递表条件更新 `status = 0`                        | 多实例时只有一个实例抢到投递                                        |
| 任务表条件更新 `status = 0 AND next_time <= now()` | 多实例时只有一个实例抢到执行；抢到后把 `next_time` 推到 5 分钟后，实例挂了可由别的实例接手 |



***

## 8. 建表 DDL 草案（仅设计，不执行）

### 8.1 `pmhub_apply_landing_dispatch`（pmhub-workflow）



```
create table pmhub_apply_landing_dispatch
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
```

### 8.2 `pmhub_project_landing_task`（pmhub-project）



```
create table pmhub_project_landing_task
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
```

### 8.3 `pmhub_project` 补 `apply_id`（pmhub-project）

```
alter table pmhub_project
    add column apply_id varchar(64) default null comment '来源申报单 id，手工项目为空' after apply_no,
    add unique key uk_apply_id (apply_id);
```

说明：`apply_no` 保留用于展示来源申报编号，可改为普通索引；立项幂等统一按 `apply_id` 查询和判断。

### 8.4 `pmhub_apply` 清理字段（后续实施时执行）



```
alter table pmhub_apply
    drop column project_sync_status,
    drop column project_sync_retry,
    drop column project_sync_next_time,
    drop column project_sync_error;
```
---

## 9. 实际执行结果（2026-12-24）

- 第 8 节 DDL 已在本地库执行：`pmhub_apply_landing_dispatch`、`pmhub_project_landing_task` 已建表，`pmhub_project.apply_id` 与 `uk_apply_id` 已添加并回填 14 条历史项目。
- `pmhub_apply` 四个 `project_sync_*` 字段已备份后删除，备份表 `pmhub_apply_bak_20261224` 保留 37 行。
- 历史 16 条已审批且需要落地的申报单已迁移到新投递/任务链路并全部成功；详细数据与验证记录见 `docs/landing-task-redesign-task-list.md`。
