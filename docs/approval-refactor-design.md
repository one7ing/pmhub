# 审批申报重构・前后端设计方案（M1 / M2 / M3 / M4 / M5）

- 日期：2026-12-23
- 状态：待评审
- 前置：M0 数据模型已完成，见 `docs/approval-refactor-data-model.md`
- 范围：M1、M2、M3、M4、M5 的完整前后端设计。
- 约定：审批类型与流程合并为 `pmhub_approval_flow` 一张表，一行代表一种审批（`flow_key` 即类型编码）；运行时快照 `pmhub_approval_node` 一个审批人一行，兼做推进与时间线展示。

## 模块总览

| 模块 | 内容 | 状态 |
| --- | --- | --- |
| M0 | 数据模型改造 | 已完成 |
| M1 | 审批类型 + 动态表单配置 | 本文设计 |
| M2 | 审批流配置重构（固定流程、指定人员/按角色、多人模式） | 本文设计 |
| M3 | 审批引擎（会签 / 或签 / 依次，快照推进，待办口径） | 本文设计 |
| M4 | 申报记录通用化（列表、发起、详情动态表单、多人时间线） | 本文设计 |
| M5 | 内置类型落地（项目申报立项回写、预算申报通过后累加项目预算） | 本文设计 |

---

# 一、后端设计

## 1. 公共改动（M1~M5 共用）

### 1.1 实体与枚举对齐 M0

- `ApprovalFlow`：增加 `formSchema`、`postAction`、`postConfig`、`builtIn`。
- `ApprovalFlowNode`：删除 `pickMode`、`deptScope` 字段及对应方法；增加 `approverType`、`approverIds`、`multiMode`；`roleKey` 允许为空。
- `ProjectApply`：增加 `typeCode`、`title`、`formData`、`formSchemaSnapshot`、`bizProjectId`、`bizProjectName`。
- `ApprovalNode`：增加 `multiMode`、`approverOrder`；状态枚举 `NodeHandleStatusEnum` 增加 `5 等待中`、`6 未开始`，原 `3 跳过` 兼容为 `4 已跳过`，详情展示统一按新枚举解释。

新增枚举：

| 枚举 | 取值 |
| --- | --- |
| `ApproverTypeEnum` | `1 指定人员`、`2 按角色` |
| `MultiModeEnum` | `1 会签`、`2 或签`、`3 依次审批` |
| `PostActionEnum` | `NONE`、`CREATE_PROJECT`、`UPDATE_PROJECT_BUDGET` |
| `FormFieldTypeEnum` | `input`、`textarea`、`number`、`date`、`dateRange`、`select`、`multiSelect`、`upload`、`user` |

### 1.2 JSON 字段处理

- 实体中 `form_schema`、`post_config`、`form_data`、`form_schema_snapshot` 均用 `String` 存 JSON，避免依赖 MyBatis JSON TypeHandler 的全局配置；Service 层用 Jackson 转成 DTO 校验 / 返回。
- 新增 `FormSchemaCodec`（序列化 / 反序列化）和 `FormSchemaValidator`（校验）两个组件，M1 保存类型、M4 保存 / 提交申报共用。

### 1.3 权限与响应约定

- 审批类型和流程的所有写接口仍只允许管理员（沿用 `ApprovalFlowServiceImpl#save` 里的 `SecurityUtils.isAdmin || roles.contains(RoleKeys.ADMIN)`，抽成 `requireAdmin()`）；读接口登录即可。
- 全部走现有 `R`、`TableDataInfo`、`ServiceException`，不新增统一返回体。
- 分页列表继续适配成 `{ list, total }`，由前端 `backendAdapter.js` 收口。

---

## 2. M1 审批类型与动态表单（后端）

### 2.1 DTO / VO

**`ApprovalTypeSaveDTO`**（新建 / 编辑类型）：

| 字段 | 说明 |
| --- | --- |
| `id` | 空为新建，有值为修改 |
| `flowKey` | 类型编码，新建必填，`^[A-Z][A-Z0-9_]{0,31}$`，创建后不可改 |
| `flowName` | 类型名称，必填，最长 64 |
| `status` | 0 启用 1 停用，默认 0 |
| `formSchema` | `List<FormFieldDTO>`，表单字段定义 |
| `postAction` | 终审后动作，默认 `NONE` |
| `postConfig` | `Map<String,Object>`，随 `postAction` 校验 |
| `remark` | 备注，最长 500 |

**`FormFieldDTO`**：`key`、`label`、`type`、`required`、`placeholder`、`maxLength`、`options:[{label,value}]`；`select/multiSelect` 必须提供非空 `options`。

**`ApprovalTypeVO`**：类型基础信息 + `formSchema` + `postConfig` + `nodes`（配置详情复用 M2 的节点 VO）+ `pendingCount`（该类型审批中数量）+ `applyCount`。

**`ApprovalTypeBriefVO`**：`flowKey`、`flowName`、`formSchema`、`builtIn`、`postAction`，给发起申报弹窗选类型用。

### 2.2 校验规则（`FormSchemaValidator`）

1. 字段数量 1~50 个；`key` 匹配 `^[a-zA-Z][a-zA-Z0-9_]{0,31}$` 且不重复；`label` 必填且不超过 32 字。
2. `type` 必须是 M0 约定的 9 种之一；`required` 布尔；`placeholder` 最长 100；`maxLength` 仅文本类有效，范围 1~4000。
3. `select` / `multiSelect` 的 `options` 至少 1 项，`value` 不重复、`label` 非空。
4. `postAction` 校验：
   - `NONE`：`postConfig` 强制置空。
   - `CREATE_PROJECT`：`postConfig` 置空；仅允许内置项目申报使用。
   - `UPDATE_PROJECT_BUDGET`：`postConfig` 必填 `projectField`、`amountField`，且这两个 key 必须存在于 `formSchema`；`budgetMode` 固定 `ADD`（本期预算直接累加，不开放覆盖模式）。
5. 内置类型保护：`builtIn = 1` 的行不允许删除、不允许改 `flowKey` / `postAction` / `postConfig` / `formSchema`，只允许改 `flowName`、`status`、`remark` 和流程节点。防止管理员改坏项目申报字段映射导致立项失败。
6. 已有申报单关联的类型（`pmhub_apply.type_code = flowKey`）不允许删除；可停用，停用后不能新发起，不影响在途单据。

### 2.3 Service 与接口

在 `IApprovalFlowService` 增加：

