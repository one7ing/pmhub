# 审批落地补偿拆分・前后端设计方案

- 日期：2026-12-24
- 状态：待评审
- 关联文档：`docs/landing-task-data-model.md`
- 涉及服务：`pmhub-workflow`（申报/审批服务）、`pmhub-project`（项目服务）、`pmhub-web`（前端）

---

## 1. 目标与边界

把审批通过后的业务落地从申报单里彻底拆出来：

- 申报服务只负责申报、审批、可靠投递落地任务
- 项目服务负责接收任务、执行立项/预算累加、重试、转人工和落地任务页面
- `pmhub_apply` 不再存落地执行状态
- 所有幂等统一用 `apply_id`，`apply_no` 只做展示和排查
- 不引入 MQ，用数据库表完成可靠投递和任务执行

职责边界：

| 服务 | 负责 | 不负责 |
| --- | --- | --- |
| `pmhub-workflow` | 审批通过时生成投递记录、把任务送到项目服务、维护投递任务页 | 建项目、加预算、落地失败重试 |
| `pmhub-project` | 接收落地任务、业务落地、任务重试/转人工、维护落地任务页 | 审批推进、审批状态 |

---

## 2. 总体流程

```text
审批终审通过（pmhub-workflow 事务内）
  ├─ pmhub_apply.status = APPROVED
  └─ 写 pmhub_apply_landing_dispatch（status=0，动作和数据快照）
          │
          ▼ 事务提交后异步投递 / Job 兜底
POST /project/inner/landing/submit
          │
          ▼ 按 apply_id 幂等
pmhub_project_landing_task（status=0）
          │
          ▼ 项目服务 Job 抢占执行
  ├─ CREATE_PROJECT        → pmhub_project（apply_id 唯一）
  └─ UPDATE_PROJECT_BUDGET → pmhub_project_budget_adjust（apply_id 唯一）+ 更新项目预算
          │
          ▼
任务 status=1 成功；失败按退避重试，8 次后 status=2 转人工
```

两层重试：

| 层 | 负责方 | 重试什么 | 结束条件 |
| --- | --- | --- | --- |
| 投递层 | 申报服务 | 把任务送到项目服务 | 项目服务返回已接收 |
| 落地层 | 项目服务 | 真正建项目、累加预算 | 成功或转人工 |

---

## 3. 后端设计

### 3.1 申报服务 `pmhub-workflow`

#### 3.1.1 审批通过接入

修改 `ApplyApprovalService.finishApproved`：

1. 原来更新 `pmhub_apply.status = APPROVED` 的逻辑不变
2. 在同一个事务里调用 `applyLandingDispatchService.createForApproved(applyId)`
3. `createForApproved` 根据审批类型取 `post_action`：
   - `NONE`：不创建投递记录
   - `CREATE_PROJECT` / `UPDATE_PROJECT_BUDGET`：生成 `payload_json` 快照，插入投递表，`status = 0`
4. 事务提交后：
   - 调用 `applyLandingDispatchService.dispatchAsync(dispatchId)` 试探性投递一次
   - 原有审批通过通知逻辑保持不变

投递表创建和审批状态更新在同一个库事务里，避免“审批通过了，投递记录没写上”。

#### 3.1.2 新增投递服务

新增包：`com.laigeoffer.pmhub.workflow.apply.landing`

| 类 | 职责 |
| --- | --- |
| `domain/ApplyLandingDispatch` | 投递记录实体 |
| `mapper/ApplyLandingDispatchMapper` | 投递表 CRUD、扫描、抢占、状态更新 |
| `enums/LandingDispatchStatusEnum` | `0 待投递 / 1 已接收 / 2 投递失败待人工` |
| `service/IApplyLandingDispatchService` | 创建投递、投递、扫描、人工重投 |
| `service/impl/ApplyLandingDispatchServiceImpl` | 具体实现 |
| `job/LandingDispatchJob` | 定时扫描待投递记录 |
| `controller/LandingDispatchController` | 投递任务分页、人工重新投递 |
| `service/ApplyLandingPayloadBuilder` | 按终审动作组装 `payload_json` 快照 |

`payload_json` 结构：

```json
{
  "applyId": "A0002",
  "applyNo": "SB202612240002",
  "typeCode": "PROJECT_APPLY",
  "title": "校园二手书平台",
  "data": {}
}
```

- `CREATE_PROJECT` 的 `data`：`projectName / description / leaderId / leaderName / collegeId / collegeName / budget / beginTime / endTime`
- `UPDATE_PROJECT_BUDGET` 的 `data`：`projectId / projectName / amount / adjustMode`

