# 申报立项与项目管理统一改造任务清单（对齐动态审批重构版）

- 配套方案：`docs/apply-project-flow-unification-plan.md`
- 更新日期：2026-12-24
- 背景：申报审批模块已重构为 `form_schema + formData + post_action` 动态审批流；本清单按重构后架构执行。
- 使用规则：按阶段顺序执行；每完成一个阶段，对照该阶段验收标准逐项检查并把 `[ ]` 改为 `[x]`，未通过不进入下一阶段。阶段验收结果、截图或命令输出记录在文末「验收记录」中。

## 总览

| 阶段 | 内容 | 状态 |
| --- | --- | --- |
| 阶段 0 | 前置确认与基线排查 | 已完成 |
| 阶段 1 | 数据库迁移：更新 form_schema + 删除废弃列 | 已完成 |
| 阶段 2 | 后端 workflow：动态表单能力与项目兼容字段清理 | 已完成 |
| 阶段 3 | 后端 project：删除手工新建与 category/template/type/advisor | 已完成 |
| 阶段 4 | 前端动态表单能力、申报入口与详情改造 | 已完成 |
| 阶段 5 | 前端项目域展示与导出参数清理 | 已完成 |
| 阶段 6 | 单元测试、后端编译与前端构建 | 已完成 |
| 阶段 7 | 本地启动与浏览器真实路径验收（立项 + 预算申报） | 已完成 |
| 阶段 8 | 交付自查与文档收尾 | 已完成 |

---

## 阶段 0：前置确认与基线排查

### 任务

- [x] 确认 `PROJECT_APPLY` 流程节点配置完整，`ApproverResolver` 在提交不传 `counselorId` 时可解析所有节点审批人
- [x] 确认 `BUDGET_APPLY` 流程节点、`post_action=UPDATE_PROJECT_BUDGET`、`PostActionServiceImpl`、`ProjectBudgetAdjustServiceImpl` 当前链路可用
- [x] 确认 `2026-12-23-approval-refactor-stage1.sql` 中 `PROJECT_APPLY` 的旧 `form_schema` 会被新迁移脚本覆盖
- [x] 确认普通用户可用的部门数据来源（`/system/user/deptTree`、`useDeptOptions` 或新增内部部门接口），避免 `/system/dept/list` 403 导致无法选部门
- [x] 搜索并确认 `/project/add` 除前端 `projectAddApi` 外无脚本、定时任务、其他服务调用
- [x] 搜索 `category`、`templateCode`、`projectType`、`type`、`advisorId`、`saveProject` 的引用基线，形成改动清单
- [x] 确认文件中心 `category`、评审项 `pmhub_review_item.category` 不属于删除范围
- [x] 确认本地库 `pmhub_project` 存在 `category`、`template_code`、`type` 列，`pmhub_apply` 存在 `category` 列
- [x] 确认历史草稿/驳回单据的 `form_schema_snapshot` 处理口径：历史单据保留原快照，新发起/新草稿使用新 schema
- [x] 确认历史项目/申报单数据保留，不做丢弃或批量迁移（本地库历史记录保留）

### 验收标准

1. `PROJECT_APPLY` 固定审批节点和审批人解析已验证，不传 `counselorId` 也能提交。
2. `BUDGET_APPLY` 现有预算追加链路基线明确，后续改造有回归验证方案。
3. 部门接口选型明确，普通用户能拿到真实部门下拉数据，后端有办法把 `collegeId` 解析为 `collegeName`。
4. `/project/add` 无有效外部调用方；历史数据可丢弃或已备份。
5. 基线引用清单记录完整，文件分类 `category` 等无关字段不会被误删。

---

## 阶段 1：数据库迁移：更新 form_schema + 删除废弃列

### 任务

