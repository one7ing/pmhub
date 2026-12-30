# 审批申报重构・数据模型设计（M0）

- 日期：2026-12-23
- 状态：待评审
- 涉及库：`pmhub-workflow`（主改动）、`pmhub-project`（预算落地表）、`pmhub-system`（仅菜单 / 权限数据）
- 说明：示例里的 id 用 `A0001`、`N0001` 这种短编号方便阅读，实际库里是 UUID / 雪花或自增；金额单位元。

---

## 0. 核心模型：流程配置表 + 快照推进表

审批类型和流程合并为一张表：**一条审批流就代表一类审批**（如 `PROJECT_APPLY` 项目申报、`BUDGET_APPLY` 预算申报），表单定义和终审后的落地动作都挂在这条流程上。节点相关只保留 2 张表：

| 表 | 一句话理解 | 类比 |
| --- | --- | --- |
| `pmhub_approval_flow_node` | 管理员在「审批流设置」里配的**流程步骤模板**，每个步骤一行；指定人员直接存在本表 `approver_ids` 字段（如 `102,103`），按角色存 `role_key` | 流程图纸 |
| `pmhub_approval_node` | 申报单提交后按图纸复制出来的**快照**，一个审批人一行（同一步骤多人就是多行），引擎靠它推进，页面也直接查它展示审批记录 | 照着图纸打印出来的签字单 |

- 展示数据不另建表：`pmhub_approval_node` 每行本来就有 `approver_name / status / comment / handle_time`，详情页时间线按 `seq` 分组查它即可；申报记录列表 / 详情业务数据查 `pmhub_apply`。
- 多人节点（会签 / 或签 / 依次）在快照表里表现为**同一 `seq`、同一 `node_code` 的多行**，每行一个审批人、一个 `approver_order`、各自的状态和意见。

一条预算申报的完整生命周期（示例）：

```
流程配置（pmhub_approval_flow 一行 = 预算申报类型，下面挂步骤模板）
  步骤1 部门负责人审核：按角色 dept_leader，或签
  步骤2 财务会签：指定人员 approver_ids = "102,103"，会签
  步骤3 总经理依次审批：指定人员 approver_ids = "201,202"，依次审批

张三提交预算申报 A0001（关联项目 P0001，金额 50000）
  → 快照表 pmhub_approval_node 写入 6 行（步骤1两人、步骤2两人、步骤3两人）
  → 只有步骤1 的两行是「待处理」；步骤2/3 的行是「未开始」
  → 陈主管、周主管收到待办

陈主管点了通过（或签：一个人过就够）
  → 陈主管行：已通过；周主管行：已取消
  → 步骤2 的两行变为「待处理」；张财务、李财务收到待办

张财务通过，李财务还没处理
  → 步骤2 仍是「处理中」（会签要两人都过）；步骤3 还是「未开始」

李财务通过
  → 步骤2 两行都已通过 → 步骤3 激活：王总（order 1）= 待处理，赵总（order 2）= 等待中

王总通过 → 赵总行变「待处理」；赵总通过 → 步骤3 两行都已通过 → 整单 APPROVED
  → 触发预算落地：pmhub_project_budget_adjust 写一条，pmhub_project.budget 100000 → 150000
```

---

## 1. 改造范围与表总览

### 1.1 表关系

```
pmhub_approval_flow（审批类型 + 流程合一张表：编码、名称、表单 schema、终审动作）
  ├─ 1:N ─ pmhub_approval_flow_node（流程步骤模板，approver_ids 存指定人员）
  └─ 1:N ─ pmhub_apply（申报单主表：type_code = flow_key，列表/详情业务数据）
             ├─ 1:N ─ pmhub_apply_file（附件）
             └─ 1:N ─ pmhub_approval_node（快照推进表：一个审批人一行，按 round 分轮）

预算申报通过后：
pmhub_apply.biz_project_id ─→ pmhub_project.id
pmhub_project_budget_adjust（一次审批落地一条，幂等）
pmhub_project.budget（更新预算金额）
```

### 1.2 表清单