| 方法 | 说明 |
| --- | --- |
| `listTypes(keyword, status)` | 类型管理列表 |
| `listEnabledTypes()` | 启用的类型（发起申报下拉） |
| `getType(flowKey)` | 类型详情（含表单、节点） |
| `saveType(dto)` | 新建 / 修改类型；先校验、后落库；新建时 `builtIn=0`、`status=0` |
| `changeTypeStatus(id, status)` | 启停 |
| `deleteType(id)` | 删除，校验内置与已有单据 |

`ApprovalFlowController` 接口调整：

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/workflow/approval-flow/list` | 参数 `keyword`、`status`，返回 `List<ApprovalTypeVO>`（不返回节点，节点在详情取） |
| GET | `/workflow/approval-flow/enabled` | 返回 `List<ApprovalTypeBriefVO>` |
| GET | `/workflow/approval-flow` | 保留，参数 `flowKey`，返回 `ApprovalFlowVO`（类型配置 + 节点配置，不再默认只返回项目申报） |
| POST | `/workflow/approval-flow/type/save` | 保存类型基础信息 + 表单 + 终审动作 |
| POST | `/workflow/approval-flow/type/status` | body `{id,status}` |
| DELETE | `/workflow/approval-flow/type/{id}` | 删除自建且无单据的类型 |

> 原 `GET /workflow/approval-flow/active` 留到 M3 重新定义（不再返回“要申请人选人”的节点）。

### 2.4 单元测试

- 正常：新建表单类型、带 `select` 选项校验通过、预算类型 `postConfig` 关联字段存在。
- 边界：字段名为 32 位、50 个字段、`flowKey` 恰好 32 位。
- 非法参数：非法字段类型、重复 key、`select` 无选项、`postConfig` 缺少字段、修改内置类型表单。
- 依赖异常：新建时查重数据库异常、删除已有关联单据的类型抛业务异常。

---

## 3. M2 审批流配置重构（后端）

### 3.1 DTO / VO

**`FlowNodeSaveDTO`**：

| 字段 | 说明 |
| --- | --- |
| `nodeCode` | 必填，`^[A-Z][A-Z0-9_]{0,23}$`，同一流程内唯一 |
| `nodeName` | 必填，最长 32 |
| `approverType` | 1 指定人员 / 2 按角色 |
| `roleKey` | `approverType=2` 必填；=1 时置空 |
| `approverIds` | `List<Long>`，`approverType=1` 必填（长度 ≥1，去重，单节点最多 50 人）；=2 时置空 |
| `multiMode` | 1 会签 / 2 或签 / 3 依次；指定人员 >1 人时必填；按角色时也必填（默认 1），因为角色下人数会变化；指定人员 1 人时不校验，统一存 1 占位 |
| `enabled` | 0 启用 1 停用，默认 0 |
| `remark` | 最长 200 |

**`FlowNodeConfigVO`**（读配置返回）：在配置列基础上补充给前端展示用字段：`roleName`、`roleUserCount`、`approvers:[{userId,nickName}]`。`approver_ids` 在库里仍存逗号分隔字符串，VO 转数组，避免前端拆字符串。

**`FlowSaveDTO`**：`flowKey` + `List<FlowNodeSaveDTO> nodes`。

### 3.2 校验与保存逻辑

在 `ApprovalFlowServiceImpl` 内拆分出 `validateNodes(flowKey, nodes)` 和 `saveNodes(flowKey, nodes)`：

1. 权限：`requireAdmin()`。
2. 流程必须存在（按 `flowKey` 查 `pmhub_approval_flow`）。
3. 逐节点校验：
   - `nodeCode` 合法且不重复；`nodeName` 非空且 ≤32；`enabled` 只能 0/1。
   - `approverType` 只能 1/2。
   - 指定人员：`approverIds` 非空、全部为正整数、去重后按 `userId` 升序排列；调 system 校验这些用户存在且状态正常（沿用 `UserFeignService.listOfInner`），不存在则报“第 X 级指定人员不存在：userId”；人数 >1 时 `multiMode` 必须在 1/2/3 中；人数 =1 时 `multiMode` 存 1（配置层占位，展开快照时会按人数写成 0 单人）。
   - 按角色：`roleKey` 非空且在角色选项中存在；`approverIds` 置空；`multiMode` 必填 1/2/3（默认 1 会签）；`roleKey` 不再要求角色当前必须有用户（由审批引擎在提交时校验），但配置 VO 返回 `roleUserCount` 给前端提示。
4. 至少有一个启用节点。
5. 保存：事务内先更新流程名称/状态/备注（如果 `FlowSaveDTO` 带），再全量重写节点：`seq` 由后端按数组顺序从 1 重排、忽略前端传的 `id/seq/flowId`，先删后插。已提交单据走快照，不受影响。
6. 删除旧字段引用：保存逻辑、`ApproverResolver` 里 `pick_mode / dept_scope` 相关读取全部去掉（引擎行为在 M3 实现，M2 只保证配置读写不再使用它们）。

### 3.3 接口

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/workflow/approval-flow?flowKey=` | 类型 + 节点配置详情，节点含 `approvers / roleName / roleUserCount` |
| POST | `/workflow/approval-flow/nodes/save` | 保存整条流程节点，body `FlowSaveDTO` |
| GET | `/workflow/approval-flow/user-options?keyword=` | 指定人员下拉：按关键字模糊查询启用用户，返回 `userId / nickName / deptName`（内部调 `UserFeignService.listOfInner` 后过滤） |
| GET | `/system/role/optionselect` | 沿用现有角色下拉 |

> 原 `POST /workflow/approval-flow/save` 停止使用，由 `/type/save` 与 `/nodes/save` 两个职责清晰的接口替代。

### 3.4 单元测试

- 正常：指定人员 2 人会签保存；按角色 1 人保存；启用/停用节点。
- 边界：指定人员恰好 1 人忽略 `multiMode`；`approverIds` 重复自动去重；节点顺序按数组重排。
- 非法参数：指定人员为空、用户不存在、多人未选 `multiMode`、按角色缺 `roleKey`、零个启用节点、节点编码重复。
- 依赖异常：系统用户服务不可用时报错，不落库半成品。

---

## 4. M4 申报记录通用化（后端）

### 4.1 保存 / 提交 DTO 通用化

**`ApplySaveDTO` 改为通用结构**：

| 字段 | 说明 |
| --- | --- |
| `id` | 空新建，有值修改草稿 / 驳回单 |
| `typeCode` | 审批类型编码，新建必填；修改时不可改 |
| `title` | 列表标题，可空，后端按类型默认生成 |
| `formData` | `Map<String,Object>`，按该类型 `form_schema` 动态字段填写 |
| `attachmentIds` | 兼容保留；动态表单 `upload` 字段的文件 id 也从 `formData` 收集绑定 |

