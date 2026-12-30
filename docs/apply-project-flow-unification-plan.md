# 申报立项与项目管理统一改造方案（对齐动态审批重构版）

- 日期：2026-12-24
- 范围：`pmhub-project`、`pmhub-workflow`、`pmhub-web`、数据库迁移
- 状态：已完成（2026-12-24 本地编译/构建/单元测试/浏览器真实路径验收通过，执行记录见任务清单验收记录）
- 说明：申报审批模块已完成动态审批重构，本方案按重构后的 `form_schema + formData + post_action` 架构编写。

## 1. 背景与目标

### 1.1 当前现状

申报审批模块已重构为通用动态审批流：

- 审批类型配置在 `pmhub_approval_flow`：`flow_key`、`form_schema`、`post_action`、`post_config`、`built_in`、`status`。
- 申报单保存入参已统一为通用结构：`ApplySaveDTO(id, typeCode, title, formData, attachmentIds)`，不再为某一种申报单独定义字段。
- 前端 `Apply.jsx` 通过 `DynamicForm` 按 `form_schema` 动态渲染，`ApplyDetail.jsx` 按 `form_schema_snapshot` 动态展示。
- 审批人由流程节点和 `ApproverResolver` 解析，`ApplySubmitDTO.counselorId` 已标记废弃，前端提交传 `{}`。
- 内置两类流程：
  - `PROJECT_APPLY`：项目申报审批流，`post_action = CREATE_PROJECT`，审批通过后由 `ProjectSyncServiceImpl` 自动立项。
  - `BUDGET_APPLY`：预算申报审批流，`post_action = UPDATE_PROJECT_BUDGET`，审批通过后由 `PostActionServiceImpl` 调项目服务追加预算，并写入 `pmhub_project_budget_adjust` 落地记录。
- `built_in = 1` 的内置审批类型在「审批类型管理」页面为只读，表单结构和流程节点不能通过页面修改，需要 SQL 迁移维护。

同时项目模块仍存在历史问题：

1. 项目管理还有独立「新建项目」入口 `/project/add`，没有预算字段和预算来源。
2. `PROJECT_APPLY` 的 `form_schema` 仍是旧字段：项目类别、写死的 5 个部门选项、指导教师。
3. 项目表 `category`、`template_code`、`type`（公开/私有）只做展示或孤立校验，没有实际业务价值。
4. 编号前缀允许用户填写；申报流程还残留项目主管兼容字段。

### 1.2 目标

- 项目创建统一为一条路径：项目管理页/工作台「去申报新建项目」→ 申报服务 `PROJECT_APPLY` → 审批通过自动立项并写入初始预算。
- 申报表单字段改为通过 `PROJECT_APPLY.form_schema` 配置，最终字段统一。
- 预算只允许审批流写入：`PROJECT_APPLY` 初始化项目预算，`BUDGET_APPLY` 追加项目预算；项目管理编辑接口不允许直接改预算。
- 删除项目类别 `category`、项目模板 `templateCode`、项目类型 `type`、编号前缀输入；项目负责人自动取当前登录人只读展示；项目经理初审人、项目主管不再出现在申报流程中。
- 保留 `BUDGET_APPLY` 预算申报审批流和预算落地补偿能力，不因本次改造受影响。

## 2. 最终字段口径

### 2.1 申报弹窗字段（`PROJECT_APPLY.form_schema`）

| 字段 | 是否必填 | schema 配置 | 说明 |
| --- | --- | --- | --- |
| 项目名称 | 必填 | `key=projectName`，`type=input`，`required=true`，`maxLength=200` | 草稿也要必填，需要项目专属保存校验兜底 |
| 承担部门 | 提交必填 | `key=collegeId`，`type=select`，`required=true`，`optionSource=DEPT`，`options=[]` | 动态加载真实部门；前端不能用写死选项，后端解析并写入 `college_name` |
| 计划开始日期 | 提交必填 | `key=beginTime`，`type=date`，`required=true` | 格式 `YYYY-MM-DD` |
| 计划结束日期 | 提交必填 | `key=endTime`，`type=date`，`required=true` | 提交时校验不能早于 `beginTime` |
| 申请经费 | 提交必填 | `key=budget`，`type=number`，`required=true` | 提交时校验 `> 0` 且最多两位小数；审批通过后写入项目 `budget` |
| 项目简介 | 选填 | `key=description`，`type=textarea`，`required=false`，`maxLength=2000` | 立项后项目描述仍按现有逻辑截断 500 字符 |
| 申报材料 | 选填 | `key=attachments`，`type=upload`，`required=false` | 保留多文件上传、删除、查看 |

### 2.2 项目负责人