审批通过时一次性生成快照，后续不依赖当前审批类型配置。

#### 3.1.3 投递核心逻辑

`dispatchOne(dispatchId)`：

1. 查投递记录，必须 `status = 0`
2. 条件更新抢占：

```sql
update pmhub_apply_landing_dispatch
set next_time = 当前时间 + 5 分钟
where id = ?
  and status = 0
  and (next_time is null or next_time <= now())
```

3. 抢占成功后组装 `LandingTaskSubmitDTO`，调用项目服务 `POST /project/inner/landing/submit`
4. 成功：

```sql
update pmhub_apply_landing_dispatch
set status = 1,
    delivered_time = now(),
    last_error = null,
    next_time = null,
    updated_time = now()
where id = ?
  and status = 0
```

5. 失败：`retry_count + 1`，按 `1 / 2 / 4 / 8 / 16 / 30 / 30 / 30` 分钟退避写 `next_time`；达到 8 次改 `status = 2`

`LandingDispatchJob`：

- `@Scheduled(fixedDelayString = "${pmhub.landing-dispatch.interval-ms:60000}")`
- 每轮扫描 `status = 0` 且 `next_time` 到期的记录，默认每批 20 条

#### 3.1.4 人工重投

`POST /workflow/landing/dispatch/{id}/resend`：

- 只有 `status = 2` 允许人工重投
- 条件更新：`status 2 -> 0`，`retry_count = 0`，`next_time = null`，`last_error = null`
- 事务提交后调用 `dispatchAsync(id)`

#### 3.1.5 申报记录的项目关联

`pmhub_apply.project_id` 保留为纯展示关联字段：

- 立项成功后由项目服务调用 `POST /workflow/apply/inner/{id}/bind-project` 回填
- 该接口只更新 `project_id`，幂等，不改变审批状态，不参与补偿判断
- 回填失败只记日志，不影响项目任务成功状态
- 申报详情如果需要的项目信息不准确，可按 `applyId` 查项目服务兜底

#### 3.1.6 删除旧落地补偿逻辑

删除或停用：

- `PostActionServiceImpl` 中原 `executeAfterApproved / syncPending / tryBudgetSync / manualRetry` 补偿逻辑
- `ProjectSyncServiceImpl`
- `ProjectSyncJob`
- `ProjectSyncExecutorConfig`
- `ProjectSyncStatusEnum`
- `ApplyController` 的 `/project-sync/pending`、`/{id}/retry-project`
- `ApplyServiceImpl.pageSyncPending / toSyncVo / projectSyncPendingWrapper`
- `ProjectApplyMapper.xml` 的 `selectProjectSyncCandidates / claimProjectSync / markProjectSync* / resetProjectSync / markPostSynced`
- `ProjectApply` 的四个 `projectSync*` 字段

保留：

- `PostActionEnum`：用于审批通过时判断终审动作
- 审批通知逻辑
- 原 `ProjectApplyMapper` 中与申报单本身相关的查询

---

### 3.2 项目服务 `pmhub-project`

#### 3.2.1 新增落地任务模块

新增包：`com.laigeoffer.pmhub.project.landing`

| 类 | 职责 |
| --- | --- |
| `domain/ProjectLandingTask` | 落地任务实体 |
| `mapper/ProjectLandingTaskMapper` | 任务分页、扫描、抢占、状态更新 |
| `enums/LandingTaskStatusEnum` | `0 待处理 / 1 成功 / 2 失败转人工` |
| `dto/LandingTaskSubmitDTO` | 接收申报服务投递的入参 |
| `vo/LandingTaskAcceptVO` | 投递接收结果 |
| `vo/LandingTaskPageVO` | 落地任务分页展示 |
| `controller/InnerProjectLandingController` | 内部接收接口 |
| `controller/ProjectLandingTaskController` | 落地任务分页、人工重试 |
| `service/IProjectLandingTaskService` | 接收任务、执行任务、扫描、人工重试 |
| `service/impl/ProjectLandingTaskServiceImpl` | 具体实现 |
| `handler/ProjectLandingHandler` | 终审动作执行接口 |
| `handler/CreateProjectLandingHandler` | 执行立项 |
| `handler/BudgetAdjustLandingHandler` | 执行预算累加 |
| `job/ProjectLandingTaskJob` | 定时扫描待处理任务 |

#### 3.2.2 接收任务接口