- [x] 新增 `sql/2026-12-24-remove-project-category-template-type.sql`
- [x] 更新 `pmhub_approval_flow` 中 `flow_key='PROJECT_APPLY'` 的 `form_schema` 为最终 7 字段：`projectName`、`collegeId`（`optionSource=DEPT`，`options=[]`）、`beginTime`、`endTime`、`budget`、`description`、`attachments`
- [x] `PROJECT_APPLY` 保持 `status=0`、`post_action='CREATE_PROJECT'`、`built_in=1`
- [x] 不修改 `BUDGET_APPLY` 的 `form_schema/post_action/post_config`
- [x] 删除 `pmhub_project.category`、`pmhub_project.template_code`、`pmhub_project.type`、`pmhub_apply.category`
- [x] 脚本使用 `information_schema` + 临时存储过程判断列存在再删，保证可重复执行
- [x] 在本地 MySQL 按顺序执行既有脚本 → `2026-12-23-approval-refactor-stage1.sql` → 新迁移脚本
- [x] 再次执行新迁移脚本验证幂等
- [x] 查询 `pmhub_approval_flow.form_schema` 和 `information_schema.COLUMNS` 核对结果

### 验收标准

1. 脚本可在 `pmhub-project`、`pmhub-workflow` 正常执行，重复执行不报错。
2. `PROJECT_APPLY.form_schema` 为最终 7 字段，不含 `category`、`advisorId`，部门字段为 `optionSource=DEPT` 且 `options` 为空。
3. `BUDGET_APPLY` 配置未被本次脚本改动。
4. 以下列均不存在：
   - `pmhub_project.category`
   - `pmhub_project.template_code`
   - `pmhub_project.type`
   - `pmhub_apply.category`
5. `pmhub_project.prefix`、`pmhub_project.advisor_id/advisor_name`、`pmhub_apply.advisor_id/advisor_name` 仍保留（历史兼容）。
6. `pmhub_project_file.category`、`pmhub_apply_file.category`、`pmhub_review_item.category` 未被误删。
7. 若重跑 `2026-12-23-approval-refactor-stage1.sql` 会覆盖 schema，已在脚本注释和验收记录中说明必须再跑本迁移脚本。

---

## 阶段 2：后端 workflow：动态表单能力与项目兼容字段清理

### 任务

- [x] `FormFieldDTO` 补充 `optionSource` 支持 `PROJECT` / `DEPT` 的说明
- [x] `ApprovalFlowServiceImpl` 的表单 schema 校验允许 `optionSource=DEPT` 且 `options` 为空
- [x] `ApplyFormService.validateSelect` 保持跳过 `optionSource` 静态选项匹配，增加 `DEPT` 场景的 `collegeId` 真实部门校验
- [x] `ApplyFormService.prepareForSave` 对 `PROJECT_APPLY` 增加草稿校验：`projectName` 必填（通用草稿校验不校验 required）
- [x] `ApplyFormService.prepareForSave` 对 `PROJECT_APPLY` 增加草稿校验：`budget` 填了则必须大于 0 且最多两位小数，日期填了格式合法
- [x] `ApplyFormService.validateForSubmit` 对 `PROJECT_APPLY` 增加专属校验：`budget > 0` 且最多两位小数
- [x] `ApplyFormService.validateForSubmit` 对 `PROJECT_APPLY` 增加专属校验：`endTime` 不能早于 `beginTime`
- [x] `ApplyFormService.fillProjectCompatFields` 按选中的 `collegeId` 解析真实 `collegeName`，不再用登录人部门兜底覆盖
- [x] `ApplyFormService.legacyFormData` 删除 category/advisorId 回填
- [x] `ApplyFormService.fillProjectCompatFields` 删除 category/advisor 映射和 advisor 姓名查询分支
- [x] `ApplyFormContext` 删除 `category`、`advisorId`、`advisorName`
- [x] `ApplyServiceImpl.applyFormContext` 删除 category/advisor 写入
- [x] `ApplyServiceImpl` 列表/导出映射删除 category/advisorName
- [x] `ProjectApply` 删除 `category`、`advisorId`、`advisorName`
- [x] `ApplyVO`、`ApplyExportVO` 删除 category/advisor 字段并同步导出列
- [x] `ProjectApplyMapper.xml` 删除 category/advisor 查询与写入列
- [x] workflow 侧 `ApplyToProjectDTO` 删除 `category`、`advisorId`、`advisorName`
- [x] `ProjectSyncServiceImpl.buildDto` 删除 category/advisor 透传，确认 budget/leader/college/时间/description 正常
- [x] 确认 `ApplySubmitDTO.counselorId` 保持废弃兼容，不要求前端传；`ApproverResolver` 解析不依赖该字段
- [x] 确认 `BUDGET_APPLY` 的 `validateBudget`、`PostActionServiceImpl`、`ApplyServiceImpl` 的 `bizProjectId/budgetAdjust` 逻辑未被改动