| 库 | 表名 | 变更 | 职责 |
| --- | --- | --- | --- |
| pmhub-workflow | `pmhub_approval_flow` | **改造** | 一行代表一种审批类型（同时就是它的流程）：加表单定义、终审后动作、内置标记；`flow_key` 即类型编码 |
| pmhub-workflow | `pmhub_approval_flow_node` | **改造** | 流程步骤模板：删选人方式 / 数据范围，加审批来源、指定人员字段、多人模式 |
| pmhub-workflow | `pmhub_apply` | **改造** | 申报单主表：加类型、表单数据、快照、关联项目、通用标题 |
| pmhub-workflow | `pmhub_approval_node` | **改造** | 快照推进表：原来一人一节点一行，改成一个审批人一行，支持多人模式，兼做审批记录展示 |
| pmhub-workflow | `pmhub_apply_file` | 不变 | 申报附件 |
| pmhub-workflow | `pmhub_notify_message` 等通知表 | 不变 | 通知相关 |
| pmhub-workflow | `pmhub_workflow_async_task` | 不变 | 异步导出等任务 |
| pmhub-workflow | `pmhub_project_change` / `pmhub_change_node` | 范围外，不动 | 旧项目变更单，代码已无引用 |
| pmhub-project | `pmhub_project` | 结构不变 | 预算申报通过后更新其 `budget` |
| pmhub-project | `pmhub_project_budget_adjust` | **新增** | 预算申报落地记录（前后金额、幂等键） |
| pmhub-project | `pmhub_project_expense` | 不变 | 项目支出 |
| pmhub-system | `sys_menu` / `sys_role_menu` | 数据调整 | 菜单改名、新增「审批类型管理」并授权 |

---

## 2. 新增表设计（含示例数据）

### 2.1 `pmhub_project_budget_adjust` 预算申报落地记录（pmhub-project 库）

| 字段 | 类型 | 可空 | 默认 | 说明 |
| --- | --- | --- | --- | --- |
| id | varchar(64) | 否 | - | 主键 |
| project_id | varchar(64) | 否 | - | 关联项目 id |
| apply_id | varchar(64) | 否 | - | 预算申报单 id |
| apply_no | varchar(32) | 是 | NULL | 申报单号快照 |
| amount | decimal(12,2) | 否 | - | 本次批准的预算金额 |
| before_budget | decimal(12,2) | 是 | NULL | 落地前项目预算 |
| after_budget | decimal(12,2) | 是 | NULL | 落地后项目预算 |
| adjust_mode | varchar(16) | 否 | 'ADD' | `ADD` 累加 / `COVER` 覆盖 |
| created_by / created_time | varchar / datetime | 是 | NULL | 创建信息 |

索引：`PRIMARY KEY (id)`、`UNIQUE KEY uk_apply (apply_id)`（重试不会重复累加）、`KEY idx_project (project_id)`。

**示例数据**（A0001 终审通过，关联项目 P0001 原预算 100000，本次批准 50000，ADD 累加）：

| id | project_id | apply_id | apply_no | amount | before_budget | after_budget | adjust_mode |
| --- | --- | --- | --- | --- | --- | --- | --- |
| BA0001 | P0001 | A0001 | SB202612230001 | 50000.00 | 100000.00 | 150000.00 | ADD |

---

## 3. 改造表设计（含示例数据）

### 3.1 `pmhub_approval_flow` 审批类型 / 流程（改造）

原来这张表只有流程编码和名称，现在把审批类型的配置也合并进来：**一行就是一类审批 + 它的流程**，`flow_key` 既是流程编码也是审批类型编码，`pmhub_apply.type_code` 与它对应。

**原有列**：`id`、`flow_key`（唯一，创建后不可改）、`flow_name`、`status`（0 启用 1 停用）、`remark`、审计字段。

**新增列**：

| 列 | 类型 | 可空 | 默认 | 说明 |
| --- | --- | --- | --- | --- |
| `form_schema` | json | 是 | NULL | 表单字段定义，见 §4.1；启用的类型必须有 |
| `post_action` | varchar(32) | 否 | 'NONE' | 终审通过后动作：`NONE` / `CREATE_PROJECT` / `UPDATE_PROJECT_BUDGET` |
| `post_config` | json | 是 | NULL | 动作参数，见 §4.3 |
| `built_in` | tinyint | 否 | 0 | 1 内置（不可删、编码不可改、表单/流程可改） |

**示例数据**：