不再要求 `projectName` 必填；项目申报由 `formData.projectName` 映射到 `project_name` 列。

**`ApplySubmitDTO`**：M4 阶段提交不再传审批人也无其它必填内容，接口保留空 body / 空对象，等 M3 简化。

### 4.2 表单校验与字段落库

新增 `ApplyFormService`：

1. **取类型配置**：按 `dto.typeCode` 查启用的 `pmhub_approval_flow`，不存在或停用时报错“审批类型不存在或已停用”。
2. **校验 `formData` 与 `form_schema`**：
   - 草稿 `save`：只校验字段 key 属于 schema、类型基本格式（日期可空、数字可解析），不做必填校验，允许填一半保存。
   - 提交 `submit`：校验全部 `required` 字段非空；`number` 为合法数字、`date` 为 `yyyy-MM-dd`、`dateRange` 为两元素日期；`select` 值在 `options` 内；`multiSelect` 为数组且元素在 `options` 内；`user` 字段为正整数 userId；`upload` 为文件 id 数组。校验失败抛具体字段提示。
3. **写入通用列**：`pmhub_apply.type_code = flowKey`、`title`、`form_data = JSON`、`form_schema_snapshot = 当前 schema JSON`；新建时若 `title` 为空按类型策略生成（项目申报取项目名；预算申报取 `{关联项目名}预算申报`）。
4. **项目申报兼容映射**（`type_code = PROJECT_APPLY`）：将 `formData` 回写原有列，原列表、导出、立项同步逻辑继续走原列，不改表结构：
   - `projectName → project_name`、`category → category`、`description → description`
   - `collegeId / collegeName → college_id / college_name`
   - `budget → budget`、`beginTime → begin_time`、`endTime → end_time`
   - `attachments → attachment_ids`
   - `leaderId / leaderName` 仍取当前登录人；`advisorId / advisorName` 如 schema 有对应 key 也同步回写。
5. **附件绑定**：遍历 `formData` 里 `upload` 字段收集文件 id，按 `field_key` 分组调用 `ApplyFileService` 绑定到当前 `apply_id`；删除草稿时按现有逻辑清理。
6. **历史草稿兼容**：旧草稿 `form_data` 为空时，读接口用原列回填成 `form_data` 返回，编辑保存走新结构。

### 4.3 列表 / 详情 / 时间线 VO

**`ApplyVO` 增加**：`typeCode`、`typeName`、`title`、`bizProjectId`、`bizProjectName`、`formData`（详情才填）、`formSchemaSnapshot`（详情才填）、`postAction`、`postSyncStatus`、`postSyncError`、`canApprove`、`myTaskStatus`。

- `page` / `todo` 查询条件 `ApplyQueryDTO` 增加 `typeCode`，按 `type_code` 过滤；列表 SQL 关联或查询审批类型名称填充 `typeName`。
- `todo` 仍保留现有接口路径，但返回口径按 M3 最终实现改为“快照表里当前登录人 `status=0` 的待办”，本设计只约定字段补充：`myTaskId`、`nodeName`、`multiMode`、`arriveAt`。
- `detail` 返回当前用户是否可以审批（M3 实现判断，M4 只透出 `canApprove`）以及当前节点在当前轮的状态。

**`TimelineVO` 扩展**（适配多审批人）：

| 字段 | 说明 |
| --- | --- |
| `round`、`seq`、`nodeCode`、`nodeName` | 轮次与节点定位 |
| `multiMode` | 节点模式快照：0 单人 1 会签 2 或签 3 依次 |
| `approverId`、`approverName`、`approverOrder` | 审批人及节点内顺序 |
| `status`、`statusLabel`、`comment`、`handleTime`、`createdTime` | 个人状态与意见时间 |

同节点多人返回多行，前端按 `round + seq` 分组；节点整体状态由前端按 M0 规则推导（任一行 2 驳回；全 1 或或签含 3 通过；有 0/5 处理中；全 6 未开始；全 3 已取消），也可以用后端返回的 `nodeStatus` 字段避免重复逻辑——本设计采用后端同时返回 `nodeStatus`，前端只做展示。

### 4.4 接口调整

| 方法 | 路径 | 变化 |
| --- | --- | --- |
| POST | `/workflow/apply/save` | 入参改为通用 `ApplySaveDTO`，返回 id |
| POST | `/workflow/apply/{id}/submit` | 无需再传审批人，空 body |
| GET | `/workflow/apply/page` | 增加 `typeCode` 筛选；返回 `title/typeName/bizProjectName` |
| GET | `/workflow/apply/todo` | 增加 `typeCode` 筛选；字段补 `myTaskId/multiMode/arriveAt` |
| GET | `/workflow/apply/{id}` | 返回通用表单数据、快照、类型、关联项目、`canApprove` 等 |
| GET | `/workflow/apply/{id}/timeline` | 按一人一行返回，字段扩展 |
| GET | `/workflow/apply/{id}/form-schema` | 可选：草稿详情缺少 schema 快照时按 `typeCode` 取当前启用 schema，供编辑草稿渲染动态表单 |
| GET | `/workflow/apply/approver-candidates` | 标记废弃，前端不再调用，M3 完成后移除 |

导出任务（`workflow/async-task/apply/export`）：导出列优先使用 `title`、`typeName`，项目申报原列保留兼容，预算申报导出关联项目与金额。

### 4.5 单元测试

- 正常：项目申报旧字段映射正确；预算申报保存后 `biz_project_id/name` 快照正确；多选/日期范围/上传字段绑定附件。
- 边界：草稿缺必填项可保存；旧草稿无 `form_data` 可读取编辑；`title` 为空自动生成。
- 非法参数：类型停用、字段 key 不属于 schema、数字非法、select 值不在选项内、必填缺失提交被拦。
- 依赖异常：附件绑定失败回滚草稿保存。

---

## 5. M5 内置类型落地（后端）

### 5.1 项目申报（保留现有立项链路）

- 内置 `PROJECT_APPLY`：`post_action = CREATE_PROJECT`，`post_config = NULL`，`built_in = 1`；表单 schema 按 M0 文档配置，字段 key 与旧列映射一致。
- 保存 / 提交走 M4 的字段映射，把 `formData` 回写原 `pmhub_apply` 字段；后续立项仍走 `ProjectSyncServiceImpl.trySync` →
  `POST /project/inner/createFromApply`，按 `apply_no` 幂等建项目，回填 `project_id`，重试与人工补建逻辑不变。