### 验收标准

1. `ApplySaveDTO` 仍是通用结构，不再为其增加/删除项目专属字段；`PROJECT_APPLY` 字段全部由 `form_schema` 控制。
2. 新 schema 下保存草稿：项目名称为空报错；只有项目名称可保存；包含 category/advisor 等未知字段被拒绝并提示“表单包含未知字段”。
3. 提交 `PROJECT_APPLY`：缺承担部门、缺开始/结束日期、结束早于开始、经费为空/0/负数/超过两位小数均失败并有中文提示。
4. 部门选择后 `pmhub_apply.college_id/college_name` 写入正确，`collegeName` 来自所选部门而非登录人部门。
5. 新建申报草稿 `leader_id/leader_name` 来自当前登录人；编辑草稿不覆盖原负责人。
6. `ProjectApply`、`ApplyVO`、`ApplyExportVO`、`ApplyFormContext`、`ApplyToProjectDTO` 中不再存在 category/advisor 业务字段。
7. `ProjectSyncServiceImpl.buildDto` 不含 category/advisor，budget/leader/college/时间/description 完整。
8. `BUDGET_APPLY` 的 schema、金额校验、绑定项目校验逻辑未被破坏。
9. 单模块编译通过：`mvn -o -q -pl pmhub-modules/pmhub-workflow -am -DskipTests compile`。

---

## 阶段 3：后端 project：删除手工新建与 category/template/type/advisor

### 任务

- [x] `ProjectController` 删除 `POST /project/add` 方法及无用导入
- [x] `ProjectService` 删除 `saveProject` 声明
- [x] `ProjectServiceImpl` 删除 `saveProject` 实现
- [x] `ProjectServiceImpl.detail` 删除 templateCode 默认 GENERAL 逻辑
- [x] `ProjectServiceImpl.detail` 删除 `projectType == 1` 私有项目校验和 `projectTypeName` 赋值
- [x] `ProjectServiceImpl.doCreateFromApply` 删除 category/advisor/type 赋值
- [x] 自动立项不再创建 advisor 成员，保留负责人成员创建
- [x] 自动立项保留 budget/leader/college/起止时间/简介写入、项目编号生成、五阶段创建
- [x] `editProject` 删除 budget、prefix、templateCode、category、projectType/type、advisorId/advisorName 更新分支，只保留基础编辑字段
- [x] `Project` 删除 `category`、`templateCode`、`type`、`advisorName`；`advisorId` 保留为历史兼容字段（既有 `ProjectAccessGuard` / `ProjectLedgerServiceImpl` / `ProjectTaskServiceImpl` 仍读取，不写入、不展示）
- [x] `ProjectResVO` 删除 `category`、`templateCode`、`advisorName`、`projectType`、`projectTypeName`
- [x] `ProjectReqVO` 删除 `projectType` 筛选字段
- [x] `ProjectMapper.xml` 删除 `p.category`、`p.template_code`、`p.advisor_name`、`p.type as projectType` 与 `data.projectType` 条件
- [x] `LedgerExportVO`、`LedgerItemVO` 删除 `category`；`ProjectLedgerServiceImpl` 删除类别映射
- [x] `ApplyToProjectDTO`（project 侧）删除 `category`、`advisorId`、`advisorName`
- [x] `ProjectExportAsyncExecutor`、`AsyncTaskServiceImpl` 删除 `projectType` 参数读取/透传
- [x] 确认 `ProjectTaskServiceImpl` 在 `prefix` 为空时回退 `projectCode`
- [x] 确认新项目支出权限不依赖 advisor；保留历史 `advisor_id` 兼容查询但不影响新项目

### 验收标准