- **不放进 `form_schema` / `formData`**，避免被前端篡改。
- 后端 `ApplyServiceImpl.createDraft` 已从当前登录人写入 `leaderId/leaderName`；编辑草稿保留原负责人。
- 前端在选中 `PROJECT_APPLY` 时，于弹窗顶部或标题下方只读展示当前登录人昵称作为「项目负责人」；详情页在申报信息中固定展示 `leaderName`。
- 审批通过后立项写入项目负责人，不再写项目主管 `advisor`。

### 2.3 按钮

- 「保存草稿」：保留，除项目名称外允许字段不完整。
- 「提交审批」：保留，按 schema 严格校验，并补充项目专属校验（经费 > 0、起止日期顺序、部门名称解析）。

### 2.4 删除字段

| 字段 | 处理方式 |
| --- | --- |
| 项目类别 `category` | 从 `PROJECT_APPLY.form_schema` 删除；清理 `ApplyFormContext`、`ApplyFormService`、`ApplyServiceImpl`、`ProjectApply`、`ApplyVO`、`ApplyExportVO`、Mapper、`ProjectSyncServiceImpl`/`ApplyToProjectDTO`、项目实体的 category 字段及映射；删除数据库 `pmhub_apply.category`、`pmhub_project.category` |
| 项目模板 `templateCode` | 从项目实体/VO/Mapper/列表/概览/编辑表单、前端常量与展示中删除；删除数据库 `pmhub_project.template_code` |
| 项目类型 `type`（公开/私有） | 全链路废弃：删除前端项目类型筛选/编辑项/`PROJECT_TYPES`，后端 `Project.type`、`ProjectResVO.projectType/projectTypeName`、`ProjectReqVO.projectType`、Mapper 映射与筛选、`detail` 中 `projectType == 1` 私有校验、`editProject` 的 type 更新分支、立项 `setType(0)`；删除数据库 `pmhub_project.type` |
| 编号前缀 `prefix` 输入 | 表单不展示、不接收；项目编号由后端 `"P" + Seq.getId()` 生成。`pmhub_project.prefix` 数据库列暂保留，兼容历史项目和工作项编号回退逻辑 |
| 项目经理初审人 `counselorId` | 不再出现在任何表单；`ApplySubmitDTO` 兼容字段保留但忽略；审批人按流程节点配置解析 |
| 项目主管 `advisorId/advisorName` | 从 `PROJECT_APPLY.form_schema`、`ApplyFormService`、`ApplyFormContext`、`ApplyVO/ExportVO`、`ProjectSyncServiceImpl`、`ApplyToProjectDTO`、自动立项和前端展示移除；数据库 `pmhub_apply.advisor_*`、`pmhub_project.advisor_*` 列暂保留为历史兼容列，不再写新值 |

> 文件中心 `pmhub_project_file.category`、`pmhub_apply_file.category`、`pmhub_review_item.category` 是材料分类/评审项适用类别，不属于本次删除范围。

## 3. 流程改造

### 3.1 项目创建入口

改造前：

```
项目管理页/工作台「新建项目」
  → /projects?new=1 → ProjectFormDrawer 新建模式
  → POST /project/add → ProjectServiceImpl.saveProject
```

改造后：

```
项目管理页/工作台「去申报新建项目」
  → 跳转 /apply?new=1&type=PROJECT_APPLY
  → Apply 页面自动选中 PROJECT_APPLY 并打开新建申报弹窗
  → 动态表单填写最终 7 个字段
  → 保存草稿 / 提交审批
  → 固定审批流
  → 审批通过 → PostActionServiceImpl 分发 CREATE_PROJECT
  → ProjectSyncServiceImpl.trySyncAsync → /project/inner/createFromApply
  → 自动立项并写入初始预算
```

要点：

- `Apply.jsx` 现有 `?new=1` 是通用打开弹窗逻辑，其他审批类型仍需要「发起申报」入口，**不要删除通用的 `?new=1` 和审批类型选择**。
- 改造只增加 `type` 查询参数：当存在 `type=PROJECT_APPLY` 时自动选中该类型并打开弹窗；未传 `type` 时保持当前通用逻辑（用户手动选审批类型，包括 `BUDGET_APPLY`）。
- 项目管理页、工作台所有「新建项目」按钮文案改为「去申报新建项目」，统一跳 `/apply?new=1&type=PROJECT_APPLY`。
- 删除项目管理页自身的 `?new=1` 自动打开新建抽屉逻辑。

### 3.2 预算口径

预算只能通过审批流写入：