- 终审通过时按类型 `post_action` 分发到立项动作（见 5.3 统一分发）。

### 5.2 预算申报（新增）

内置 `BUDGET_APPLY`：`post_action = UPDATE_PROJECT_BUDGET`，`post_config = {"projectField":"projectId","amountField":"amount","budgetMode":"ADD"}`，`built_in = 1`。

**保存 / 提交校验**（`ApplyFormService` 对 `BUDGET_APPLY` 的业务校验）：

1. `projectId` 必填；调 `ProjectFeignService.getBrief(projectId)` 查项目，不存在或已删除则报错；把项目名写入 `biz_project_name`、项目 id 写入 `biz_project_id`；`formData` 同步补 `projectName`。
2. `amount` 必填、数字、> 0、最多两位小数。
3. `reason`、`attachments` 选填。

**项目侧落地能力**：

1. 新增实体 / Mapper：`ProjectBudgetAdjust`、`ProjectBudgetAdjustMapper`（对应 `pmhub_project_budget_adjust`）。
2. 新增 `ProjectBudgetAdjustService#adjust(BudgetAdjustDTO)`，实现要点：
   - 入参校验：`applyId`、`projectId` 必填，`amount > 0`，`adjustMode` 仅支持 `ADD`。
   - 幂等：先按 `apply_id` 查 `pmhub_project_budget_adjust`，存在直接返回记录里的 `beforeBudget / afterBudget / adjustId`；并发插入靠 `uk_apply` 唯一索引兜底，捕获重复键后回查返回。
   - 事务内锁项目行（`SELECT ... FOR UPDATE` 或带版本条件的更新），校验项目存在且未删除；`before = project.budget`（空按 0），`after = before + amount`，更新 `pmhub_project.budget = after`，插入调整记录（`apply_no`、`adjust_mode='ADD'`、创建人）。
   - 失败抛业务异常，由 Controller 转成 `R.fail(code, msg)`，保留失败原因给工作流记录。
3. `ProjectFeignService` 增加方法：
   - `POST /project/inner/adjustBudget`，body `BudgetAdjustDTO`，返回 `R<BudgetAdjustResultVO>`（`adjustId / beforeBudget / afterBudget`）。
   - `POST /project/inner/projectBrief`（或 GET），返回 `R<ProjectBriefVO>`（`id / projectName / budget / deleted`），供预算申报保存与提交校验、带出项目名。
   - `GET /project/inner/budget-adjust?applyId=`，返回预算落地记录，供申报详情展示。
4. `InnerProjectController` 增加对应 `@InnerAuth` 接口，沿用“返回 `R.fail(code,msg)` 而不是抛 500”的约定。

### 5.3 终审后动作统一分发

新增 `IPostActionService` / `PostActionServiceImpl`（位于 workflow apply 包）：

1. 审批通过后（M3 调用，本设计只约定入口 `executeAfterApproved(applyId)`），按 `pmhub_apply.type_code` 读 `pmhub_approval_flow.post_action` 分发：
   - `NONE`：把同步状态置为完成，仅通知。
   - `CREATE_PROJECT`：调用现有立项同步（`ProjectSyncServiceImpl`）。
   - `UPDATE_PROJECT_BUDGET`：读取 `post_config.projectField / amountField`，从 `form_data` 取 `projectId`、`amount`，调 `ProjectFeignService.adjustBudget`。
2. **复用 `pmhub_apply.project_sync_*` 字段**作为“终审后动作同步状态”，不新增列：`project_sync_status`（0 待处理 / 1 成功 / 2 失败转人工）、`project_sync_retry`、`project_sync_next_time`、`project_sync_error`。字段名保留，代码注释改为通用“落地同步”。
3. 成功：预算申报把 `project_sync_status = 1`、清空错误；`project_id` 保持为空（关联项目在 `biz_project_id`）。失败：沿用 1/2/4/8/16/30 分钟退避重试，8 次后转人工。
4. `ProjectSyncJob` 改为扫描所有 `APPROVED 且 project_sync_status 待处理/重试中` 的单据，按 `post_action` 调 `PostActionService`；现有“立项补偿”接口与页面改为通用“落地补偿”，返回补充 `typeName / postAction`，人工重试仍走 `POST /workflow/apply/{id}/retry-project`（后端内部按类型分发，不新增路径）。
5. 内置 `PROJECT_APPLY` / `BUDGET_APPLY` 禁止修改 `post_action`，保证重试时动作口径稳定。

### 5.4 单元测试

- 预算通过：`adjustBudget` 首次调用更新项目预算并插入一条调整记录；重复调用同一 `applyId` 不重复累加；并发重复调用只有一个成功累加。
- 金额边界：`amount = 0` 被拒；两位小数精度正确；项目不存在 / 已删除返回 `R.fail`。
- 失败重试：Feign 超时记录 `project_sync_error` 并按退避重试；达到 8 次转人工；人工重试成功后状态变成功且不重复累加。
- 项目申报：终审后动作仍只建一次项目，回填 `project_id`。

---

# 二、前端设计

## 1. 公共调整

### 1.1 路由与菜单

- 侧栏「申报审批」：
  - `项目申报` → 改名 `申报记录`，路径 `/apply` 不变，权限 `workflow:apply:list`。
  - `审批流设置` → 改名 `审批类型管理`，路径 `/apply/flow` 保留，权限 `workflow:flow:manage`。
  - `立项补偿` → 改名 `落地补偿`，路径 `/apply/project-sync` 不变，展示文案按类型区分。
- 新增配置详情路由 `/apply/flow/:flowKey`（审批类型配置页：基础信息 + 表单设计 + 流程节点）。
- 更新 `src/layout/nav.js` 中菜单文案和路由归属。

### 1.2 API 与适配层

- 新增 / 调整的函数集中写在 `src/api/apply.js`、`src/api/task.js`，页面不直接 `fetch`：
  - `approvalFlowListApi`、`approvalFlowEnabledApi`、`approvalTypeSaveApi`、`approvalTypeStatusApi`、`approvalTypeDeleteApi`、`approvalFlowGetApi`、`approvalFlowNodesSaveApi`、`approvalUserOptionsApi`、`approvalFormSchemaApi`。
  - 申报侧：`applySaveApi` / `applySubmitApi` 改传通用 `formData`；列表 / 待办增加 `typeCode` 参数。
  - 项目侧复用 `myProjectsApi`（项目下拉）。