`POST /project/inner/landing/submit`，`@InnerAuth` 内部接口。

入参：

```json
{
  "applyId": "A0002",
  "applyNo": "SB202612240002",
  "typeCode": "PROJECT_APPLY",
  "title": "校园二手书平台",
  "postAction": "CREATE_PROJECT",
  "payload": {
    "applyId": "A0002",
    "applyNo": "SB202612240002",
    "typeCode": "PROJECT_APPLY",
    "title": "校园二手书平台",
    "data": {}
  }
}
```

处理逻辑：

1. 校验 `applyId / postAction / payload` 非空
2. 按 `applyId` 查询 `pmhub_project_landing_task`
3. 已存在直接返回已有任务，`duplicate = true`
4. 不存在则插入任务：`status = 0`，`payload_json` 存快照，`next_time = null`
5. 插入遇 `uk_apply_id` 冲突，回查已有任务返回，`duplicate = true`

返回：

```json
{
  "applyId": "A0002",
  "taskId": "T0002",
  "status": 0,
  "duplicate": false
}
```

接收接口只负责“收下并落任务”，业务执行交给项目服务 Job 或本地异步线程。

#### 3.2.3 项目服务自己执行落地

`ProjectLandingTaskJob`：

- `@Scheduled(fixedDelayString = "${pmhub.landing-task.interval-ms:60000}")`
- 扫描条件：

```sql
select *
from pmhub_project_landing_task
where status = 0
  and (next_time is null or next_time <= now())
order by created_time asc
limit #{batchSize}
```

抢占执行：

```sql
update pmhub_project_landing_task
set next_time = 当前时间 + 5 分钟
where id = ?
  and status = 0
  and (next_time is null or next_time <= now())
```

抢占成功后按 `post_action` 分发：

- `CREATE_PROJECT` → `CreateProjectLandingHandler`
- `UPDATE_PROJECT_BUDGET` → `BudgetAdjustLandingHandler`

##### 立项执行

1. 从 `payload.data` 构造项目创建入参，带 `applyId`
2. 调用项目服务内部立项方法：先按 `apply_id` 查 `pmhub_project`
3. 已存在：直接返回已有项目 id，不重复创建
4. 不存在：创建项目主记录、阶段、成员、动态，写入 `pmhub_project.apply_id`
5. `pmhub_project.apply_id` 唯一索引兜底并发
6. 成功后：
   - 任务状态改 `1`
   - `project_id` 填写新项目 id
   - `finished_time = now()`
   - 调用申报服务内部回填 `project_id`，失败只记日志

##### 预算累加执行

1. 从 `payload.data` 取 `projectId / amount / adjustMode`
2. 调 `ProjectBudgetAdjustService.adjust(dto)`
3. 已有 `pmhub_project_budget_adjust.apply_id` 记录：直接按成功处理，不重复累加
4. 项目行锁 + 调整记录唯一键保证并发安全
5. 成功后任务状态改 `1`，`project_id` 记目标项目 id，`finished_time = now()`

#### 3.2.4 失败分类和重试

项目任务失败分两类：

| 类型 | 例子 | 处理 |
| --- | --- | --- |
| 可重试 | 超时、连接失败、数据库临时异常、5xx | `retry_count + 1`，按 `1 / 2 / 4 / 8 / 16 / 30 / 30 / 30` 分钟退避；达到 8 次转 `status = 2` |
| 不可重试 | 关联项目不存在或已删除、金额非法、参数缺失、业务校验失败 | 直接 `status = 2`，记录错误，不浪费重试 |

实现上在 handler 中抛 `LandingRetryableException` / `LandingNonRetryableException`，或使用带错误码的业务异常分类。

#### 3.2.5 人工重试

`POST /project/landing/task/{id}/retry`：

- 只允许 `status = 2`
- 条件更新：`status 2 -> 0`，`retry_count = 0`，`next_time = null`，`last_error = null`
- 提交后异步执行一次，与 Job 并发时靠 `claim` 条件更新保证只有一个执行

---

### 3.3 后端接口总表

#### 申报服务 `pmhub-workflow`

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| GET | `/workflow/landing/dispatch/page` | `workflow:landing:dispatch:list` | 投递任务分页 |
| POST | `/workflow/landing/dispatch/{id}/resend` | `workflow:landing:dispatch:resend` | 人工重新投递，仅 status=2 |
| POST | `/workflow/apply/inner/{id}/bind-project` | `@InnerAuth` | 内部回填申报单展示用 `project_id` |