1. `PROJECT_APPLY` 审批通过 → 自动立项，`ProjectServiceImpl.doCreateFromApply` 写入 `pmhub_project.budget`（初始预算）。
2. `BUDGET_APPLY` 审批通过 → `PostActionServiceImpl` 调 `ProjectBudgetAdjustServiceImpl.adjust`，按 `ADD` 模式累加 `pmhub_project.budget`，并写入 `pmhub_project_budget_adjust` 审计记录。

项目编辑接口 `/project/edit` 只允许编辑基础信息（项目名称、承担部门、起止时间、执行阶段、简介），不能再修改 `budget`、`prefix`、`category`、`templateCode`、`type`、`advisor`。

### 3.3 审批流

- `PROJECT_APPLY` 保持固定审批节点配置，提交时前端只传 `{}`，`ApplyApprovalService` 使用 `ApproverResolver.resolveSnapshot(typeCode)` 生成审批快照，不依赖 `counselorId`。
- `BUDGET_APPLY` 的固定节点、`validateBudget`、`PostActionServiceImpl` 预算落地链路保持不动。
- 历史停用的 `PROJECT_CHANGE` 不动。

## 4. 后端改造清单

### 4.1 `pmhub-workflow` 动态审批与项目申报兼容

#### 4.1.1 动态表单能力

| 文件 | 改动 |
| --- | --- |
| `domain/dto/FormFieldDTO.java` | 补充 `optionSource` 注释支持 `PROJECT` / `DEPT`；`DEPT` 时 `options` 为空 |
| `service/impl/ApprovalFlowServiceImpl.java` | 如果存在表单 schema 校验，允许 `optionSource=DEPT` 且 `options` 为空；其他 schema 校验规则保持 |
| `service/ApplyFormService.java` | `validateSelect` 对 `optionSource` 字段继续跳过静态选项匹配，但增加 `DEPT` 分支：校验 `collegeId` 能解析到真实部门名称（通过系统部门目录或内部接口），解析结果写入 `collegeName`，不能再用登录人部门兜底覆盖用户选择 |
| `service/ApplyFormService.java` | `prepareForSave` 对 `PROJECT_APPLY` 增加专属草稿校验：`projectName` 必填（通用宽松校验不校验必填）；`budget` 填了则必须大于 0 且最多两位小数；日期填了格式合法 |
| `service/ApplyFormService.java` | `validateForSubmit` 对 `PROJECT_APPLY` 增加专属提交校验：`budget > 0` 且最多两位小数；`endTime` 不早于 `beginTime`；承担部门非空（schema required 已兜底）且能解析到 `collegeName`；`attachments` 等保持通用校验 |
| `service/ApplyFormService.java` | `validateBudget` 及 `BUDGET_APPLY` 逻辑保持不动，避免破坏预算申报 |

#### 4.1.2 清理项目兼容列与旧字段

| 文件 | 改动 |
| --- | --- |
| `support/ApplyFormContext.java` | 删除 `category`、`advisorId`、`advisorName`；保留 `projectName/description/collegeId/collegeName/budget/beginTime/endTime/attachmentIds/bizProjectId/bizProjectName` |
| `service/ApplyFormService.java` | `legacyFormData` 删除 category/advisor 回填；`fillProjectCompatFields` 删除 category/advisor 映射；删除 advisor 的 `loadUserName` 调用；保留项目名、简介、部门、经费、时间映射 |
| `service/impl/ApplyServiceImpl.java` | `applyFormContext` 删除 `setCategory/setAdvisorId/setAdvisorName`；列表/导出映射删除 category/advisorName；保留 leader、budget 等映射；标题生成保持现有逻辑 |
| `domain/ProjectApply.java` | 删除 `category`、`advisorId`、`advisorName` 字段；保留 `leaderId/leaderName` 等兼容列；`memberJson` 如无引用可后续清理 |
| `domain/vo/ApplyVO.java` | 删除 `category`、`advisorId`、`advisorName` |
| `domain/vo/ApplyExportVO.java` | 删除 `category`、`advisorName`，同步调整导出列 |
| `resources/mapper/apply/ProjectApplyMapper.xml` | 删除 `category`、`advisor_id`、`advisor_name` 查询/写入列；确认动态表单字段 `form_data/title/type_code/post_sync_*` 不受影响 |
| `remote/dto/ApplyToProjectDTO.java` | 删除 `category`、`advisorId`、`advisorName` |
| `service/impl/ProjectSyncServiceImpl.java` | `buildDto` 删除 category/advisor 透传；保留 projectName、description、leader、college、budget、beginTime、endTime |
| `domain/dto/ApplySubmitDTO.java` | `counselorId/collegeLeaderId/schoolLeaderId` 保持 deprecated 兼容，不要求前端传；`ApplyApprovalService` 不依赖这些字段 |