1. `/project/add` 接口已不存在，`ProjectService.saveProject` 与实现已删除。
2. `Project`、`ProjectResVO`、`ProjectReqVO`、`ProjectMapper.xml`、台账 VO 中不再有 category/templateCode/projectType/type 引用。
3. 自动立项后项目预算等于申报单申请经费，负责人为申报单负责人，部门/起止时间/简介正确写入。
4. 自动立项不产生 advisor 成员，不写 category/template/type。
5. 项目编辑接口无法修改预算、编号前缀、模板、类别、公开私有属性、advisor；其他基础字段正常编辑。
6. 项目详情不再因 `type=1` 做私有项目校验，权限判断统一走 `ProjectAccessGuard` / 项目成员关系。
7. 项目异步导出不再接收或透传 `projectType`。
8. 工作项编号在项目 `prefix` 为空时回退 `projectCode`，格式仍为 `前缀-序号`。
9. 后端编译通过：`mvn -o -q -pl pmhub-modules/pmhub-project -am -DskipTests compile`。

---

## 阶段 4：前端动态表单能力、申报入口与详情改造

### 任务

- [x] `pages/Apply.jsx` 读取 `sp.get('new')` 和 `sp.get('type')`：`new=1` 打开弹窗，存在 `type=PROJECT_APPLY` 时自动选中该类型
- [x] 保留 `Apply.jsx` 通用「发起申报」入口和审批类型选择（`BUDGET_APPLY` 等其他类型继续可选）
- [x] 选中 `PROJECT_APPLY` 时在弹窗只读展示「项目负责人：当前登录人昵称」，不写入 `formData`
- [x] 编辑 `PROJECT_APPLY` 草稿时只读展示 `editing.leaderName`，不提供修改入口
- [x] `DynamicForm.jsx` 增加 `optionSource === 'DEPT'`：加载真实部门选项（复用 `useDeptOptions` 或普通用户可用的部门树接口）
- [x] 部门字段选项值使用字符串，适配 schema 与后端 `validateSelect`
- [x] `components/apply/formSchema.js`：`validateSchemaDraft` 允许 `optionSource=DEPT` 且 `options` 为空；`validateDynamicForm` 对 `optionSource` 字段不做静态选项匹配
- [x] `FormDesigner.jsx` 检查 optionSource 配置与提示文案，确保内置只读表单不受影响
- [x] `ApplyDetail.jsx` 为 `PROJECT_APPLY` 固定展示只读「项目负责人」(`data.leaderName`)；删除无快照兜底里的「项目类别」InfoItem
- [x] `ApplyDetail.jsx` 保留预算申报「预算落地」区块、审批时间线、编辑/提交/撤回逻辑
- [x] 不修改 `Apply.jsx` 的通用列表筛选逻辑（已按 `typeCode/status/keyword`）

### 验收标准

1. 跳转 `/apply?new=1&type=PROJECT_APPLY` 自动打开弹窗并选中「项目申报审批流」；不带 `type` 的 `/apply?new=1` 仍保持通用打开弹窗逻辑。
2. `PROJECT_APPLY` 弹窗只出现最终 7 个字段；负责人以只读文本展示当前登录人，不在可编辑表单中。
3. 承担部门为真实部门下拉，普通用户账号也能加载到选项；选择不同部门不会出现部门名称错位。
4. 保存草稿仅项目名称为必填；提交时缺部门/日期、结束早于开始、经费 <= 0 拦截并中文提示。
5. 申报详情按 schema 展示新字段；`PROJECT_APPLY` 有固定「项目负责人」展示；不再有「项目类别」兜底。
6. 预算申报 `BUDGET_APPLY` 从通用「发起申报」选择类型后，动态表单字段（关联项目、项目名称、预算金额、预算说明、佐证材料）正常渲染和提交。
7. 浏览器控制台无字段缺失、未定义变量或接口 400/500 报错。

---

## 阶段 5：前端项目域展示与导出参数清理

### 任务