- 后端字段到页面字段的兼容映射统一放 `src/lib/backendAdapter.js`：
  - `flowKey → typeCode`、`flowName → typeName`；
  - 列表 `projectName → title`（老数据兜底）、`bizProjectName → relatedProjectName`；
  - 时间线新字段映射到 `operator / result / time / order / multiMode / nodeStatus`，保持页面渲染简洁。

### 1.3 公共组件

- **`DynamicForm.jsx`**：入参 `schema`、`value`、`onChange`、`readOnly`、`onUpload`；根据 9 种字段类型渲染对应控件，必填校验与提交前校验统一从 schema 读取；`select/multiSelect` 用 `options`，`user` 字段用用户选择器（`userListApi`），`upload` 字段复用现有 `applyFileUploadApi` 并回填 fileId 数组。
- **`ApprovalTimeline.jsx`**：从 `ApplyDetail.jsx` 抽离，入参 `timeline`、`currentNode`、`round`；按 `round + seq` 分组，一个节点下渲染多个审批人，显示多人模式标签（会签 / 或签 / 依次）与每人状态（待处理 / 已通过 / 已驳回 / 已取消 / 等待中 / 未开始），支持历史轮次折叠。

---

## 2. M1 审批类型与动态表单（前端）

### 2.1 页面：审批类型管理（`pages/apply/TypeList.jsx`）

- 顶部：标题「审批类型管理」+ 搜索框（类型名称 / 编码）+ 状态筛选（全部 / 启用 / 停用）+「新建审批类型」按钮。
- 列表列：类型名称、类型编码、状态（启用/停用标签）、终审后动作（立项 / 累加项目预算 / 仅留档）、内置标签、在途数量、更新时间、操作（配置表单与流程 / 启停 / 删除）。
- 行操作：
  - 编辑：跳转 `/apply/flow/:flowKey`。
  - 启停：调 `approvalTypeStatusApi`，失败 toast 显示后端原因；停用时提示“停用后新提交不可选，在途单据不受影响”。
  - 删除：自建且无单据可删，二次确认；内置类型按钮禁用并提示。
- 空态：没有类型时引导「新建审批类型」。

### 2.2 新建 / 编辑弹窗

- 基础信息：类型名称、类型编码（新建可填，编辑只读，提示“创建后不可修改”）、备注。
- 表单设计区（可嵌在配置页，与 M2 共用配置页的 Tab）：
  - 左侧字段列表支持拖拽 / 上下移动排序、复制、删除；点击选中在右侧编辑属性。
  - 右侧属性面板：`label`、`key`（编辑已有字段时 key 锁定）、`type` 下拉（9 种）、`required` 开关、`placeholder`、`maxLength`（文本类型）、`options` 动态增删（label + value，用于 select/multiSelect）。
  - 顶部「添加字段」弹出类型选择；提供「预览」区实时渲染 `DynamicForm`。
  - 内置类型（`builtIn=1`）：表单设计区只读并显示提示“内置类型表单由系统维护，可调整流程节点”；仍可修改名称、备注、状态。
- 保存：调 `approvalTypeSaveApi`，成功后刷新；校验失败定位到具体字段并 toast。

---

## 3. M2 审批流配置重构（前端）

### 3.1 页面：流程配置（`pages/apply/FlowConfig.jsx`，由现 `Flow.jsx` 改造）

- 顶部展示类型名称、编码、状态，Tab：`流程节点`（本模块）、`表单设计`（M1 组件，可复用）。
- 流程节点区沿用现有纵向流程图（发起人 → 节点 1 → 节点 2 → …），去掉：
  - 选人方式（`pickMode`）中“申请人提交时选择”选项；
  - 数据范围（`deptScope`）配置；
  - 原来的“指定审批人”提交弹窗相关文案。
- 节点配置改为直接选择：
  - **审批来源**：单选「指定人员 / 按角色」。
  - 指定人员：多选人员选择器（搜索姓名 / 部门，调 `approvalUserOptionsApi`），展示已选人员标签（可移除）；已选人数 >1 时出现**多人审批方式**单选：会签 / 或签 / 依次审批，必选；1 人时隐藏该项。
  - 按角色：角色下拉（`roleOptionApi`），并显示该角色当前人数（来自节点 VO 的 `roleUserCount`，0 人时给出黄色提示“当前该角色暂无用户，提交时会失败”）；**多人审批方式**单选：会签（默认）/ 或签 / 依次审批。
  - 其他保留：节点名称、节点编码（新增时可编辑，已有节点锁定提示“历史单据定位依据，不建议修改”）、启用开关、备注。
- 节点卡片展示摘要：`指定人员：张财务、李财务 · 会签` / `按角色：部门负责人（2 人） · 或签`。
- 保存：调 `approvalFlowNodesSaveApi`（只传 `flowKey + nodes`），前端先校验节点名称、审批来源、来源对应字段、多人模式必填；保存成功提示“新提交单据按新流程流转，在途单据不受影响”。
- 未保存修改离开拦截（保留现有 dirty 标记与重置按钮）。

---

## 4. M4 申报记录通用化（前端）

### 4.1 页面：申报记录（改造 `pages/Apply.jsx`）

- 页面标题改为「申报记录」。
- Tab：`我的申报` / `待办审批`（第一 tab 不再叫“项目申报”）。
- 顶部 KPI 保留但文案通用化：我的申报 / 审批中 / 待我处理 / 申报金额（按 `formData` 或 `budget` 汇总，取不到显示 —）。
- 筛选：审批类型下拉（`approvalFlowEnabledApi`，全部 / 项目申报 / 预算申报 / 自建类型）+ 状态 + 关键词搜索（标题 / 单号 / 关联项目）。
- 表格列改为通用列（列设置仍支持显隐）：
  - `标题`（`title` + 下方单号，老数据回退 `projectName`）
  - `类型`（`typeName` 标签）
  - `申请人`
  - `关联项目`（`bizProjectName`，项目申报可显示 `projectName` 或留空）
  - `金额`（优先金额字段，没有显示 —）
  - `当前节点` / `状态` / `时间` / `操作`
- 发起按钮改为「发起申报」：点击先弹类型选择（来自 `/workflow/approval-flow/enabled`，卡片或下拉展示类型名称与说明），选好后进入动态表单弹窗。
- 列表数据请求带 `typeCode`；导出参数同步带 `typeCode`。

### 4.2 发起 / 编辑申报弹窗（改造 `CreateApplyModal`）