#### 4.1.3 审批流与预算申报不动点

- `ApproverResolver` 继续按 `pmhub_approval_flow_node` 配置解析 `PROJECT_APPLY` / `BUDGET_APPLY` 审批人。
- `PostActionServiceImpl` 继续按 `post_action` 分发 `CREATE_PROJECT` / `UPDATE_PROJECT_BUDGET`。
- `ProjectBudgetAdjustService`、`pmhub_project_budget_adjust`、预算详情 `budgetAdjust` 展示保持不变。
- `ApplyServiceImpl` 中 `bizProjectId/bizProjectName`、预算列表统计、`budgetAdjust` 查询逻辑保持不变。

### 4.2 `pmhub-project` 项目服务

| 文件 | 改动 |
| --- | --- |
| `controller/ProjectController.java` | 删除 `POST /project/add` 方法及无用导入 |
| `service/ProjectService.java` | 删除 `saveProject(Project)` 声明 |
| `service/impl/ProjectServiceImpl.java` | 删除 `saveProject` 实现；删除 `detail` 中 templateCode 默认 GENERAL、`projectType == 1` 私有项目校验、`projectTypeName` 赋值；`doCreateFromApply` 删除 category/advisor/type 赋值及 advisor 成员创建；保留 budget、leader、college、项目编号生成、五阶段创建、负责人成员创建；`editProject` 删除 budget/prefix/templateCode/category/projectType/type/advisor 更新分支，仅保留基础编辑字段 |
| `domain/Project.java` | 删除 `category`、`templateCode`、`type`、`advisorId`、`advisorName` 字段；`prefix` 保留但不暴露表单 |
| `domain/dto/ApplyToProjectDTO.java` | 删除 `category`、`advisorId`、`advisorName` |
| `domain/vo/project/ProjectResVO.java` | 删除 `category`、`templateCode`、`advisorName`、`projectType`、`projectTypeName` 字段及 getter/setter |
| `domain/vo/project/ProjectReqVO.java` | 删除 `projectType` 筛选字段及 getter/setter |
| `resources/mapper/ProjectMapper.xml` | 删除 `p.category`、`p.template_code`、`p.advisor_name`、`p.type as projectType` 查询列；删除 `data.projectType` 对应 `and p.type = #{data.projectType}` 条件；检查 detail/list/统计/导出等全部 SQL |
| `domain/vo/ledger/LedgerExportVO.java`、`LedgerItemVO.java` | 删除 `category` 字段，台账导出和列表不再输出类别 |
| `service/impl/ProjectLedgerServiceImpl.java` | 删除台账行/详情的 category 映射 |
| `service/impl/ExpenseServiceImpl.java` | 保留历史 `advisor_id` 兼容查询即可；新项目不写 advisor，支出权限走负责人/成员/部门 |
| `async/ProjectExportAsyncExecutor.java`、`async/AsyncTaskServiceImpl.java` | 删除 `projectType` 查询参数/筛选透传，避免列表无筛选项但导出仍读错位字段 |
| `service/impl/ProjectTaskServiceImpl.java` | 确认 `prefix` 为空时回退 `projectCode`，工作项编号格式不乱 |

## 5. 前端改造清单

### 5.1 申报页面（动态表单架构）

| 文件 | 改动 |
| --- | --- |
| `pages/Apply.jsx` | **不要硬编码字段**。读取 `sp.get('new')` 和 `sp.get('type')`：`new=1` 时打开新建弹窗，若 `type=PROJECT_APPLY` 则自动选中 `PROJECT_APPLY`；保留原有通用「发起申报」按钮和审批类型选择（`BUDGET_APPLY` 等其他类型走通用入口） |
| `pages/Apply.jsx` | 选中 `PROJECT_APPLY` 时，在弹窗内只读展示「项目负责人：当前登录人昵称」（取 `useAuthStore` 的 `user.nickName`），不加入 `formData`；编辑草稿时展示 `editing.leaderName` 或当前登录人 |
| `pages/Apply.jsx` | `handleFieldChange` 目前仅处理 `optionSource === 'PROJECT'` 自动带项目名，保持不动；`PROJECT_APPLY` 不再有旧字段需要特殊处理 |
| `components/apply/DynamicForm.jsx` | 增加 `optionSource === 'DEPT'` 分支：通过 `useDeptOptions()` 或 `/system/dept/list`/对普通用户可用的部门树接口加载真实部门，生成 `{label, value: String(deptId)}` 选项；部门字段受控值用字符串，兼容 schema |
| `components/apply/formSchema.js` | `validateSchemaDraft` 允许 `optionSource === 'DEPT'` 且 `options` 为空；`validateDynamicForm` 对 `optionSource` 字段不做静态选项匹配 |
| `components/apply/FormDesigner.jsx` | 检查 `optionSource` 配置区域和提示文案，内置类型只读不受影响 |
| `pages/ApplyDetail.jsx` | 动态 schema 会按快照渲染申报信息；为 `PROJECT_APPLY` 固定增加只读展示项「项目负责人」(`data.leaderName`)，不依赖 schema；删除无快照兜底里的「项目类别」`InfoItem`；保留预算申报「预算落地」整块逻辑不动 |
| `pages/ApplyDetail.jsx` | 不再有 counselor/advisor 相关编辑逻辑；当前提交已经传 `{}`，无需恢复初审人选择 |