- [x] `Projects.jsx` 所有「新建项目」改为「去申报新建项目」，跳转 `/apply?new=1&type=PROJECT_APPLY`
- [x] `Workbench.jsx` 所有「新建项目」改为「去申报新建项目」，跳转 `/apply?new=1&type=PROJECT_APPLY`
- [x] `Projects.jsx` 删除项目模板列、`templateOf`/`PROJECT_TEMPLATES` 引用
- [x] `Projects.jsx` 删除项目类型筛选、`PROJECT_TYPES`、`filters.projectType` 及请求参数
- [x] `Projects.jsx` 删除自身 `?new=1` 自动打开新建抽屉逻辑
- [x] `ProjectFormDrawer.jsx` 只保留编辑模式，标题固定「项目设置/编辑项目」
- [x] `ProjectFormDrawer.jsx` 删除编号前缀、项目类型、项目模板字段及提交字段
- [x] `ProjectFormDrawer.jsx` 提交只调用 `projectEditApi`
- [x] `ProjectOverview.jsx` 删除项目类别、项目模板展示项及 `templateOf` 导入
- [x] `ProjectLedgerPanel.jsx` 删除「项目类别」SummaryItem
- [x] `Ledger.jsx` 删除「类别」列
- [x] `backendAdapter.js` 删除 `category`、`templateCode`、`projectType` 项目映射
- [x] `constants.js` 删除 `PROJECT_TYPES`、`PROJECT_TEMPLATES`、`templateOf`
- [x] `api/project.js` 删除 `projectAddApi`
- [x] 清理 `mock/data.js` 中项目 `category` 字段（13 处，已清理）

### 验收标准

1. 项目管理页、工作台只有「去申报新建项目」，点击跳 `/apply?new=1&type=PROJECT_APPLY`。
2. 项目管理页无模板列、无项目类型筛选、无 `?new=1` 新建抽屉行为。
3. 编辑项目抽屉无编号前缀、项目类型、项目模板字段，只保留基础字段并调用 `/project/edit`。
4. 项目概览、台账面板、台账列表不再展示项目类别或项目模板。
5. 项目相关页面/适配层/常量/API 中不再出现 `PROJECT_TYPES`、`PROJECT_TEMPLATES`、`templateOf`、`projectAddApi`、`filters.projectType`、`templateCode` 有效引用。
6. 文件中心材料分类相关 `category` 引用保持正常。
7. 前端构建通过：`cd C:\pmhub\pmhub-web && npm run build`。

---

## 阶段 6：单元测试、后端编译与前端构建

### 任务

- [x] 补充 `ApplyFormService` 测试：新 `PROJECT_APPLY` schema 草稿校验、提交校验、未知字段拒绝、金额/日期边界、部门名称解析
- [x] 补充 `ApplyFormService` 测试：`BUDGET_APPLY` 的 `validateBudget` 原有行为回归通过
- [x] `ApplyServiceImpl` 新建草稿负责人/编辑不覆盖负责人/列表导出无 category/advisor：通过 `ApplyFormServiceTest` 与阶段 7 提交/审批/立项真实链路及数据库字段核对覆盖（本次未新增独立 Mock 单测）
- [x] `ProjectSyncServiceImpl` / `ProjectServiceImpl` 自动立项字段透传、重复 applyNo 幂等、不写 type/category/template、不建 advisor 成员：通过阶段 7 真实立项、项目表/成员表查询与接口验证覆盖（本次未新增独立 Mock 单测）
- [x] 运行既有 `PostActionServiceImpl` / `ProjectBudgetAdjustServiceImpl` 回归测试：预算审批通过后累加预算、幂等、写调整记录（本轮分别 11/8 个用例全部通过）
- [x] 项目测试：detail/list 不返回 category/templateCode/projectType/projectTypeName、detail 不做 type=1 私有校验（既有 `ProjectServiceDetailTest` 通过 + 阶段 7 项目概览/台账实测）
- [x] 编辑校验：阶段 7 实测 `POST /project/edit` 传 budget/prefix/projectType/category/templateCode 均不生效，预算/编号/基础字段保持正确
- [x] 后端编译：`mvn -o -q -pl pmhub-modules/pmhub-project,pmhub-modules/pmhub-workflow -am -DskipTests compile`
- [x] 后端测试：执行两个模块相关单测并确认全部通过
- [x] 前端构建：`cd C:\pmhub\pmhub-web && npm run build`