| id | flow_key | flow_name | status | post_action | post_config | built_in | remark |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | PROJECT_APPLY | 项目申报审批流 | 0 启用 | CREATE_PROJECT | NULL | 1 | 内置：审批通过后自动立项 |
| 2 | BUDGET_APPLY | 预算申报审批流 | 0 启用 | UPDATE_PROJECT_BUDGET | `{"projectField":"projectId","amountField":"amount","budgetMode":"ADD"}` | 1 | 内置：关联项目，通过后累加项目预算 |
| 3 | TRAVEL_APPLY | 差旅申报审批流 | 0 启用 | NONE | NULL | 0 | 管理员自建，仅审批留档 |
| 4 | PROJECT_CHANGE | 项目变更审批流 | 1 停用 | NONE | NULL | 0 | 历史遗留流程，本期界面不展示 |

> 说明：库里原有的 `PROJECT_CHANGE` 行代码已不引用，本期不展示，可置停用；`BUDGET_APPLY` 是本次初始化插入的行（含下面的默认节点）。

`form_schema` 示例（预算申报）：

```
[
  { "key": "projectId", "label": "关联项目", "type": "select", "required": true,
    "options": [{ "label": "智慧校园平台", "value": "P0001" }, { "label": "数据中台", "value": "P0002" }] },
  { "key": "amount", "label": "预算金额", "type": "number", "required": true, "placeholder": "单位：元" },
  { "key": "reason", "label": "预算说明", "type": "textarea", "required": false },
  { "key": "attachments", "label": "佐证材料", "type": "upload", "required": false }
]
```

`form_schema` 示例（项目申报，内置字段与原 `pmhub_apply` 列对应）：

```
[
  { "key": "projectName", "label": "项目名称", "type": "input", "required": true },
  { "key": "collegeId", "label": "所属学院", "type": "select", "required": true },
  { "key": "category", "label": "项目类别", "type": "select", "required": true },
  { "key": "budget", "label": "预算金额", "type": "number", "required": true },
  { "key": "beginTime", "label": "开始日期", "type": "date", "required": true },
  { "key": "endTime", "label": "结束日期", "type": "date", "required": true },
  { "key": "description", "label": "项目说明", "type": "textarea", "required": false },
  { "key": "attachments", "label": "附件", "type": "upload", "required": false }
]
```

---

### 3.2 `pmhub_approval_flow_node` 流程步骤模板（改造）

**删列**：`pick_mode`（取消申请人选人）、`dept_scope`（取消数据范围）。

**改列**：`role_key` 从 `NOT NULL` 改为 `NULL`（指定人员时为空）。

**加列**：`approver_type`（1 指定人员 2 按角色）、`approver_ids`（varchar(500)，指定人员 user_id 逗号分隔，如 `102,103`，按角色时为空）、`multi_mode`（1 会签 2 或签 3 依次审批，仅多人时生效）。

**保留**：`id`、`flow_id`、`seq`、`node_code`、`node_name`、`enabled`、`remark`。

**保留索引**：`uk_flow_seq (flow_id, seq)`、`uk_flow_node (flow_id, node_code)`。

**示例数据**（预算申报流程 flow_id = 2 的三个步骤）：

| id | flow_id | seq | node_code | node_name | approver_type | role_key | approver_ids | multi_mode | enabled |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 101 | 2 | 1 | DEPT_REVIEW | 部门负责人审核 | 2 按角色 | dept_leader | NULL | 2 或签 | 0 启用 |
| 102 | 2 | 2 | FINANCE_REVIEW | 财务会签 | 1 指定人员 | NULL | 102,103 | 1 会签 | 0 启用 |
| 103 | 2 | 3 | GM_REVIEW | 总经理依次审批 | 1 指定人员 | NULL | 201,202 | 3 依次 | 0 启用 |

> 步骤 101 按角色会查到 `dept_leader` 角色下的 2 个人（陈主管 101、周主管 104），所以配了「或签」；步骤 102 指定了 2 人配「会签」；步骤 103 指定了 2 人配「依次」。
> 存量迁移：现有 PROJECT_APPLY 节点回填 `approver_type = 2`、`multi_mode = 1`，`role_key` 不变；原 `pick_mode = 0` 的 `project_manager` 角色节点变为固定按角色审批。

---

### 3.3 `pmhub_apply` 申报单主表（改造）

**新增列**：