### 5.2 项目入口与项目域

| 文件 | 改动 |
| --- | --- |
| `pages/Projects.jsx` | 所有「新建项目」改为「去申报新建项目」，跳转 `/apply?new=1&type=PROJECT_APPLY`；删除项目模板列、`templateOf`/`PROJECT_TEMPLATES`、项目类型筛选 `PROJECT_TYPES`/`filters.projectType`、自身 `?new=1` 新建抽屉逻辑；编辑入口仍打开 `ProjectFormDrawer`（编辑模式） |
| `pages/Workbench.jsx` | 所有「新建项目」按钮改为「去申报新建项目」，跳转 `/apply?new=1&type=PROJECT_APPLY` |
| `pages/project/ProjectFormDrawer.jsx` | 只保留编辑模式，标题固定「项目设置/编辑项目」；删除编号前缀、项目类型 `projectType`、项目模板 `templateCode`、模板展示；保留项目名称、承担部门（真实部门下拉）、起止时间、执行阶段、简介；提交只调用 `projectEditApi` |
| `pages/project/ProjectOverview.jsx` | 删除项目类别、项目模板展示项及 `templateOf` 导入 |
| `pages/project/ProjectLedgerPanel.jsx` | 删除「项目类别」SummaryItem |
| `pages/Ledger.jsx` | 删除台账「类别」列 |
| `lib/backendAdapter.js` | 删除项目映射中的 `category`、`templateCode`、`projectType` |
| `lib/constants.js` | 删除 `PROJECT_TYPES`、`PROJECT_TEMPLATES`、`templateOf` |
| `api/project.js` | 删除 `projectAddApi` |

> `Apply.jsx` 列表/筛选已是通用的 `typeCode/status/keyword`，不再有项目类别列或类别筛选，不需要重复删除；`Apply` 的通用 `?new=1` 保留用于非项目申报类型。

## 6. 数据库变更

### 6.1 新增迁移脚本

新增 `sql/2026-12-24-remove-project-category-template-type.sql`，在既有脚本和 `2026-12-23-approval-refactor-stage1.sql` 之后执行。脚本包含两部分：

1. 更新内置 `PROJECT_APPLY` 的 `form_schema` 和名称说明；
2. 幂等删除废弃列。

```sql
USE `pmhub-workflow`;

-- 更新内置项目申报表单字段定义（内置类型页面只读，必须通过迁移更新）
UPDATE `pmhub_approval_flow`
SET flow_name = '项目申报审批流',
    status = 0,
    post_action = 'CREATE_PROJECT',
    built_in = 1,
    remark = '内置：审批通过后自动立项并初始化项目预算',
    form_schema = CAST('[
      {"key":"projectName","label":"项目名称","type":"input","required":true,"maxLength":200,"placeholder":"请输入项目名称"},
      {"key":"collegeId","label":"承担部门","type":"select","required":true,"optionSource":"DEPT","options":[],"placeholder":"请选择承担部门"},
      {"key":"beginTime","label":"计划开始日期","type":"date","required":true},
      {"key":"endTime","label":"计划结束日期","type":"date","required":true},
      {"key":"budget","label":"申请经费","type":"number","required":true,"placeholder":"单位：元"},
      {"key":"description","label":"项目简介","type":"textarea","required":false,"maxLength":2000},
      {"key":"attachments","label":"申报材料","type":"upload","required":false}
    ]' AS JSON),
    updated_by = 'migration',
    updated_time = NOW()
WHERE flow_key = 'PROJECT_APPLY';

-- 幂等删除项目侧废弃列
DROP PROCEDURE IF EXISTS `pmhub_drop_column_if_exists`;
DELIMITER $$
CREATE PROCEDURE `pmhub_drop_column_if_exists`(
    IN p_db VARCHAR(64),
    IN p_table VARCHAR(64),
    IN p_column VARCHAR(64)
)
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = p_db AND TABLE_NAME = p_table AND COLUMN_NAME = p_column
    ) THEN
        SET @pmhub_ddl = CONCAT('ALTER TABLE `', p_db, '`.`', p_table, '` DROP COLUMN `', p_column, '`');
        PREPARE pmhub_stmt FROM @pmhub_ddl;
        EXECUTE pmhub_stmt;
        DEALLOCATE PREPARE pmhub_stmt;
    END IF;
END$$
DELIMITER ;

CALL `pmhub_drop_column_if_exists`('pmhub-project', 'pmhub_project', 'category');
CALL `pmhub_drop_column_if_exists`('pmhub-project', 'pmhub_project', 'template_code');
CALL `pmhub_drop_column_if_exists`('pmhub-project', 'pmhub_project', 'type');
CALL `pmhub_drop_column_if_exists`('pmhub-workflow', 'pmhub_apply', 'category');
DROP PROCEDURE IF EXISTS `pmhub_drop_column_if_exists`;
```