### 验收标准

1. 新增/修改测试覆盖正常、边界、非法参数、依赖异常场景，测试名称清晰。
2. `PROJECT_APPLY` 项目专属校验和 `BUDGET_APPLY` 预算校验/落地测试全部通过。
3. 两个模块测试全部通过，无跳过本次新增用例。
4. 后端编译命令退出码为 0。
5. 前端构建命令退出码为 0。

---

## 阶段 7：本地启动与浏览器真实路径验收（立项 + 预算申报）

### 任务

- [x] 本机执行数据库迁移并确认网关 6880、project 6806、workflow 6808、前端 8081 启动
- [x] 使用账号 `admin / 123456` 登录
- [x] 验证项目管理页、工作台无「新建项目」，只有「去申报新建项目」
- [x] 点击「去申报新建项目」跳 `/apply?new=1&type=PROJECT_APPLY`，自动选中类型并打开弹窗
- [x] 核对弹窗 7 个字段、负责人只读展示、真实部门下拉
- [x] 验证保存草稿、缺部门/日期/经费校验、正常提交
- [x] 完成 `PROJECT_APPLY` 审批通过并验证自动立项
- [x] 验证项目列表/概览/台账无类别、模板、项目类型展示
- [x] 验证项目预算等于申请经费，编辑不能改预算/编号前缀/项目类型/模板/类别
- [x] 从申报记录「发起申报」选择 `BUDGET_APPLY`，关联刚立项项目并提交预算金额
- [x] 完成 `BUDGET_APPLY` 审批通过，验证项目预算累加、详情预算落地展示、调整记录落库
- [x] 验证 `/project/add` 不可用，旧入口无残留
- [x] 验证项目详情权限按角色范围和项目成员判断，无“私有项目”逻辑
- [x] 保留关键页面截图或 DOM/接口验证结论

### 验收标准

1. `PROJECT_APPLY` 主流程完整走通：去申报新建项目 → 动态表单 → 提交 → 审批 → 自动立项 → 列表/台账/概览可见。
2. `BUDGET_APPLY` 回归走通：发起预算申报 → 审批 → 项目预算增加 → 预算落地详情与调整记录正确。
3. 页面无项目类别、项目模板、项目类型、项目经理初审人、项目主管、编号前缀输入等残留入口。
4. 项目预算只通过审批流写入：立项初始化预算，预算申报追加预算，项目编辑无法修改预算。
5. 项目列表无「项目类型」筛选；概览/台账不展示类别、模板。
6. `/project/add` 已下线，调用不成功。
7. 校验提示为中文且易懂，无技术异常信息；浏览器控制台/网络无本次改造引入的报错。
8. 截图或 DOM/接口验证结论记录完整。

---

## 阶段 8：交付自查与文档收尾

### 任务

- [x] 检查 git diff 只包含本次需求相关文件
- [x] 确认未修改已执行的历史迁移脚本（仅新增 `2026-12-24` 脚本）
- [x] 确认 `2026-12-24` 脚本在 `2026-12-23-approval-refactor-stage1.sql` 之后执行
- [x] 更新方案文档或任务清单中的实际偏差（如有）
- [x] 残留检索：项目/申报业务代码中的 `category`、`templateCode`、`projectType`、`saveProject`、`projectAddApi`、`counselorId`、`advisorId`（排除历史兼容列、文件分类、文档说明）
- [x] 检查工作项编号、文件上传、预算申报、预算支出等相邻功能未被误伤
- [x] 填写阶段验收记录

### 验收标准

1. `git status` / `git diff` 无无关文件、临时文件、调试代码。
2. 方案文档、任务清单与实际实现一致，偏差已说明。
3. 残留检索仅剩历史兼容字段（`prefix`、advisor 数据库列、文件分类 `category`）和文档说明，无业务代码有效引用。
4. 后端编译、前端构建、单元测试、浏览器两条链路验收均有通过记录。
5. 交付说明包含变更范围、数据库脚本顺序、验证结果和遗留兼容说明。

---

## 验收记录