- 顶部显示当前审批类型选择（可切换；切换时提示未保存内容会清空或保留同名字段，简单起见清空并确认）。
- 表单主体改为 `<DynamicForm schema={type.formSchema} value={formData} onChange={setFormData} />`，完全由类型 schema 驱动：
  - 项目申报：渲染项目名称、类别、学院、预算、起止日期、项目简介、附件等（替换目前写死表单）。
  - 预算申报：渲染关联项目、预算金额、预算说明、佐证材料；其中关联项目字段的选项来自 `myProjectsApi`，选中后自动带出 `projectName` 并展示当前项目预算金额。
  - 自建类型：按管理员配置的字段渲染。
- 去掉“选择辅导员 / 项目经理初审人”下拉及 `approverCandidatesApi` 调用；提交时只调 `applySaveApi`（自动存草稿再提交）与 `applySubmitApi(id, {})`，不再传审批人。
- 支持草稿回填：打开编辑时读取详情 `formData` 与 `formSchemaSnapshot`（无快照则调 `applyFormSchemaApi`）；草稿保存不校验必填，提交时按 schema 校验并定位到第一个错误字段。

### 4.3 详情页（改造 `pages/ApplyDetail.jsx`）

- 头部：返回按钮文案「申报记录」；标题显示 `title` + 类型标签 + 状态；副标题单号、创建时间。
- 信息区由 `formSchemaSnapshot + formData` 动态渲染（只读 `DynamicForm` 或 DescList 动态项）；老项目申报数据无 `formData` 时用原字段兜底映射；附件按 `field_key` 分组展示。
- 预算申报额外展示：
  - 关联项目卡片（`bizProjectName`，可跳转项目详情）；
  - 申请金额；
  - 审批通过后展示落地结果：“已计入项目预算：100000 → 150000”（数据取详情接口返回的 `budgetAdjust` 或 `postSyncStatus` 成功状态）。
- 审批流程区替换为 `<ApprovalTimeline>`：按轮次 + `seq` 分组，展示节点内多人模式标签和每个审批人的状态、意见、时间；当前节点高亮；历史轮次折叠「查看第 N 轮」。
- 按钮权限：
  - 草稿：只显示「提交审批」（直接提交，不再先拉候选人）。
  - 审批按钮（通过 / 驳回）：仅当后端详情返回 `canApprove = true` 时显示（不再用 `status === 'pending'` 粗暴判断）。
  - 撤回：仅申请人且状态为审批中时显示。
- 移除 `NODES` 写死节点数组与“辅导员候选人”逻辑。

---

## 5. M5 内置类型落地（前端）

### 5.1 预算申报表单

- `DynamicForm` 对 `select` 字段支持 `options` 静态配置；预算申报内置关联项目字段在前端按字段 `optionSource = PROJECT`（内置 schema 约定）走 `myProjectsApi` 动态加载，选项显示 `项目名称`，值传 `projectId`；选中后把 `projectName` 同步进 `formData`，并展示当前预算供参考。
- 金额输入使用数字输入，前端限制 > 0、两位小数；提示“审批通过后金额将累加到关联项目预算中”。

### 5.2 落地结果展示

- 预算申报详情（已通过且落地成功）：在信息区展示「预算落地」区块：关联项目、本次金额、调整前预算、调整后预算。
- 落地失败（`postSyncStatus` 为待重试/失败）：详情顶部显示提示条“预算尚未写入项目，系统自动重试中 / 请联系管理员在落地补偿处理”。
- `pages/apply/ProjectSync.jsx`（落地补偿）：
  - 页面标题、列改为通用文案：类型（项目申报 / 预算申报）、单号、标题、动作（立项 / 累加预算）、重试次数、最后错误、下次重试时间、操作（重试）。
  - 接口沿用现有 pending / retry 接口，展示字段按后端新增的 `typeName / postAction` 适配。

---

## 6. M3 审批引擎改造（后端）

引擎只做三件事：**提交时按流程模板生成审批快照、审批时按节点多人模式推进、到终态后收尾并交接给 M5 落地动作**。节点状态和流转规则全部来自快照表 `pmhub_approval_node`，主表 `pmhub_apply` 只记录当前整体状态、当前节点和轮次。

### 6.1 状态与流转规则

**单据状态（`pmhub_apply.status`）**：

| 事件 | 允许的当前状态 | 目标状态 |
| --- | --- | --- |
| 提交（首次） | `DRAFT` | `PENDING` |
| 提交（驳回后重提） | `REJECTED` | `PENDING` |
| 通过（不是最后一个节点） | `PENDING` | `PENDING` |
| 通过（最后一个节点） | `PENDING` | `APPROVED` |
| 驳回 | `PENDING` | `REJECTED` |
| 撤回 | `PENDING` | `DRAFT` |

**审批人行状态（`pmhub_approval_node.status`）**：

| 值 | 含义 | 产生时机 |
| --- | --- | --- |
| 0 | 待处理 | 当前轮到该审批人 |
| 1 | 已通过 | 本人通过 |
| 2 | 已驳回 | 本人驳回 |
| 3 | 已取消 | 或签他人通过、整单驳回、撤回后取消 |
| 4 | 已跳过 | 仅历史数据兼容 |
| 5 | 等待中 | 依次审批同节点排在后面、还没轮到 |
| 6 | 未开始 | 后续节点还没轮到 |

**节点整体状态不落库**，由同轮同 `seq` 的多行推导：

- 任一行 `2` → 节点已驳回；
- 全部 `1`，或或签中其余为 `3` → 节点已通过；
- 存在 `0` 或 `5` → 节点处理中；
- 全部 `6` → 节点未开始；
- 全部 `3` → 节点已取消。

### 6.2 提交：生成快照

`ApplyApprovalService.submit(id, dto)` 事务内步骤：

1. `SELECT ... FROM pmhub_apply WHERE id = ? FOR UPDATE` 锁主表行，校验登录人是申请人，状态为 `DRAFT` 或 `REJECTED`。
2. 表单必填校验由 M4 的 `ApplyFormService` 完成；提交 DTO 不再接收审批人。
3. 读该类型启用流程及启用节点，按 `seq` 升序；逐个节点解析审批人（新的 `ApproverResolver`）：
   - 指定人员：解析 `approver_ids`，去重并按 `user_id` 升序；校验用户存在且启用。
   - 按角色：查该角色下启用用户，**不按学院过滤、不剔除申请人、不跳过任何节点**，按 `user_id` 升序；如果角色下无人，报“第 X 级【节点名】没有可用审批人”，阻止提交。
   - 节点人数 = 1：快照 `multi_mode = 0 单人`；人数 > 1：取配置的 `multi_mode`（1 会签 / 2 或签 / 3 依次）。