### 6.2 字段处理说明

- 必须删除：`pmhub_project.category`、`pmhub_project.template_code`、`pmhub_project.type`、`pmhub_apply.category`。
- 必须更新配置：`pmhub_approval_flow` 中 `flow_key = 'PROJECT_APPLY'` 的 `form_schema`。
- `BUDGET_APPLY` 的 `form_schema/post_action/post_config` 不改，避免影响预算申报。
- 暂不删除、保留历史兼容列：
  - `pmhub_project.prefix`：工作项编号回退依赖；新建不再从表单接收。
  - `pmhub_project.advisor_id/advisor_name`、`pmhub_apply.advisor_id/advisor_name`：历史数据兼容，新代码不再写入和展示。
- 不允许误删：文件中心 `category`、`pmhub_review_item.category`。
- 迁移顺序说明：`2026-12-23-approval-refactor-stage1.sql` 内含旧版 `PROJECT_APPLY` schema 初始化，新脚本必须在其后执行；如后续重新执行 stage1，需要再执行本脚本覆盖 `form_schema`。不要修改已执行过的历史迁移脚本。
- 历史已提交单据的 `form_schema_snapshot` 保留原样，详情按快照展示；新发起和新草稿使用新 schema。如需清理在途草稿中的旧快照字段，另出数据脚本处理。

## 7. 兼容性与风险

1. **动态表单快照**：历史申报单已保存的 `form_schema_snapshot` 可能仍含类别、指导教师；本次不强制回改历史快照，避免破坏在途审批留痕。
2. **旧草稿保存**：`ApplyFormService.legacyFormData` 不再回填 category/advisor；旧草稿没有 `form_data` 时只回填项目名称、部门、经费、时间、简介、附件。旧草稿提交时按快照 schema 校验，若快照仍含 category/advisor 且被删除字段为空，可能校验失败；实施时需用 SQL 或兼容逻辑将草稿/驳回单据切换到新 schema，或确认历史草稿数量可忽略。
3. **部门动态下拉权限**：`/system/dept/list` 对部分普通角色可能无权限，前端需要确认普通用户可用 `/system/user/deptTree` 或内部部门接口；后端解析 `collegeName` 也需使用同一部门目录，不能继续用登录人部门兜底。
4. **普通用户部门展示**：如果普通用户没有部门列表权限，需要给系统服务补充当前用户可访问的部门树接口，或复用已有 `userDeptTreeApi`；不能恢复写死部门选项。
5. **预算申报回归**：`BUDGET_APPLY` 与 `PROJECT_APPLY` 共用 `ApplyFormService`，清理兼容列时必须只改 `PROJECT_APPLY` 分支，`validateBudget`、`PostActionServiceImpl`、`ProjectBudgetAdjustServiceImpl` 不动。
6. **审批人解析**：固定流程配置不依赖 `counselorId`，但需确认 `PROJECT_APPLY` 各节点角色/指定人员在本地库配置齐全；`management`、`finance` 角色启停和权限按 `2026-12-23-approval-refactor-stage3-role-fix.sql` 保持可用。
7. **项目导出**：清理 `ProjectReqVO.projectType` 时同步清理 `ProjectExportAsyncExecutor`、`AsyncTaskServiceImpl` 的参数透传，避免项目列表无筛选但导出仍请求旧参数。
8. **外部调用**：删除 `/project/add` 前确认无脚本、定时任务、其他服务调用。

## 8. 单元测试与验证计划

### 8.1 后端测试