| 列 | 类型 | 可空 | 默认 | 说明 |
| --- | --- | --- | --- | --- |
| `type_code` | varchar(32) | 否 | 'PROJECT_APPLY' | 审批类型编码，对应 `pmhub_approval_flow.flow_key` |
| `title` | varchar(200) | 否 | '' | 列表统一标题 |
| `form_data` | json | 是 | NULL | 表单填写值 |
| `form_schema_snapshot` | json | 是 | NULL | 保存 / 提交时的表单结构快照 |
| `biz_project_id` | varchar(64) | 是 | NULL | 关联业务项目 id（预算申报用） |
| `biz_project_name` | varchar(200) | 是 | NULL | 关联项目名称快照 |

**修改列**：`project_name` 增加 `DEFAULT ''`（非项目申报类型可为空）；`current_approver_id` 语义改为 “当前节点主审批人（最小待处理人 userId），仅兼容展示，待办以快照表为准”。

**新增索引**：`idx_type_status (type_code, status)`、`idx_biz_project (biz_project_id)`。

**保留不变**：项目申报原字段、状态 / 轮次 / 版本 / 立项同步字段、审计字段。

**示例数据 1：预算申报 A0001（进行到财务会签，对应 §3.4）**

```
id                    = A0001
apply_no              = SB202612230001
type_code             = BUDGET_APPLY
title                 = 智慧校园平台预算申报
project_name          = ''                     -- 非项目申报类型为空
status                = PENDING
current_node          = FINANCE_REVIEW
current_approver_id   = 102                    -- 张财务/李财务都待处理，这里存 userId 最小的兼容展示
round                 = 1
version               = 3
leader_id / leader_name = 2 / 张三             -- 所有类型都记发起人
biz_project_id        = P0001
biz_project_name      = 智慧校园平台
form_data             = {
  "projectId": "P0001",
  "projectName": "智慧校园平台",
  "amount": 50000,
  "reason": "采购服务器两台",
  "attachments": ["F0001"]
}
form_schema_snapshot  = [ ...预算申报表单结构... ]
submitted_time        = 2026-12-21 09:00:00
finished_time         = NULL
project_id            = NULL
```

**示例数据 2：项目申报 A0002（原有类型，审批中）**

```
id                    = A0002
apply_no              = SB202612230002
type_code             = PROJECT_APPLY
title                 = 校园二手交易平台
project_name          = 校园二手交易平台
category              = 创新训练
college_id/college_name = 101 / 研发中心
leader_id / leader_name = 5 / 李四
budget                = 24000.00
begin_time / end_time = 2026-12-01 / 2027-06-30
status                = PENDING
current_node          = COLLEGE
round                 = 1
form_data             = {
  "projectName": "校园二手交易平台",
  "collegeId": 101,
  "budget": 24000,
  "beginTime": "2026-12-01",
  "endTime": "2027-06-30",
  "description": "……"
}
-- 项目申报的 form_data 与原有列同时写，原列表/导出/立项同步逻辑继续走原列
```

> 存量回填：所有历史 `pmhub_apply` 补 `type_code = 'PROJECT_APPLY'`、`title = project_name`、表单快照与 `form_data`。

---

### 3.4 `pmhub_approval_node` 快照推进表（改造）

把原来的「一个节点一行、只存一个审批人」改成「**一个审批人一行**」，同一节点的多人在表里是 `seq + node_code` 相同的多行；原 `approver_id / approver_name / comment / handle_time` 列保留继续用，不再另建审批人表。

**新增列**：

| 列 | 类型 | 可空 | 默认 | 说明 |
| --- | --- | --- | --- | --- |
| `multi_mode` | tinyint | 否 | 0 | 节点模式快照：0 单人 1 会签 2 或签 3 依次 |
| `approver_order` | int | 否 | 1 | 节点内顺序，从 1 开始（按 user_id 升序生成；依次审批按它流转） |

**保留列**：`id`、`apply_id`、`round`、`seq`、`node_code`、`node_name`、`approver_id`、`approver_name`、`status`、`comment`、`handle_time`、`created_time`。

**索引调整**：保留 `idx_apply (apply_id, round, seq)`、把 `idx_todo` 改为 `(approver_id, status)`（已有，正好用于待办）；新增 `KEY idx_round_node (apply_id, round, node_code)`。

**行状态重新定义**：