4. 计算轮次：首次提交 `round = 1`；被驳回 / 撤回后重新提交 `round = 旧 round + 1`（`pmhub_approval_node` 该单已有行即视为重新提交）。旧轮次行全部保留。
5. 写入快照，一人一行，`approver_order` 按 `user_id` 升序从 1 开始：
   - 首节点：依次审批 → `order = 1` 的人 `0 待处理`，其余 `5 等待中`；其他模式 → 所有人 `0 待处理`。
   - 后续节点：所有人 `6 未开始`。
6. 更新主表：`status = PENDING`、`round`、`current_node = 首节点 nodeCode`、`current_approver_id = 当前最小待处理 userId`（仅兼容展示）、`version + 1`，首次提交写 `submitted_time`。
7. 事务提交后通知首节点所有 `待处理` 审批人。

### 6.3 通过：按节点模式推进

`ApplyApprovalService.approve(id, dto)` 事务内步骤：

1. 锁主表行，校验 `status = PENDING`，取出当前 `round` 和 `current_node`。
2. 用当前读查本轮当前节点的所有审批人行；找当前登录人 `approver_id = 我 AND status = 0` 的行。找不到直接报错：`5` 提示“还没轮到你审批”，`3` 提示“该节点已处理或已取消”，`1/2` 提示“该节点已处理”。
3. 条件更新本人行：`UPDATE ... SET status = 1, comment = ?, handle_time = NOW() WHERE id = ? AND status = 0`；影响 0 行抛异常回滚。
4. 按节点 `multi_mode` 判断：
   - **单人（0）**：本人通过即节点通过。
   - **会签（1）**：重查同节点所有行，全部 `status = 1` 才节点通过，否则留在当前节点，只刷新主表 `current_approver_id` 为剩余待处理的最小 userId 和 `last_comment`。
   - **或签（2）**：节点通过；同节点其余 `status = 0` 的行批量改为 `3 已取消`。
   - **依次（3）**：找同节点 `order` 下一个 `status = 5` 的行，改为 `0 待处理`，主表 `current_approver_id = 下一人`，留在当前节点并通知下一人；没有下一人则节点通过。
5. 节点通过时找快照里下一个 `seq` 的节点（快照只包含启用节点）：有下一节点则激活：
   - 依次审批：`order = 1` 改 `0 待处理`，其余 `5` 改 `0`、其余保持/置 `5 等待中`（初始化时已是 5），主表 `current_node = 下一节点`、`current_approver_id = order 1 的 userId`。
   - 其他模式：同节点所有 `6` 改 `0 待处理`，主表 `current_node = 下一节点`、`current_approver_id = 最小 userId`。
   - 通知新变为 `待处理` 的审批人。
6. 没有下一节点：主表 `APPROVED`，清空 `current_node / current_approver_id`，写 `finished_time`，`version + 1`；事务提交后通知申请人，并调用 M5 的 `PostActionService.executeAfterApproved(applyId)`。
7. 无论停在本节点还是推进，主表都做 `version + 1` 更新；审批意见可同步写 `last_comment` 供列表展示。

### 6.4 驳回：任一驳回整单驳回

`ApplyApprovalService.reject(id, dto)` 事务内步骤：

1. 锁主表行，校验 `status = PENDING`，驳回原因必填。
2. 当前读当前节点行，确认当前登录人有一条 `status = 0` 的记录；没有则按 6.3 第 2 步提示。
3. 本人行条件更新：`status = 2`，写 `comment / handle_time`。
4. 批量取消本轮其余未处理行：`UPDATE pmhub_approval_node SET status = 3 WHERE apply_id = ? AND round = ? AND status IN (0, 5, 6)`（不含已驳回行）。
5. 更新主表：`status = REJECTED`，清空 `current_node / current_approver_id`，写 `finished_time`，`version + 1`。
6. 事务提交后通知申请人；不触发终审后动作。

### 6.5 撤回

`ApplyApprovalService.withdraw(id)` 事务内步骤：

1. 锁主表行，校验登录人是申请人且 `status = PENDING`。
2. 本轮所有 `0 / 5 / 6` 行批量置 `3 已取消`。
3. 主表回到 `DRAFT`，清空 `current_node / current_approver_id`，`version + 1`；`round` 不变，再次提交时按 6.2 计算 `round + 1`。

### 6.6 待办与查询口径

- **待办分页 / 待办数量**：查快照表
  `pmhub_approval_node n JOIN pmhub_apply a ON a.id = n.apply_id AND a.round = n.round`
  `WHERE n.approver_id = 当前登录人 AND n.status = 0 AND a.status = 'PENDING' AND a.deleted = 0 AND n.node_code = a.current_node`。
  只有当前节点且轮到自己的人能查到；依次审批后面的人行是 `5`，查不到；或签被取消的人是 `3`，查不到。
- **详情 `canApprove`**：同样的条件存在一条 `status = 0` 的行则为 `true`；`myTaskStatus` 返回当前登录人在本轮当前节点的行状态（没有则为空），供 M4 前端决定是否显示通过/驳回按钮。
- **时间线**：查 `pmhub_approval_node WHERE apply_id = ? ORDER BY round ASC, seq ASC, approver_order ASC`，同节点多人多行；`nodeStatus` 由后端按 6.1 规则计算后一并返回，前端只展示不重复推导。
- **待办卡片字段**：返回 `myTaskId`（快照行 id）、`nodeName`、`multiMode`、`arriveAt`（该行 `created_time` 或当前节点激活时间）等；列表展示继续带类型、标题、申请人。

### 6.7 并发与边界问题解决方案

**统一并发协议**：同一张单据的所有写操作（提交、通过、驳回、撤回）都在事务内**先锁主表行**，再对快照行做当前读和更新，最后在同一事务内更新主表状态后才释放锁。快照表的条件更新（如 `WHERE id = ? AND status = 0`）在主表锁保护下用来做状态校验、幂等和防漏锁兜底，不承担跨行并发控制。