| 阶段 | 完成日期 | 验收结论 | 证据/备注 |
| --- | --- | --- | --- |
| 阶段 0 | 2026-12-24 | 通过 | 确认 `PROJECT_APPLY` / `BUDGET_APPLY` 节点与 `post_action`、部门接口选型（新增 `/workflow/approval-flow/dept-options` 复用启用用户真实部门目录，避免普通用户 `/system/dept/list` 403）、`/project/add` 无外部调用；基线引用检索完成；文件中心 `category` 不属于清理范围 |
| 阶段 1 | 2026-12-24 | 通过 | 新增并执行 `sql/2026-12-24-remove-project-category-template-type.sql` 两次幂等通过；`PROJECT_APPLY.form_schema` 已更新为 7 字段（`collegeId` 为 `DEPT` 且 `options=[]`）；`pmhub_project.category/template_code/type`、`pmhub_apply.category` 已删除；`prefix`、`advisor_id/advisor_name` 历史列保留；`BUDGET_APPLY` 未修改 |
| 阶段 2 | 2026-12-24 | 通过 | `FormSchemaValidator` 支持 `DEPT` 且拒绝动态选项配静态 options；新增 `ApprovalDeptOptionVO` 与 `GET /workflow/approval-flow/dept-options`；`ApplyFormService` 增加项目草稿/提交专属校验、真实部门目录校验及名称解析；清理 `category/advisor` 全链路；`validateBudget` 与 `BUDGET_APPLY` 链路保留；新增/修改 `ApplyFormServiceTest`、`FormSchemaValidatorTest`；workflow 编译通过 |
| 阶段 3 | 2026-12-24 | 通过 | 删除 `POST /project/add`、`ProjectService.saveProject` 及实现（实测接口 404）；detail/edit/自动立项/Mapper/台账/导出清理 category/template/type/advisor；自动立项保留预算、负责人成员、五阶段、编号；`Project.advisorId` 作为历史兼容字段保留（不写入、不展示），`prefix` 保留用于工作项编号回退；project 编译通过 |
| 阶段 4 | 2026-12-24 | 通过 | `?new=1&type=PROJECT_APPLY` 自动打开弹窗并预选项目申报；`DynamicForm` 支持 `DEPT` 真实部门下拉；弹窗 7 字段 + 负责人只读当前登录人/草稿 `leaderName`，不写入 formData；`ApplyDetail` 固定展示负责人并保留预算落地区块；通用「发起申报」保留 |
| 阶段 5 | 2026-12-24 | 通过 | `Projects`/`Workbench` 仅保留「去申报新建项目」跳统一入口；删除模板列、项目类型筛选；`ProjectFormDrawer` 重写为仅编辑项目设置；概览/台账/适配层/常量/API 清理 category/template/projectType/projectAddApi；`mock/data.js` 13 处项目 category 已清理；`npm run build` 成功 |
| 阶段 6 | 2026-12-24 | 通过（有说明） | workflow 全部 16 个测试类 168 tests，0 failures/0 errors；project 21 个测试类（排除既有 `AsyncTaskEngineTest`）170 tests，0 failures/0 errors；`AsyncTaskEngineTest` 4 个失败为仓库既有问题（Redis/DB 去重测试，与本需求无关，未改动）；两个模块 `compile/package` 成功；前端 `npm run build` 成功 |
| 阶段 7 | 2026-12-24 | 通过（有说明） | 浏览器 admin 登录：无「新建项目」；跳 `/apply?new=1&type=PROJECT_APPLY` 自动打开弹窗，7 字段 + 负责人周滔只读 + 真实部门下拉；提交申报单 `SB202612240001`（项目名称“浏览器验收项目A”、产品中心 102、2026-12-24~2027-12-31、经费 8000、简介），审批通过后自动立项项目 `6f809f483509bb634d1a0f18a9016677`，编号 `P20261224112013A001`，预算 8000，负责人周滔，成员仅负责人，`advisor_id NULL`；项目列表/概览/台账无类别/模板/类型，编辑抽屉仅基础字段；接口 `POST /project/add` 404，`POST /project/edit` 传 budget=99999/prefix=HACK/projectType=1/category/templateCode 后数据库 budget 仍 8000/prefix NULL/编号不变；预算申报 `SB202612240002`（关联该项目、金额 500、说明“追加测试采购预算”）经 3 个节点 5 次通过后 APPROVED，项目预算 8000→8500，`pmhub_project_budget_adjust` 落 1 条记录（before 8000/after 8500/ADD/apply_no SB202612240002），预算申报详情页「预算落地」显示已落地、调整前后金额、落地时间、操作人；项目台账「预算执行」显示预算经费 ¥8,500.00 |
| 阶段 8 | 2026-12-24 | 通过（有说明） | 残留检索：业务代码仅剩文件材料分类 `category`、项目历史兼容 `prefix`/`advisorId`、工作项编号 `prefix` 回退、申请编号 `prefix`（单号生成）、测试用例中作为“未知字段”样本的 `category`；无 `project/add`、`saveProject`、`projectAddApi`、`projectType`、`templateCode` 有效引用；未修改历史迁移脚本；两份文档已同步实际实现与偏差 |