#### 项目服务 `pmhub-project`

| 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| POST | `/project/inner/landing/submit` | `@InnerAuth` | 接收申报服务投递的落地任务 |
| GET | `/project/landing/task/page` | `project:landing:task:list` | 落地任务分页 |
| POST | `/project/landing/task/{id}/retry` | `project:landing:task:retry` | 人工重试落地，仅 status=2 |

分页统一返回：

```json
{
  "list": [],
  "total": 0
}
```

`page` 查询参数统一：

- `pageNum`：页码
- `pageSize`：每页条数
- `status`：状态筛选，可不传
- `keyword`：按申报单号、标题搜索
- 落地任务页额外支持 `postAction` 筛选

---

## 4. 前端设计

前端是同一个 `pmhub-web` 工程，只是两个页面调用不同服务的接口。

### 4.1 菜单与路由

| 菜单 | 路由 | 权限标识 | 调用服务 |
| --- | --- | --- | --- |
| 申报管理 → 投递任务 | `/apply/dispatch-tasks` | `workflow:landing:dispatch:list` | `pmhub-workflow` |
| 项目管理 → 落地任务 | `/project/landing-tasks` | `project:landing:task:list` | `pmhub-project` |

删除或下线：

- 原“落地补偿”路由 `/apply/project-sync`
- 原 `src/pages/apply/ProjectSync.jsx` 对旧接口的调用

### 4.2 投递任务页 `DispatchTask.jsx`

页面说明：查看审批通过后的落地任务有没有送到项目服务。

筛选项：

- 状态：全部 / 待投递 / 已接收 / 投递失败待人工
- 关键词：申报单号、标题

表格列：

| 列 | 说明 |
| --- | --- |
| 申报单号 | `applyNo` |
| 标题 | `title` |
| 审批类型 | `typeCode` / 类型名称 |
| 终审动作 | 立项 / 累加预算 |
| 投递状态 | 待投递 / 已接收 / 投递失败待人工 |
| 重试次数 | `retryCount` |
| 最后错误 | `lastError`，空显示 `-`，过长省略并悬浮显示完整内容 |
| 下次投递时间 | `nextTime`，空显示 `-` |
| 创建时间 | `createdTime` |
| 已接收时间 | `deliveredTime`，空显示 `-` |
| 操作 | 仅“投递失败待人工”显示“重新投递” |

交互规则：

- 待投递：显示“自动重试中”，不显示操作按钮
- 已接收：无操作按钮
- 投递失败待人工：点击“重新投递”前二次确认，成功提示“已重新投递”，刷新列表
- 接口失败统一使用页面消息提示，不允许只改本地状态

### 4.3 落地任务页 `LandingTask.jsx`

页面说明：查看项目服务接收后的立项或预算累加任务执行情况。

筛选项：

- 状态：全部 / 待处理 / 成功 / 失败转人工
- 终审动作：全部 / 立项 / 累加预算
- 关键词：申报单号、标题

表格列：

| 列 | 说明 |
| --- | --- |
| 申报单号 | `applyNo` |
| 标题 | `title` |
| 审批类型 | 类型名称 |
| 终审动作 | 立项 / 累加预算 |
| 任务状态 | 待处理 / 成功 / 失败转人工 |
| 重试次数 | `retryCount` |
| 最后错误 | `lastError` |
| 下次重试时间 | `nextTime` |
| 项目 | 立项结果 `projectId` 或预算目标项目，空显示 `-` |
| 创建时间 | `createdTime` |
| 完成时间 | `finishedTime`，空显示 `-` |
| 操作 | 仅“失败转人工”显示“重试落地” |

交互规则：

- 待处理：显示“自动重试中”，不显示操作按钮
- 成功：无操作按钮
- 失败转人工：点击“重试落地”前二次确认，成功提示“已重新提交落地”，刷新列表
- 空状态、加载中、请求失败都要有明确页面反馈

### 4.4 前端 API 与字段转换

新增 `src/api/landing.js`：

- `pageDispatchApi(params)` → `GET /workflow/landing/dispatch/page`
- `resendDispatchApi(id)` → `POST /workflow/landing/dispatch/{id}/resend`
- `pageLandingTaskApi(params)` → `GET /project/landing/task/page`
- `retryLandingTaskApi(id)` → `POST /project/landing/task/{id}/retry`

页面只能调用 `src/api/*`，不能直接 `fetch`。

字段映射统一放 `src/lib/backendAdapter.js`：