| 值 | 含义 | 说明 |
| --- | --- | --- |
| 0 | 待处理 | 当前轮到该审批人 |
| 1 | 已通过 | 该审批人已同意 |
| 2 | 已驳回 | 该审批人已驳回（任一驳回 → 整单驳回） |
| 3 | 已取消 | 或签他人已通过、整单驳回或撤回后作废 |
| 4 | 已跳过 | 历史数据兼容 |
| 5 | 等待中 | 依次审批中同一节点排在后面、还没轮到 |
| 6 | 未开始 | 后续节点还没轮到 |

节点整体状态不单独存字段，按同 `seq` 的行推导：任一行 `2` → 节点已驳回；全部 `1`（或签含其余 `3`）→ 节点已通过；有 `0/5` → 处理中；全部 `6` → 未开始；全部 `3` → 已取消。

**示例数据**（申报单 A0001 第 1 轮，当前走到步骤 2 财务会签，共 6 行）：

| id | apply_id | round | seq | node_code | node_name | multi_mode | approver_order | approver_id | approver_name | status | comment | handle_time |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| N0001-1 | A0001 | 1 | 1 | DEPT_REVIEW | 部门负责人审核 | 2 或签 | 1 | 101 | 陈主管 | 1 已通过 | 同意 | 2026-12-21 09:10 |
| N0001-2 | A0001 | 1 | 1 | DEPT_REVIEW | 部门负责人审核 | 2 或签 | 2 | 104 | 周主管 | 3 已取消 | NULL | NULL |
| N0002-1 | A0001 | 1 | 2 | FINANCE_REVIEW | 财务会签 | 1 会签 | 1 | 102 | 张财务 | 1 已通过 | 预算明细合理 | 2026-12-21 10:30 |
| N0002-2 | A0001 | 1 | 2 | FINANCE_REVIEW | 财务会签 | 1 会签 | 2 | 103 | 李财务 | 0 待处理 | NULL | NULL |
| N0003-1 | A0001 | 1 | 3 | GM_REVIEW | 总经理依次审批 | 3 依次 | 1 | 201 | 王总 | 6 未开始 | NULL | NULL |
| N0003-2 | A0001 | 1 | 3 | GM_REVIEW | 总经理依次审批 | 3 依次 | 2 | 202 | 赵总 | 6 未开始 | NULL | NULL |

> 引擎推进就读这张表：当前节点 = `current_node` + `round`；待办 = `approver_id = 我 AND status = 0` 关联主表 `PENDING`；时间线展示直接按 `seq` 分组返回这些行，无需再关联别的表。

---

### 3.5 快照表流转示例（同一条 A0001）

**场景：李财务驳回**

| 数据变化 |
| --- |
| N0002-2（李财务）→ `2 已驳回`，comment = “金额超预算”，handle_time = 当前时间 |
| 同轮其他 `0/5/6` 行（N0003-1、N0003-2）→ `3 已取消` |
| `pmhub_apply` → status = REJECTED，current_node = NULL，current_approver_id = NULL，finished_time = 当前时间 |

**场景：依次审批通过推进（步骤 3）**

| 时刻 | N0003-1 王总 | N0003-2 赵总 | 主表 |
| --- | --- | --- | --- |
| 步骤 2 会签通过、激活步骤 3 | 0 待处理（order 1） | 5 等待中（order 2） | current_node = GM_REVIEW，current_approver_id = 201 |
| 王总通过 | 1 已通过 | 5 → 0 待处理 | current_approver_id = 202 |
| 赵总通过 | 1 已通过 | 1 已通过（步骤 3 全部通过 → 整单通过） | APPROVED，触发预算落地 |

**场景：或签一人通过（步骤 1）**

| 时刻 | N0001-1 陈主管 | N0001-2 周主管 | 主表 |
| --- | --- | --- | --- |
| 提交后 | 0 待处理 | 0 待处理 | current_node = DEPT_REVIEW |
| 陈主管通过 | 1 已通过 | 3 已取消 | 进入步骤 2：N0002-1、N0002-2 由 6 → 0 待处理 |

---

### 3.6 其他相关表（不变，给一行示例帮助理解）

`pmhub_apply_file` **申报附件**（A0001 上传的预算明细）：