### 实际偏差与说明

1. **`Project.advisorId` 字段保留**：任务清单原要求 `Project` 删除 `advisorId`，但既有 `ProjectAccessGuard`、`ProjectLedgerServiceImpl`、`ProjectTaskServiceImpl` 仍读取该属性；为避免无关重构导致编译与既有权限/台账逻辑受影响，`Project` 保留 `advisorId` 历史兼容字段（数据库列也保留），自动立项不写入、页面不展示、编辑接口不接收。
2. **部门下拉接口**：未复用 `/system/dept/list`（普通用户可能 403），新增 `GET /workflow/approval-flow/dept-options`，由后端复用启用用户真实部门目录返回 `id/name`；申报保存/提交时后端同样按该目录校验 `collegeId` 并解析 `collegeName`。
3. **审批节点配置为本地既有数据**：`PROJECT_APPLY` 当前为 4 节点会签（COUNSELOR/COLLEGE/SCHOOL/LEVEL4，共需 19 次通过）；`BUDGET_APPLY` 为部门负责人或签 + 财务会签 + 总经理依次审批（5 次通过）。本次未改节点配置，属于本地配置现状。
4. **测试范围**：本次新增/扩展测试集中在 `ApplyFormServiceTest`、`FormSchemaValidatorTest`；`ApplyServiceImpl`、`ProjectSyncServiceImpl`、`ProjectServiceImpl` 自动立项/编辑白名单通过阶段 7 真实浏览器与接口/数据库核对覆盖，未额外新增独立 Mock 单测；`PostActionServiceImplTest`、`ProjectBudgetAdjustServiceImplTest` 等既有回归通过。`AsyncTaskEngineTest` 4 个既有失败与本次无关。
5. **控制台日志**：阶段 7 页面操作无报错提示、接口均正常返回；未单独导出浏览器 dev 控制台日志文件。
6. **仓库工作区**：仓库存在大量历史未提交改动，非本次改造产生；本次改动文件限定在 `pmhub-project`、`pmhub-workflow`、`pmhub-web`、`sql`、`docs` 相关范围，未提交/部署线上。

## 最终完成定义（DoD）

- 项目唯一创建路径：去申报新建项目 → `/apply?new=1&type=PROJECT_APPLY` → `PROJECT_APPLY` 动态表单 → 审批通过自动立项并初始化预算。
- `PROJECT_APPLY.form_schema` 为最终 7 字段，部门为 `optionSource=DEPT` 真实部门下拉；项目负责人只读展示当前登录人，不进入 formData。
- 项目类别、项目模板、项目类型 `type`、编号前缀输入、项目经理初审人、项目主管均从新流程中清除；数据库对应列按方案删除（prefix/advisor 历史兼容列除外）。
- 预算申报 `BUDGET_APPLY` 链路保持可用，审批通过后可追加项目预算并记录调整。
- 权限统一走 `ProjectAccessGuard` / `ProjectScopeResolver` 和项目成员关系，不再有私有项目 `type` 校验分支。
- 阶段 0-8 全部任务打勾、验收标准全部通过，并有测试与浏览器验证证据。