- `adaptDispatchPage(data)`
- `adaptDispatchStatus(status)`
- `adaptLandingTaskPage(data)`
- `adaptLandingTaskStatus(status)`
- `adaptPostActionName(postAction)`

### 4.5 前端页面状态展示

不新增花哨视觉，沿用现有 DataTable / 状态样式：

- 状态文案使用中文，不显示枚举数字和英文
- 状态筛选项与后端接口枚举转换在 adapter 中完成
- 操作列为空时保持空白，不显示“无操作”等无意义文案

---

## 5. 数据迁移与上线顺序

### 5.1 数据库变更顺序

1. `pmhub-workflow` 新建 `pmhub_apply_landing_dispatch`
2. `pmhub-project` 新建 `pmhub_project_landing_task`
3. `pmhub-project.pmhub_project` 新增 `apply_id` 字段和唯一索引
4. 回填历史项目的 `apply_id`：按 `apply_no` 关联历史申报单，能匹配上的写入 `apply_id`
5. 迁移历史未完成落地单：

   - 扫描 `pmhub_apply` 中 `status = APPROVED`
   - 审批类型终审动作为 `CREATE_PROJECT` 或 `UPDATE_PROJECT_BUDGET`
   - 为这些单生成投递记录并投递到项目服务
   - 项目服务任务执行时按 `apply_id` 做幂等：历史已经落地的会查到已有项目/调整记录直接标成功，没落地的正常执行

6. 确认旧数据全部迁移且没有待处理旧状态后，再删除 `pmhub_apply` 的四个 `project_sync_*` 字段

### 5.2 代码上线顺序

1. 先部署项目服务：新增任务表、接收接口、任务 Job、落地任务接口
2. 再部署申报服务：审批通过写投递表、投递 Job、投递任务接口
3. 执行历史数据迁移
4. 前端切换新页面和菜单权限
5. 观察稳定后删除旧接口、旧 Job、旧字段

---

## 6. 关键问题与对应处理

| 问题 | 处理 |
| --- | --- |
| 审批提交后进程挂了 | 审批状态和投递记录同事务写入，提交后 Job 兜底 |
| 项目服务不可用 | 申报服务投递表退避重试，8 次后转人工 |
| 投递超时但项目服务已接收 | 项目任务表 `apply_id` 唯一，重投返回已有任务 |
| 多实例重复处理 | 条件更新抢占，`next_time` 作为 5 分钟短租约 |
| 执行成功但状态没更新 | 业务表按 `apply_id` 幂等，重试补齐任务状态 |
| 永久错误浪费重试 | 区分可重试/不可重试，永久错误直接转人工 |
| 人工重试和 Job 并发 | 人工只处理 `status = 2`，重置后也走抢占 |
| 流程配置审批后被改 | 审批通过时快照 `post_action` 和 `payload_json` |
| 展示字段回填失败 | `project_id` 仅展示缓存，不影响任务结果，可按 `applyId` 查询项目服务兜底 |
| 历史数据丢失 | 先迁移生成投递/任务，验证后再删旧字段 |

---

## 7. 本方案不做的事

- 不引入 MQ
- 不引入分布式锁
- 不把项目立项、预算累加逻辑保留在申报服务
- 不在 `pmhub_apply` 上继续新增补偿执行字段
- 不通过 `apply_no` 做幂等判断
---

## 8. 实施与验收结果（2026-12-24）

- 阶段 0～5 已全部执行完成，任务勾选与详细联调数据见 `docs/landing-task-redesign-task-list.md` 的执行记录。
- 新链路已落地：审批同事务写投递表 → 投递 Job/异步送项目服务 → 项目服务任务表按 `apply_id` 幂等执行 → 失败退避/8 次转人工 → 两个前端页面人工重投/重试。
- 旧链路已移除：`pmhub_apply.project_sync_*` 字段、旧补偿类/接口/页面/指标与前端文案已清理；监控 B2 指标改为查询投递表并展示“落地投递”。
- 真实审批全链路（立项、预算累加）、投递失败恢复、落地可重试 8 次转人工、不可重试直接转人工、重复投递/人工重试幂等均已在本地联调验证，测试数据保留。
- 浏览器验证覆盖投递任务页与落地任务页的筛选、搜索、分页、状态按钮显隐、人工重新投递/重试落地及申报记录页回归，无 JS/控制台错误。
- OpenAPI 文档 `docs/api-openapi-workflow.json`、`docs/api-openapi-project.json` 已同步新增落地投递/落地任务接口并移除旧补偿接口。