| 问题 | 场景 | 解决方案 |
| --- | --- | --- |
| 后面的人提前审批 | 依次审批第 2 人或后续节点的人直接调接口 / 用旧链接 | 只允许处理本轮当前节点且本人行 `status = 0`；`5` 等待中提示“还没轮到你审批”，`6` 未开始或轮次不符提示“当前节点未到” |
| 或签同时通过 | 两人同时点通过 | 主表行锁串行；先到者通过并取消同节点其余行为 `3`，后到者条件更新 0 行，提示“该节点已由他人处理” |
| 会签最后两人同时通过 | 都以为自己是最后一个 | 主表行锁串行；第一个改完仍有待处理留节点，第二个读完确认全 `1` 才推进，不会重复推进 / 重复通知 |
| 会签同时通过和驳回 | 一个通过一个驳回 | 行锁串行：先通过继续等，后驳回整单驳回并取消其余；先驳回则后到通过更新不到待处理行 |
| 审批与撤回并发 | 审批人点和申请人同时撤回 | 行锁串行：先审批则状态已离开 `PENDING`，撤回失败；先撤回则节点全部取消，审批失败 |
| 重复点击 / 网络重试 | 同一人连续提交两次 | 条件更新 `status = 0` 第二次影响 0 行，提示“该节点已处理，请刷新后重试” |
| 重复提交 | 草稿页双击提交 / 驳回后连续重提 | 提交也锁主表并重读状态；首次提交要求 `DRAFT` 且无快照行，重复请求看到 `PENDING` 直接拒绝，不会生成两套快照 |
| 历史轮次旧待办 | 重新提交后从旧通知点进单据 | 校验 `round = 主表当前 round`、`node_code = 当前节点`、主表 `PENDING`；旧轮次行已取消直接拒绝 |
| 审批中管理员改流程 | 改了节点或停用类型 | 已提交单据只读自己快照，配置变更不影响在途；草稿提交时使用当时最新启用配置 |
| 按角色人员变动 | 提交后角色加人、减人、停用账号 | 快照提交时定死审批人，不自动重算；提交时校验有可用审批人。审批人被停用导致卡单属已知限制，后续需要改派能力再单独加 |
| 同节点人员重复 / 跨节点重复 | 配置重复 userId 或同一人出现在多个节点 | 配置保存去重并按 userId 升序；同一人不同节点时后续节点行是 `6`，同一时刻只有当前节点一条 `0` |
| 终审后动作重复 | 通过后立项 / 预算接口超时重发 | 行锁保证只推一次 `APPROVED`；M5 落地动作按 `apply_no` / `apply_id` 幂等，重试不重复立项、不重复加预算 |
| 通知重复或漏发 | 并发推进、事务回滚 | 通知只在事务提交后按确定的状态变化发送；回滚不发通知 |
| 兼容字段不一致 | 会签多人时 `current_approver_id` 只能存一个 | 该字段只存当前最小待处理 userId 供列表展示，待办和推进一律以快照表为准 |

### 6.8 代码改造点

- `ApproverResolver`：去掉 `candidates / planFor / designatedApprover / rolesOf / resolveStartSeq / pick` 等旧逻辑，改为 `resolveSnapshot(flowKey)`，返回每个启用节点及其审批人列表（含 userId、姓名、顺序、解析后的 `multiMode`）；不再接收 `ApplySubmitDTO` 中的指定审批人。
- `ApprovalPlan`：调整为快照展开计划，包含节点列表、每节点 `multiMode` 和审批人列表；不再表示“从第几级开始、跳过哪些级”。
- `ApplyApprovalService`：`submit / approve / reject / withdraw` 全部改为“先锁主表、再当前读快照行、条件更新、最后更新主表”的模板；新增私有方法如 `lockApply(id)`、`loadNodeRowsForUpdate(...)`、`deriveNodeStatus(...)`。
- `ApplyStateMachine`：保留状态迁移定义和 `fire` 语义，`ApprovalContext` 精简为传递本轮快照节点 / 目标节点 / 当前审批人，不再依赖配置节点列表算下一级。
- `ProjectApplyMapper`：新增 `selectByIdForUpdate(id)`；保留 `advance` 乐观锁更新方法。
- `ApprovalNodeMapper`：保留并调整 `passIfPending / rejectIfPending`（增加 `id` 或审批人条件）；新增 `selectRoundRowsForUpdate`、`cancelOtherPending`、`cancelRoundPending`、`activateNextNode`、`selectByRoundOrdered`、`countTodoByApprover` 等方法。
- `ApplyController`：`submit` 忽略请求体中的审批人参数；下线 `approver-candidates`；`detail` 补 `canApprove / myTaskStatus`；`todo / todo-count` 切到快照待办查询。
- 通知：提交通知首节点、推进 / 依次下一人通知新待处理人、驳回 / 通过通知申请人，统一放在事务提交后触发。

### 6.9 单元测试

- 正常：单人节点连续通过到 `APPROVED`；会签两人全部通过才推进；或签一人通过其余取消；依次按 `approver_order` 逐个激活；任一节点驳回整单 `REJECTED` 并取消其余行；撤回后回 `DRAFT` 且再提交 `round + 1`。
- 边界：同一人重复通过提示已处理；依次审批后置审批人提前通过被拒；驳回后旧轮次审批人操作被拒；角色下只有 1 人时按单人处理；节点多人按 userId 排序。
- 非法参数：非申请人提交 / 撤回、驳回不填原因、非当前节点审批人操作、对已通过单据再次通过。
- 依赖异常：通知服务异常不回滚已确定的状态或按项目现有发件箱策略处理；M5 终审动作失败只记录同步状态，不回滚审批通过结果。

---

# 三、M3 前端衔接（补充）

M3 本身主要是后端改造，前端只做配合：

- 详情页的通过 / 驳回按钮使用后端返回的 `canApprove`，不按“当前登录人是否在审批流程里”或 `status=PENDING` 判断。
- 待办列表使用新的待办接口返回字段 `myTaskId / nodeName / multiMode / arriveAt`；审批提交后刷新列表和详情。
- 提交申报不再传 `approverCandidates` / `counselorId`，`applySubmitApi(id, {})` 空 body 即可。
- 时间线直接展示后端返回的 `nodeStatus` 和每人状态，不再由前端自己推导节点是否通过。
- 驳回 / 撤回按钮的显示条件沿用单据状态与操作人权限，错误提示直接展示后端原因（如“还没轮到你审批”“该节点已由他人处理”）。

---

# 四、实施顺序建议

1. M1 后端类型与表单接口 → M1 前端类型管理页 / 表单设计器。
2. M2 后端节点配置接口 → M2 前端流程配置页。
3. M3 后端引擎改造（快照提交、多人推进、驳回 / 撤回、待办口径）→ 联调 M4 前端。
4. M4 后端通用申报保存 / 查询 / 时间线 VO → M4 前端申报记录、动态表单、详情页。
5. M5 项目侧预算调整接口 + 终审动作分发 → M5 前端预算表单、落地结果与补偿页。
6. 按 AGENTS.md 要求补齐单测、前端构建和真实页面点击验证（项目申报完整流程 + 预算申报完整流程 + 自建类型）。