| id | apply_id | field_key | file_name | size_bytes | uploader_name | bind_status | deleted |
| --- | --- | --- | --- | --- | --- | --- | --- |
| F0001 | A0001 | attachments | 预算明细.xlsx | 20480 | 张三 | 1 已绑定 | 0 |

`pmhub_project` **项目**（预算落地后）：

| id | project_name | budget | leader_name | college_name | apply_no |
| --- | --- | --- | --- | --- | --- |
| P0001 | 智慧校园平台 | 150000.00 | 张三 | 研发中心 | SB202612230002 |

> 预算申报通过后把 `budget` 从 100000 更新为 150000（ADD 模式），并写一条 `pmhub_project_budget_adjust`；项目其余字段不动。

---

## 4. JSON 字段规范

### 4.1 `form_schema`

字段结构：`key`（唯一，字母 / 数字 / 下划线）、`label`、`type`、`required`、`placeholder`、`maxLength`、`options`（select/multiSelect 必填）。

支持类型：`input` 单行文本、`textarea` 多行文本、`number` 数字、`date` 日期、`dateRange` 日期范围、`select` 下拉单选、`multiSelect` 下拉多选、`upload` 附件上传、`user` 选人。

### 4.2 `form_data`

- 项目申报内置字段 key 与现有列映射：`projectName → project_name`、`collegeId/collegeName → college_id/college_name`、`budget → budget`、`beginTime/endTime → begin_time/end_time`、`description → description`、`attachments → attachment_ids` 等；保存时同时回写原列。
- 预算申报内置字段：`projectId`（必选）、`projectName`（选项带出）、`amount`（必填 > 0）、`reason`、`attachments`；保存时 `projectId/projectName` 同步写入 `biz_project_id/biz_project_name`，金额存 `form_data`。

### 4.3 `post_config`

```
{ "projectField": "projectId", "amountField": "amount", "budgetMode": "ADD" }
```

`budgetMode`：`ADD` 累加（默认）/ `COVER` 覆盖，可在审批类型配置里调整。

---

## 5. 修改计划（SQL 分两阶段）

### 阶段一：兼容脚本（可在线执行，只加不删）

1. 新建 `pmhub_project_budget_adjust`（审批类型不新建表，合并进 `pmhub_approval_flow`）。

2. `pmhub_approval_flow`：加 `form_schema`、`post_action`、`post_config`、`built_in`；更新内置 `PROJECT_APPLY` 的表单定义和 `CREATE_PROJECT` 动作；插入内置 `BUDGET_APPLY` 行（表单定义、`UPDATE_PROJECT_BUDGET`、`post_config`），并给一份默认节点（部门负责人或签、财务会签、总经理依次）；`PROJECT_CHANGE` 置为停用、不在界面展示。

3. `pmhub_approval_flow_node`：加 `approver_type`、`approver_ids`、`multi_mode`，`role_key` 改可空；存量节点回填 `approver_type = 2, multi_mode = 1`。

4. `pmhub_apply`：加 `type_code`、`title`、`form_data`、`form_schema_snapshot`、`biz_project_id`、`biz_project_name` 和索引；`project_name` 加默认值；存量回填类型、标题、表单数据 / 快照。

5. `pmhub_approval_node`：加 `multi_mode`（默认 0）、`approver_order`（默认 1）、索引 `idx_round_node`；存量行状态按 §3.4 映射（旧 `0 待审` 对应当前节点改 0 待处理、其余改 6 未开始；`1→1`、`2→2`、`3→4`、`4→3`）。

6. 菜单：`项目申报` 改名 `申报记录`，新增 `审批类型管理` 菜单并授权。

### 阶段二：清理脚本（新代码上线验证后再执行）

1. `pmhub_approval_flow_node` 删除 `pick_mode`、`dept_scope`。

2. 更新表 / 列注释。

### 回滚与验证

- 阶段一前备份：`pmhub_apply`、`pmhub_approval_node`、`pmhub_approval_flow`、`pmhub_approval_flow_node` → `*_bak_20261223`。
- 校验 SQL 思路：`pmhub_apply` 全部有 `type_code` 且能在 `pmhub_approval_flow.flow_key` 找到对应行；启用的审批流 `form_schema` 非空、`post_action` 合法；流程节点按角色时 `role_key` 非空、指定人员时 `approver_ids` 非空；快照表每个审批单的每个节点都有对应审批人行且 `approver_order` 连续。