- `ApplyFormService`：
  - 新 `PROJECT_APPLY` schema 保存草稿：项目名称缺失报错，其他字段不全保存成功；填写 category/advisor 等未知字段被拒绝；
  - 提交校验：缺承担部门、缺起止时间、结束早于开始、申请经费空/0/负/超过两位小数均失败；
  - `budget`/`collegeId`/`beginTime`/`endTime` 正确映射兼容列；`collegeName` 按选中的部门 ID 解析；
  - `BUDGET_APPLY` 原有 `validateBudget` 校验和金额标准化测试保持通过。
- `ApplyServiceImpl`：
  - 新建 `PROJECT_APPLY` 草稿写入当前登录人 `leaderId/leaderName`，不写 category/advisor；
  - 编辑草稿不覆盖原负责人；
  - 列表/导出不返回 category/advisorName。
- `ProjectSyncServiceImpl`：
  - `buildDto` 正确透传 budget、leader、college、时间、description，不含 category/advisor；
  - 非 `CREATE_PROJECT` 类型（如 `BUDGET_APPLY`）不触发立项。
- `PostActionServiceImpl` / `ProjectBudgetAdjustServiceImpl`：
  - 原有预算追加测试保持通过，确认 `BUDGET_APPLY` 审批通过后项目预算累加且写调整记录。
- `ProjectServiceImpl`：
  - `createFromApply` 生成项目编号、写 budget、负责人成员、五阶段，不写 category/template/type/advisor；
  - 重复 applyNo 幂等；
  - detail/list 不返回 category/templateCode/projectType/projectTypeName，detail 不做 type=1 私有校验；
  - `editProject` 不修改 budget/prefix/template/category/projectType/type/advisor。

### 8.2 构建与冒烟

1. 本机 MySQL 按顺序执行既有脚本 → `2026-12-23-approval-refactor-stage1.sql` → `2026-12-24-remove-project-category-template-type.sql`，确认 `pmhub_project` 的 3 列和 `pmhub_apply.category` 已删除、`PROJECT_APPLY.form_schema` 为新 7 字段；重复执行本迁移脚本不报错。
2. 后端编译：`mvn -o -q -pl pmhub-modules/pmhub-project,pmhub-modules/pmhub-workflow -am -DskipTests compile`。
3. 前端构建：`cd C:\pmhub\pmhub-web && npm run build`。
4. 启动后端网关及 project 6806、workflow 6808、前端 8081，账号 `admin / 123456`。

### 8.3 浏览器真实路径验收

1. 项目管理页/工作台只看到「去申报新建项目」，点击跳 `/apply?new=1&type=PROJECT_APPLY`，自动选中「项目申报审批流」并打开弹窗。
2. 弹窗只展示最终 7 个字段：项目名称、承担部门（真实部门下拉）、起止日期、申请经费、项目简介、申报材料；上方/旁边只读展示「项目负责人：当前登录人」。
3. 保存草稿：只有项目名称时可保存；提交时缺承担部门、缺日期、经费 <= 0 被拦截并提示中文错误。
4. 正常提交 `PROJECT_APPLY`，走固定审批流（不选初审人），审批通过后项目自动立项，项目列表/台账/概览可见，预算等于申请经费，无类别/模板/项目类型展示。
5. 从申报记录点击「发起申报」选择「预算申报审批流」，选择刚立项项目并提交预算金额；审批通过后项目预算增加，详情「预算落地」显示调整前后金额，`pmhub_project_budget_adjust` 有记录。
6. 项目设置编辑无法修改预算、编号前缀、项目类型、项目模板、类别；项目列表无「项目类型」筛选。
7. `/project/add` 不可用；页面无「新建项目」旧入口、无 `category/advisor/template` 残留展示。
8. 浏览器控制台和接口无本次改造引入的报错；保留截图或 DOM/接口验证结论。

## 9. 实施顺序

1. 阶段 0：确认 `PROJECT_APPLY` / `BUDGET_APPLY` 流程节点、部门接口、旧草稿快照处理口径。
2. 阶段 1：执行/编写 `2026-12-24-remove-project-category-template-type.sql`（更新 schema + 删列）。
3. 阶段 2：workflow 动态表单能力（DEPT、项目专属校验）+ 兼容层字段清理；保持 BUDGET_APPLY 链路不动。
4. 阶段 3：project 删除 `/project/add`、`saveProject`，清理 category/template/type/advisor 及异步导出。
5. 阶段 4：前端动态表单/入口/详情改造（`/apply?new=1&type=PROJECT_APPLY`、DEPT、负责人只读、详情兜底清理）。
6. 阶段 5：前端项目域清理（Projects、Workbench、ProjectFormDrawer、概览、台账、常量、适配层、API）。
7. 阶段 6：单测 + 后端编译 + 前端构建；特别回归 BUDGET_APPLY。
8. 阶段 7：浏览器全路径验收（项目申报立项 + 预算申报追加预算）。
9. 阶段 8：残留扫描与交付自查。

## 10. 待确认边界

- 历史草稿/驳回单据的 `form_schema_snapshot` 是否统一刷新为新 schema；若数据量少，可出一次性 SQL 更新，若需保留原快照则新流程只对新单据生效。
- 普通用户的部门下拉接口选型：优先复用已有 `userDeptTreeApi` / 新增内部部门目录查询，确保没有 `/system/dept/list` 权限的用户也能正常选部门。
- 历史 `advisor_id/advisor_name` 列是否在后续版本彻底清理；本期保留数据库列，不再写入和展示。

## 11. 实施结果与偏差记录（2026-12-24）

### 11.1 已完成范围

- 数据库：执行 `sql/2026-12-24-remove-project-category-template-type.sql`（已执行两次验证幂等）；`PROJECT_APPLY.form_schema` 更新为 7 字段：`projectName`、`collegeId`（`optionSource=DEPT`、`options=[]`）、`beginTime`、`endTime`、`budget`、`description`、`attachments`；删除 `pmhub_project.category/template_code/type`、`pmhub_apply.category`；`BUDGET_APPLY` 未改动。
- workflow：`FormSchemaValidator` 支持 `DEPT` 且拒绝动态选项配静态 options；新增 `GET /workflow/approval-flow/dept-options`（复用启用用户真实部门目录，返回 `ApprovalDeptOptionVO`）；`ApplyFormService` 增加项目草稿/提交专属校验、真实部门目录校验与 `collegeName` 解析、远程目录失败处理；清理 `category/advisor` 映射；保留 `BUDGET_APPLY` 校验与后置动作。
- project：删除 `POST /project/add`、`ProjectService.saveProject` 及实现；detail/edit/自动立项/Mapper/台账/导出清理 category/template/type/advisor；自动立项保留预算、负责人成员、五阶段、编号生成、基础字段写入；`editProject` 仅更新基础字段。
- 前端：`/apply?new=1&type=PROJECT_APPLY` 自动打开弹窗并预选；`DynamicForm` 支持 `DEPT` 真实部门下拉；`PROJECT_APPLY` 弹窗 7 字段 + 项目负责人只读展示（当前登录人/草稿 `leaderName`，不进 formData）；`ApplyDetail` 固定展示负责人、保留预算落地区块；`Projects`/`Workbench` 仅保留「去申报新建项目」；`ProjectFormDrawer` 重写为仅编辑项目设置；概览/台账/适配层/常量/API 清理旧字段；`mock/data.js` 项目 category 已清理。
- 测试与构建：workflow 168 tests 全部通过；project 排除既有 `AsyncTaskEngineTest` 后 170 tests 全部通过；两模块编译/打包成功；前端 `npm run build` 成功。
- 浏览器验收：admin 走通「去申报新建项目 → 7 字段提交 → 审批 → 自动立项项目 A（预算 8000）→ 预算申报 500 → 审批 → 项目预算 8500 + 调整记录落库」；预算申报详情「预算落地」与项目概览/台账展示正确；`POST /project/add` 404，`POST /project/edit` 无法篡改预算/编号前缀/类型/类别/模板。

### 11.2 实际偏差

1. `Project` 保留 `advisorId` 历史兼容字段（不写入、不展示、编辑不接收），供既有 `ProjectAccessGuard`/`ProjectLedgerServiceImpl`/`ProjectTaskServiceImpl` 编译与运行；数据库 `pmhub_project.advisor_id/advisor_name`、`prefix` 保留历史列。
2. 部门下拉由新增 `/workflow/approval-flow/dept-options` 提供，不走可能 403 的 `/system/dept/list`。
3. `ApplyServiceImpl`、`ProjectSyncServiceImpl`、`ProjectServiceImpl` 的自动立项/编辑白名单未新增独立 Mock 单测，改由真实浏览器 + 接口 + 数据库验收覆盖；`ApplyFormServiceTest`、`FormSchemaValidatorTest` 已补充项目专属校验用例。
4. project 模块 `AsyncTaskEngineTest` 4 个失败为既有问题（Redis/DB 去重测试，与本次无关），未修改无关测试。
5. 阶段 7 页面操作无报错、接口正常，但未单独导出浏览器 dev 控制台日志；测试验收数据已写入本地开发库（非生产）。
6. `PROJECT_APPLY` 当前本地审批流仍为既有 4 节点会签（19 次通过），`BUDGET_APPLY` 为 3 节点（5 次通过），本次未改节点配置。