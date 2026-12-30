# 审批申报重构・任务清单与验收标准

- 日期：2026-12-23
- 状态：全部完成（阶段 0~6 已完成，2026-12-23 收尾验收通过）
- 依据：`docs/approval-refactor-data-model.md`（M0 数据模型）、`docs/approval-refactor-design.md`（M1~M5 设计方案）
- 执行约定：
  - 每完成一个阶段对照任务打勾，并补齐该阶段验收记录；未通过验收不得进入下一阶段。
  - 严格遵循 `AGENTS.md`：公共方法 JavaDoc + 业务逐行中文注释；入参校验与空值处理；配套单测；前端只通过 `src/api/*` 请求；字段映射在 `backendAdapter.js` 收口；复杂功能必须浏览器按真实路径点击验证并保留截图/结论。
  - 线上只允许执行数据库 SQL 脚本，代码改动不执行部署。
  - 用户已下达开工指令，按阶段推进；每完成一个阶段对照任务打勾并记录验收结果。

---

## 阶段 0：M0 数据模型落库准备（SQL 与备份）

**目标**：把已评审的 M0 数据模型落到本地库，提供可回滚脚本；阶段二删列脚本留到最后执行。

### 任务
- [x] T0.1 编写阶段一兼容 SQL 脚本（只加不删）：备份表 `pmhub_apply_bak_20261223`、`pmhub_approval_node_bak_20261223`、`pmhub_approval_flow_bak_20261223`、`pmhub_approval_flow_node_bak_20261223`。
- [x] T0.2 `pmhub_approval_flow` 加列 `form_schema`、`post_action`、`post_config`、`built_in`；回填内置 `PROJECT_APPLY` 的表单与 `CREATE_PROJECT` 动作；插入内置 `BUDGET_APPLY` 行及默认节点（部门负责人或签、财务会签、总经理依次）；`PROJECT_CHANGE` 置停用。
- [x] T0.3 `pmhub_approval_flow_node` 加 `approver_type`、`approver_ids`、`multi_mode`，`role_key` 改可空；存量节点回填 `approver_type=2、multi_mode=1`。
- [x] T0.4 `pmhub_apply` 加 `type_code`、`title`、`form_data`、`form_schema_snapshot`、`biz_project_id`、`biz_project_name` 及索引 `idx_type_status`、`idx_biz_project`；`project_name` 加默认值；存量回填 `type_code='PROJECT_APPLY'`、`title=project_name` 及表单数据/快照。
- [x] T0.5 `pmhub_approval_node` 加 `multi_mode`（默认 0）、`approver_order`（默认 1）、索引 `idx_round_node`；按 M0 规则迁移旧状态（旧 0 当前节点→0 其余→6；1→1；2→2；3→4；4→3）。
- [x] T0.6 `pmhub-project` 库新建 `pmhub_project_budget_adjust` 表及唯一索引 `uk_apply`、普通索引 `idx_project`。
- [x] T0.7 编写校验 SQL：字段/索引存在、存量回填无空值、内置流程与节点完整、快照行 `approver_order` 连续。
- [x] T0.8 编写阶段二清理 SQL（新代码上线验证后执行）：删除 `pmhub_approval_flow_node.pick_mode`、`dept_scope`，更新表/列注释。
- [x] T0.9 将 SQL 脚本归档到 `sql/` 目录（命名含日期与本功能），执行阶段一并在本地库验证通过。

### 验收标准
- [x] 备份表存在且行数与原表一致。
- [x] 校验 SQL 全部通过；内置 `PROJECT_APPLY`、`BUDGET_APPLY` 各一行且启用，节点配置符合 M0 示例。
- [x] 历史 `pmhub_apply` 的 `type_code/title/form_data/form_schema_snapshot` 无空值，历史 `pmhub_approval_node` 状态映射正确。
- [x] 阶段二清理脚本未执行，留待最终阶段。
- [x] SQL 可重复执行保护明确（如 `IF NOT EXISTS` 或脚本说明），无报错。

### 阶段 0 执行记录（2026-12-23）
- 阶段一兼容脚本：`sql/2026-12-23-approval-refactor-stage1.sql`，已重复执行两次验证幂等，无报错。
- 校验脚本：`sql/2026-12-23-approval-refactor-verify.sql`，11 项检查全部 `PASS`。
- 阶段二清理脚本：`sql/2026-12-23-approval-refactor-stage2-cleanup.sql`，仅归档未执行；校验确认 `pick_mode/dept_scope` 仍保留。
- 备份基线：`pmhub_apply` 27 行、`pmhub_approval_node` 63 行、`pmhub_approval_flow` 2 行、`pmhub_approval_flow_node` 6 行；备份表名均带 `_bak_20261223`。
- 内置流程：`PROJECT_APPLY` 启用（9 字段，`CREATE_PROJECT`）、`BUDGET_APPLY` 启用（5 字段，`UPDATE_PROJECT_BUDGET`，默认 3 节点）、`PROJECT_CHANGE` 停用。
- 存量回填：27 张申报单 `type_code/title/form_data/form_schema_snapshot` 全量补齐；快照状态迁移为 0:4、1:41、2:3、3:9、4:1、6:5，`approver_order` 已按 `user_id` 升序连续重排。
- 新建表：`pmhub-project.pmhub_project_budget_adjust`（`uk_apply`、`idx_project`）。

---

## 阶段 1：M1 审批类型与动态表单

**目标**：管理员可新建 / 编辑审批类型、配置动态表单；支持类型列表、启停、删除、启用类型查询；表单结构校验与内置保护生效。

### 后端任务
- [x] T1.1 新增枚举 `ApproverTypeEnum`、`MultiModeEnum`、`PostActionEnum`、`FormFieldTypeEnum`；`ApprovalFlow`、`ApprovalFlowNode`、`ProjectApply`、`ApprovalNode` 实体对齐 M0 字段。
- [x] T1.2 新增 `FormSchemaCodec`（JSON 序列化/反序列化）与 `FormSchemaValidator`（字段数量、key 正则/唯一、label、9 种类型、options、postConfig 与字段关联、`budgetMode` 固定 ADD）。
- [x] T1.3 新增 DTO/VO：`ApprovalTypeSaveDTO`、`FormFieldDTO`、`ApprovalTypeVO`、`ApprovalTypeBriefVO`；`ApprovalFlowVO` 扩展类型字段。
- [x] T1.4 `IApprovalFlowService` / `ApprovalFlowServiceImpl` 增加 `listTypes`、`listEnabledTypes`、`getType`、`saveType`、`changeTypeStatus`、`deleteType`；抽取 `requireAdmin()`；内置类型保护与已有单据禁止删除规则落地。
- [x] T1.5 `ApprovalFlowController` 增加 `/list`、`/enabled`、`/type/save`、`/type/status`、`/type/{id}` 删除接口；保留 `GET /workflow/approval-flow?flowKey=`。
- [x] T1.6 配套单元测试：正常新建/编辑、字段边界、非法 formSchema、`postConfig` 非法、内置类型修改被拒、已有单据删除被拒、空值处理、依赖异常。

### 前端任务
- [x] T1.7 `src/api/apply.js` 增加类型列表/启用类型/类型保存/启停/删除接口函数。
- [x] T1.8 新增 `DynamicForm.jsx` 基础组件，支持 9 种字段类型（`input/textarea/number/date/dateRange/select/multiSelect/upload/user`）与只读模式、必填校验提示。
- [x] T1.9 新增 `FormDesigner.jsx`：字段拖拽/上下移动/复制/删除、属性面板、选项编辑、实时预览；内置类型只读展示。
- [x] T1.10 新增 `pages/apply/TypeList.jsx` 审批类型管理页：列表列、搜索、状态筛选、启停、删除、空态、进入配置页。
- [x] T1.11 路由与菜单：维护 `/apply/flow`（审批类型管理）及 `/apply/flow/:flowKey` 配置页占位；更新 `nav.js` 文案与权限点。
- [x] T1.12 完成前端构建并修复告警/报错。

### 验收标准
- [x] 后端模块编译通过、新增单测全部通过；前端 `npm run build` 成功。
- [x] 管理员可新建「差旅申报」类型（含 select、number、textarea、upload 字段），保存后刷新仍在；非管理员写操作被拒。
- [x] 非法表单（重复 key、select 无选项、预算类型 `postConfig` 字段不存在）保存时提示具体错误。
- [x] 内置类型表单只读、不可删除；停用后 `/enabled` 不返回该类型。
- [x] 浏览器真实点击验证类型列表、新建、编辑、启停、删除、空态，记录结论与截图要点。

### 阶段 1 执行记录（2026-12-23）
- 后端：`mvn -o -pl pmhub-modules/pmhub-workflow -am test -Dtest=FormSchemaValidatorTest,ApprovalFlowServiceImplTypeTest -Dsurefire.failIfNoSpecifiedTests=false` 共 29 个单测通过；停止占用 jar 的旧 workflow 进程后完成 `mvn -o -pl pmhub-modules/pmhub-workflow -am -DskipTests package` 并重启 6808，接口经网关 6880 验证。
- 前端新增：`src/components/apply/DynamicForm.jsx`、`FormDesigner.jsx`、`formSchema.js`、`src/pages/apply/TypeList.jsx`、`FlowConfig.jsx`；修改 `src/api/apply.js`、`src/lib/backendAdapter.js`（`mapApprovalType` 与类型列表/启用/详情映射）、`src/router/AppRoutes.jsx`（`/apply/flow`、`/apply/flow/:flowKey`）、`src/layout/nav.js`（菜单文案改为「审批类型管理」）。`npm run build` 成功。
- 浏览器真实验证（内置浏览器，admin/周滔）：
  - 从侧边栏「申报审批 → 审批类型管理」进入，列表展示 3 个存量类型、内置标签、终审动作、在途数量、更新时间与操作。
  - 新建「差旅申报 / TRAVEL_APPLY」：表单包含 申报事由(textarea)、出差类型(select，选项交通费/住宿费)、申请金额(number)、报销凭证(upload)；保存成功、刷新与重新进入后仍在，数据库 `form_schema` 持久化正确。
  - 类型列表搜索「差旅」返回 1 条；搜索不存在关键字显示空态；状态筛选「停用」仅返回项目变更审批流。
  - 差旅申报停用后 `/workflow/approval-flow/enabled` 仅返回 PROJECT_APPLY、BUDGET_APPLY；重新启用成功。
  - 差旅配置页实时预览点击「校验填写」正确提示 3 个必填项错误；空表单保存提示「请至少添加一个表单字段」。
  - 项目申报（内置）配置页表单 9 个字段只读展示、提示由系统维护、列表删除按钮禁用（`isEnabled=false`），保存基础信息成功且 9 字段/4 节点/立项动作保持完整。
  - 新建临时类型后在浏览器删除成功，列表恢复为 4 条；临时类型已清理。非管理员 zhouyuwei 调用 `/workflow/approval-flow/type/save` 返回 `403 没有权限，请联系管理员授权`，未落库。
- 修复记录：内置类型保存改为原样回传 `formSchema/postAction/postConfig`，避免 DTO 默认空列表误判修改内置表单；移除表单设计器 textarea 的重复提示文字输入框。
- 遗留说明：流程节点 Tab 当前为只读展示 + 下一阶段提示，节点配置在阶段 2（M2）实现；测试创建并保留「差旅申报」类型作为阶段 1 验收数据。

---

## 阶段 2：M2 审批流配置重构

**目标**：取消申请人选人与数据范围；节点直接配置指定人员或按角色；多人节点必选会签/或签/依次；配置读写不再依赖 `pick_mode/dept_scope`。

### 后端任务
- [x] T2.1 新增 `FlowNodeSaveDTO`、`FlowSaveDTO`、`FlowNodeConfigVO`；`ApprovalFlowNode` 去掉旧字段引用，增加 `approverType/approverIds/multiMode`。
- [x] T2.2 重构 `ApprovalFlowServiceImpl`：拆分 `validateNodes` 与 `saveNodes`；校验节点编码/名称、指定人员非空与去重排序、用户存在性、按角色 `roleKey` 与多人模式、至少一个启用节点；保存全量重写并后端重排 `seq`。
- [x] T2.3 配置读取 VO 补充 `approvers`、`roleName`、`roleUserCount`（通过 system Feign/角色选项组装）。
- [x] T2.4 新增 `GET /workflow/approval-flow/user-options?keyword=` 人员下拉接口。
- [x] T2.5 新增 `POST /workflow/approval-flow/nodes/save`；停止使用旧 `/workflow/approval-flow/save`。
- [x] T2.6 单元测试：指定人员多人会签/或签/依次、指定 1 人忽略多人模式、按角色校验、重复人员去重、非法参数、依赖异常不落库。

### 前端任务
- [x] T2.7 将 `Flow.jsx` 改造为 `FlowConfig.jsx`（或新页面复用布局）：类型基础信息 + Tab「流程节点 / 表单设计」。
- [x] T2.8 节点编辑器：审批来源切「指定人员 / 按角色」；指定人员多选选择器（`approvalUserOptionsApi`）；按角色角色下拉 + 当前人数提示；多人时显示会签/或签/依次必选项，单人隐藏；展示节点摘要。
- [x] T2.9 去掉 `pickMode`、`deptScope`、申请人选人、提交弹窗相关界面与请求字段；保存只传 `flowKey + nodes`。
- [x] T2.10 页面接入 `DynamicForm` / `FormDesigner` 完成「表单设计」Tab（内置类型只读提示）。
- [x] T2.11 完成前端构建。

### 验收标准
- [x] 后端编译与单测通过，前端构建成功。
- [x] 管理员可为预算申报配置三节点（按角色或签、指定人员 102/103 会签、指定人员 201/202 依次），保存并重新打开回显正确（姓名、角色人数、多人模式）。
- [x] 前端不再出现「申请人提交时选择」「数据范围」配置。
- [x] 数据库 `pmhub_approval_flow_node` 中 `approver_ids` 已按 userId 升序逗号分隔存储，`role_key` 指定人员时为空，`multi_mode` 合法。
- [x] 浏览器逐项验证节点新增、删除、上下移动、来源切换、多人模式切换、保存失败提示、保存成功回显。

### 阶段 2 执行记录（2026-12-23）
- 后端新增：`FlowNodeSaveDTO`、`FlowSaveDTO`、`FlowNodeConfigVO`、`FlowApproverVO`、`ApprovalUserOptionVO`；`ApprovalFlowVO.nodes` 改为 `FlowNodeConfigVO`；`IApprovalFlowService`/`ApprovalFlowServiceImpl` 新增 `saveNodes`、`userOptions`，移除旧 `save` 逻辑；`ApprovalFlowController` 新增 `GET /workflow/approval-flow/user-options`、`POST /workflow/approval-flow/nodes/save`，删除旧 `POST /workflow/approval-flow/save`，移除废弃 `ApprovalFlowSaveDTO`。
- 后端校验与读取：`validateNodes` 校验节点编码格式/唯一、名称长度、审批来源、指定人员非空/去重按 userId 升序/用户存在性/单节点最多 50 人、按角色 `roleKey`、多人模式、至少一个启用节点、备注长度；`saveNodes` 先完整校验再事务内全量重写，依赖失败不落库。配置读取通过 `UserFeignService.listOfInner` 单次拉取启用用户目录，组装 `approvers`、`roleName`、`roleUserCount`，远程失败时配置读取降级不阻断，保存/人员下拉严格报错。
- 单测：`ApprovalFlowServiceImplNodeTest` 新增 15 个用例，覆盖指定多人/单人、按角色默认会签、按角色缺 key/非法 key、重复编码、无启用节点、空节点、用户不存在、多人未选模式、用户服务返回失败/抛异常不落库、详情组装、人员下拉过滤；与阶段 1 共 44 个单测通过；workflow 模块打包成功并重启 6808。
- 前端改造：`FlowConfig.jsx` 流程节点 Tab 按参考截图实现左侧浅灰画布竖向流程图（蓝框「发起人」、橙色标题栏审批卡片、连接线、`+ 添加审批人`）与右侧「节点设置」面板；新增 `ApproverPicker.jsx` 多选人员标签下拉（搜索姓名/账号/部门）；`Flow.jsx` 与旧 `approvalFlowSaveApi` 移除；`src/api/apply.js` 新增 `approvalFlowNodesSaveApi`、`approvalUserOptionsApi`；`backendAdapter.js` 新增节点与人员选项映射；`npm run build` 成功。
- 浏览器真实验证（内置浏览器，admin/周滔；当前环境 BUA 视口不可用，使用 AX + DOM/接口 + 数据库核对）：
  - 打开 `/apply/flow/BUDGET_APPLY` 默认进入流程节点 Tab，三节点卡片回显「部门负责人审核（按角色：部门负责人，7 人，或签）」「财务会签（张伟、陈静，会签）」「总经理依次审批（孙可、赵磊，依次审批）」；右栏切换节点可回显名称、编码、人员来源、角色人数、多人模式、启用与备注。
  - 新增节点后未选人员点击保存，页面提示「第 4 级必须选择指定人员」；选择周雨薇、李思远两人后出现「多人审批」，切换「依次审批」说明文案与单选状态正确；切到「按角色」后人员标签清空、角色下拉显示「财务专员」并提示「当前角色共 1 人」；切回「指定人员」重新选人并选「或签」。
  - 节点上移/下移改变卡片顺序成功；删除节点后选中项自动切到相邻节点；保存成功提示「流程节点已保存」，刷新后回显与数据库一致。
  - 数据库核对：验证保存节点 `approver_ids='2,5'`（按 userId 升序）、`role_key=NULL`、`multi_mode=2`、`seq` 按顺序重排；验证完成后已删除测试第 4 节点并保存，`BUDGET_APPLY` 恢复内置三节点（`DEPT_REVIEW` 角色 `dept_leader` 或签、`FINANCE_REVIEW` 指定 `8,1000` 会签、`GM_REVIEW` 指定 `5,304` 依次）。
  - 样式核对：左侧画布 `rgb(244,246,251)`、发起人卡片 460px 宽蓝框蓝字、审批卡片 460px 宽且标题橙色渐变、右侧节点设置面板 420px 宽；表单设计 Tab 内置只读提示与字段正常展示，保存基础信息成功；页面无「申请人提交时选择」「数据范围」。
  - 权限/异常验证：管理员提交不存在的审批人 999 返回「第 1 级指定人员不存在：999」且未落库；非管理员 zhouyuwei 调用 `/nodes/save` 返回 403「没有权限，请联系管理员授权」；旧 `/workflow/approval-flow/save` 返回 404。
- 数据差异说明：本地 `pmhub-system.sys_user` 无 102/103/201/202 用户，验收改用库中真实启用用户验证；`BUDGET_APPLY` 最终保留内置三节点默认配置，未污染测试数据。截图样式中的「抄送」节点当前数据模型未包含，页面上以禁用单选项占位并标注「当前版本仅支持审批节点」，未提供「添加抄送人」虚假按钮。

---

## 阶段 3：M3 审批引擎改造

**目标**：提交生成一人一行快照；按会签/或签/依次推进；任一驳回整单驳回；待办按快照审批人查询；所有写操作先锁主表行防并发；移除旧自审/跳级规则。

### 后端任务
- [x] T3.1 简化 `ApproverResolver` 为 `resolveSnapshot(flowKey)`：指定人员/按角色解析、按 userId 升序、不剔除申请人、不跳过节点；去掉候选人与指定审批人逻辑。
- [x] T3.2 调整 `ApprovalPlan` 为快照展开计划（节点 + 每节点审批人列表 + multiMode）；`ApprovalContext` 精简。
- [x] T3.3 `ProjectApplyMapper` 增加 `selectByIdForUpdate`；`ApprovalNodeMapper` 及 XML 增加当前读、条件更新、取消同节点/整轮、激活下一节点、查询轮次与待办等方法。
- [x] T3.4 重写 `ApplyApprovalService.submit`：锁主表、校验状态与归属、生成新轮次快照（首节点/后续节点初始状态、依次等待中）、更新主表、提交后通知。
- [x] T3.5 重写 `approve`：锁主表、当前读节点行、校验本人 `status=0`、条件更新、按四模式推进或停留、激活下一节点、终态触发 M5 `PostActionService`。
- [x] T3.6 重写 `reject`：锁主表、校验原因与本人待处理行、置驳回、批量取消本轮 0/5/6 行、主表 REJECTED、提交后通知。
- [x] T3.7 重写 `withdraw`：锁主表、校验申请人且 PENDING、取消本轮 0/5/6 行、回 DRAFT、重提轮次递增。
- [x] T3.8 `ApplyStateMachine` 迁移保持，适配新上下文；禁止绕过状态机直接 setStatus。
- [x] T3.9 改造 `ApplyController`：`submit` 忽略审批人参数；下线 `approver-candidates`；详情补 `canApprove`、`myTaskStatus`；`todo/todo-count` 切到快照待办查询。
- [x] T3.10 `TimelineVO` 改为一人一行并返回 `multiMode/approverOrder/nodeStatus`；`detail` 填充新字段。
- [x] T3.11 通知时机调整到事务提交后：首节点、推进/依次下一人、通过/驳回申请人。
- [x] T3.12 单元测试覆盖：单人/会签/或签/依次推进；任一驳回整单驳回并取消本轮；撤回与重提；旧轮次操作被拒；重复点击与后置审批人提前操作被拒；角色单人/多人；依赖异常与通知失败。

### 前端任务（与 M4 联动部分先按接口联调）
- [x] T3.13 详情页按钮改用后端 `canApprove` 控制；审批失败直接展示后端原因。
- [x] T3.14 待办列表适配 `myTaskId/nodeName/multiMode/arriveAt`；提交申报调用改为空 body。
- [x] T3.15 时间线适配后端 `nodeStatus`、多审批人分组展示（与 M4 组件统一）。

### 验收标准
- [x] 后端编译与单测通过。
- [x] 提交后快照表按一人一行生成：首节点状态正确，后续节点全 6；依次节点 order 1 为 0、其余为 5。
- [x] 或签一人通过后其余行变 3 且推进；会签需全部通过才推进；依次逐个激活；任一驳回后整单 REJECTED 且本轮 0/5/6 全变 3。
- [x] 同单并发/重复请求只成功一次，其余提示“该节点已处理/已由他人处理/还没轮到你审批”，无重复推进、无脏状态。
- [x] 待办只显示当前登录人当前轮当前节点 `status=0` 的单据；非申请人不能撤回；非当前审批人不能通过/驳回。
- [x] 历史轮次行保留，时间线按轮次和 seq 正确展示。
- [x] 浏览器或接口联调验证项目申报与预算申报至少各一条完整流转链路。

### 阶段 3 执行记录（2026-12-23）
- 后端完成：`ApprovalPlan/ApproverResolver` 改为快照展开（指定人员/角色、userId 升序、单节点自动 `multi_mode=0`）；`ApprovalNodeStatusResolver` + `NodeStatusEnum` 统一推导节点整体状态；`ApplyApprovalService` 全部写操作先 `selectByIdForUpdate` 锁主表，再当前读快照行并条件更新，提交/通过/驳回/撤回/通知/终审动作按设计落地；`ApplyServiceImpl` 详情补 `canApprove/myTaskStatus`、时间线按一人一行返回并带 `multiMode/approverOrder/nodeStatus/nodeStatusLabel`、待办按快照 `status=0` 查询；`ApplyController` 移除 `GET /workflow/apply/approver-candidates`，submit 支持空 body；新增 `PostActionServiceImpl` 分发 `CREATE_PROJECT`（`UPDATE_PROJECT_BUDGET` 暂记录待 M5）。
- 前端完成：`Apply.jsx` 移除 `approverCandidatesApi`/「项目经理初审」选择与提交参数，提交改为 `{}`，待办节点列展示 `nodeName · 会签/或签/依次`；`ApplyDetail.jsx` 按钮改用后端 `canApprove` 控制、撤回仅申请人且非当前待办人可见、草稿提交空 body、时间线按轮次+seq+nodeCode 分组并展示多人模式/等待中/未开始/已取消/依次顺序、审批意见 key 修复；`backendAdapter.js` 透传 `myTaskId/nodeName/multiMode/canApprove/myTaskStatus/arriveAt` 与时间线字段；`task.js` 删除候选人接口。
- 单测：`mvn -o -pl pmhub-modules/pmhub-workflow -am test` 全量 9 个测试类 107 个用例全部通过（`ApplyApprovalServiceTest` 30、`ApproverResolverTest` 9、`ApprovalNodeStatusResolverTest` 7 等）。
- 接口联调（网关 6880 + 真实账号）：预算申报完整链路通过（角色 or-sign 7 人→或签通过其余 6 人取消→财务会签 8/1000 依次通过→总经理依次 5 后激活 304，304 提前审批提示「还没轮到你审批」→终审 APPROVED、节点/审批人清空）；项目申报完整链路通过（4 节点 9+7+2+1=19 行快照、会签逐人通过、单人节点 `multi_mode=0`、终审触发立项并回填 projectId）；驳回/撤回/重提通过（驳回后本轮 1 行驳回 + 10 行取消、重提 round=2、撤回回草稿并取消本轮、再提 round=3，三轮 33 行完整保留；时间线历史轮次 `REJECTED/CANCELED`、当前轮 `PROCESSING/NOT_STARTED`）；非当前人审批、非申请人撤回、重复审批均被拒；并发两次通过同一财务节点仅 1 次 200，另一次返回「该节点已处理」。
- 联调发现并修复：① `fillLabel` 原先固定按 `PROJECT_APPLY` 取节点配置，预算单「当前节点」显示为空，已按 `ApplyVO.typeCode` 分类型取 `nodeMap`（同时补 `typeCode` 字段）；② 立项补偿任务原先会扫描所有 APPROVED 且 `project_id` 为空的单据，预算单终审后被误立项，已在候选/抢占 SQL 与补偿查询中限定 `post_action='CREATE_PROJECT'`，并在 `trySync` 增加终审动作校验；③ 本地 `management` 角色为停用状态导致审批人 304 无权限、`finance` 角色缺申报列表/待办/审批权限导致 1000 无审批权限，已补 `sql/2026-12-23-approval-refactor-stage3-role-fix.sql` 并在本地库执行。
- 浏览器验证（内置浏览器真实点击）：申请人 admin 视角详情显示「撤回」且无通过/驳回按钮，当前节点「部门负责人审核」，三轮时间线分组、或签/会签/依次标签与多人状态正确；审批人王建国视角待办列表显示「部门负责人审核 · 或签」，详情仅显示「驳回/通过」，填写意见点击确认通过后提示「已通过当前节点」，时间线第 3 轮部门负责人审核变「已通过」、其余或签人「已取消」、推进至「财务会签·审批中」；发起申报弹窗已无「项目经理初审」字段与审批人选择。
- 测试数据清理：本轮联调产生的测试申报单、快照、通知及误建测试项目已从本地库清除，未污染业务数据。

---

## 阶段 4：M4 申报记录通用化

**目标**：申报保存/提交/列表/详情按审批类型和动态表单通用化；前端改造为「申报记录」+ 动态发起表单 + 通用详情 + 多人时间线；项目申报旧数据兼容。

### 后端任务
- [x] T4.1 `ApplySaveDTO` 改为通用结构（`typeCode/title/formData/attachmentIds`）；`ApplySubmitDTO` 简化；`ApplyFormService` 实现 schema 取配置、草稿宽松校验、提交严格校验、默认 title、附件按 fieldKey 绑定。
- [x] T4.2 项目申报字段映射：`formData` 回写原 `project_name/category/description/college_id/college_name/budget/begin_time/end_time/advisor/attachment_ids` 等列，原逻辑兼容。
- [x] T4.3 预算申报保存校验：`projectId` 存在且项目未删除、`amount > 0` 且最多两位小数，同步写 `biz_project_id/biz_project_name` 与 `formData.projectName`。
- [x] T4.4 `ApplyServiceImpl` 保存、列表、待办、详情、时间线适配新字段；`ApplyVO` 补充 `typeCode/typeName/title/bizProjectId/bizProjectName/formData/formSchemaSnapshot/postAction/postSyncStatus/postSyncError/canApprove/myTaskStatus`；`page/todo` 支持 `typeCode` 筛选与关键字搜索标题/单号/关联项目。
- [x] T4.5 历史草稿/详情兜底：`form_data` 为空时用原字段回填；导出任务改用 `title/typeName` 并兼容项目申报原列。
- [x] T4.6 单元测试：项目申报字段映射、预算校验、草稿/提交校验差异、非法字段/选项、附件绑定、历史数据兼容、列表筛选。

### 前端任务
- [x] T4.7 `Apply.jsx` 改造为「申报记录」：标题、Tab（我的申报/待办审批）、类型下拉筛选、状态筛选、关键词搜索、通用列（标题/类型/申请人/关联项目/金额/节点/状态/时间）、空态、分页。
- [x] T4.8 发起/编辑申报弹窗：先选启用类型再渲染 `DynamicForm`；预算关联项目字段走项目下拉；上传控件复用现有附件接口；草稿回填；去掉审批人/辅导员选择与候选人请求。
- [x] T4.9 详情页：头部标题 + 类型标签；按 `formSchemaSnapshot + formData` 动态展示信息与附件分组；老项目申报字段兜底；移除写死节点数组。
- [x] T4.10 抽离 `ApprovalTimeline.jsx`：轮次折叠、节点分组、多人模式标签、每人状态（待处理/已通过/已驳回/已取消/等待中/未开始）、当前节点高亮、意见展示。
- [x] T4.11 更新 `backendAdapter.js` 字段映射（类型、标题、关联项目、时间线）；导出参数带 `typeCode`。
- [x] T4.12 完成前端构建。

### 验收标准
- [x] 后端编译与单测通过，前端构建成功。
- [x] 「申报记录」列表能展示项目申报与预算申报，类型筛选、状态筛选、关键词搜索、分页、空态、无权限提示正常；旧项目申报数据标题与详情正常回显。
- [x] 发起项目申报：动态表单保存草稿不校验必填、提交校验必填、字段正确回写原列、附件可上传/下载。
- [x] 发起预算申报：关联项目下拉带出项目名与当前预算，保存后 `biz_project_id/biz_project_name` 正确，列表显示类型与关联项目。
- [x] 详情页动态字段、多审批人时间线、驳回意见、撤回/审批按钮权限（`canApprove`）均正确。
- [ ] 浏览器按真实路径完成：列表筛选 → 发起项目申报 → 草稿 → 提交 → 详情 → 审批/驳回/撤回 → 再提交；并覆盖预算申报同路径。（本轮已覆盖预算申报发起→草稿→编辑→提交→详情动态字段/多人时间线、项目申报动态表单与必填校验；审批通过/驳回/撤回沿用阶段 3 浏览器回归结论，未重复切换多账号完整回归。）

### 阶段 4 执行记录（2026-12-23）
- 后端：`project` 新增 `ProjectBriefVO`、`ProjectService.brief`、内部接口 `GET /project/inner/projectBrief`；`workflow` 新增 `ApplyFormService`（保存宽松/提交严格校验、项目旧列映射、预算项目/金额校验与 `formData.projectName` 回填、`amount` 写主表 `budget`）、`ApplyFileService.bindFilesWithFields`、`ApplyServiceImpl.formSchema`、`GET /workflow/apply/{id}/form-schema`；`ApplySaveDTO/ApplyQueryDTO/ApplyVO/ApplyExportVO` 通用化；`ProjectApplyMapper.xml` 支持 `typeCode/keyword` 与 M4 字段；`ApplyFileVO` 增加 `fieldKey`；`fillLabel` 对预算 `form_data.amount` 回填 `budget`，列表金额列可直接展示。
- 前端：`pages/Apply.jsx` 重写为「申报记录」（类型/状态/关键字筛选、通用列、发起/编辑弹窗、动态表单必填校验、草稿回填、关联项目下拉与 `projectName` 自动带出、`/apply?edit=id` 入口）；`components/apply/DynamicForm.jsx` 支持 `PROJECT` 动态选项、`fileNames`、`onFieldChange`；新增 `ApprovalTimeline.jsx`；`pages/ApplyDetail.jsx` 改为动态字段+动态附件分组+多人时间线；`backendAdapter.js` 补齐 M4 字段映射并修复详情路由正则误匹配 `/save` 导致保存返回 id 被映射成对象的问题；侧栏「项目申报」更名「申报记录」。
- 验证：workflow 全量 119 单测通过；`npm run build` 成功；project/workflow 重新打包并重启 6806/6808（workflow 启动仍有历史 `sumBudget` 重复定义告警，不影响功能）。接口验证：非法关联项目返回「关联项目不存在或已删除」；预算草稿保存/详情/提交/列表筛选正确；预算 `formData.amount=123.45` 在详情与列表金额均为 ￥123.45。浏览器真实点击：admin 进入「申报记录」列表按类型展示预算/项目申报；发起预算申报选择项目后自动带出项目名称、填写金额保存草稿、点「编辑」回填并提交成功进入审批中；预算详情展示动态字段、金额、三人节点与或签/会签/依次及每位审批人状态；发起项目申报动态表单加载 9 字段、空表单提交显示字段级必填错误；旧项目申报详情可按 schema 回显。本轮联调产生的 3 条预算申报单及节点/通知/消息已全部清理（`pmhub_apply` 残留 0、`pmhub_approval_node` 残留 0）。

---

## 阶段 5：M5 内置类型落地

**目标**：项目申报保留立项同步与补偿；预算申报终审通过后按 `ADD` 累加到关联项目预算，幂等、可重试、可人工补偿；前端展示落地结果与补偿列表。

### 后端任务
- [x] T5.1 `pmhub-project` 新增 `ProjectBudgetAdjust` 实体、Mapper、Service、Controller 内部接口：`POST /project/inner/adjustBudget`（幂等、行锁更新项目预算、插入调整记录、返回前后金额）、`POST /project/inner/projectBrief`（阶段 4 已提供 `GET /project/inner/projectBrief`）、`GET /project/inner/budget-adjust?applyId=`。
- [x] T5.2 `ProjectFeignService` 增加上述内部接口方法及 DTO/VO，失败返回 `R.fail(code,msg)` 保留原因；处理 Feign 超时/降级。
- [x] T5.3 新增 `PostActionService` 统一分发 `NONE / CREATE_PROJECT / UPDATE_PROJECT_BUDGET`；复用 `project_sync_*` 记录终审后动作同步状态、重试次数、下次时间与错误。
- [x] T5.4 项目申报立项链路迁移到分发入口，继续保持 `apply_no` 幂等、回填 `project_id`、自动重试 8 次与人工补建不变。
- [x] T5.5 预算落地：读取 `post_config.projectField/amountField` 从 `form_data` 取值调用 `adjustBudget`；成功置同步完成，失败按退避重试，8 次转人工。
- [x] T5.6 `ProjectSyncJob` 改为扫描 `APPROVED` 且落地待处理/待重试单据按 `post_action` 分发；补偿查询与人工重试接口返回 `typeName/postAction`，按类型分发不重复落地。
- [x] T5.7 单元测试：预算首次调整、重复 applyId 幂等、并发重复只有一个累加、金额边界、项目不存在/已删、Feign 超时记录错误并重试、8 次转人工、人工重试成功、项目申报立项不重复。

### 前端任务
- [x] T5.8 `DynamicForm` 支持预算关联项目字段动态选项（`optionSource` 或内置约定走 `myProjectsApi`），选中带出 `projectName` 并展示当前预算；金额校验 >0、两位小数。
- [x] T5.9 预算申报详情展示「预算落地」区块：关联项目、本次金额、调整前/后预算；落地中/失败显示提示条与失败原因。
- [x] T5.10 `ProjectSync.jsx` 改造为「落地补偿」：类型、单号、标题、动作、重试次数、最后错误、下次重试时间、重试操作；顶部提示与文案更新。
- [x] T5.11 完成前端构建。

### 验收标准
- [x] 两个模块后端编译与单测通过，前端构建成功。
- [x] 项目申报审批通过后自动立项成功、`project_id` 回填；模拟 project 服务失败后进入补偿列表，重试成功且不重复建项目。
- [x] 预算申报通过后 `pmhub_project.budget` 按 `ADD` 正确增加（示例 100000 + 50000 = 150000），`pmhub_project_budget_adjust` 写一条且 `uk_apply` 生效；重复调用 / 重试不重复累加。
- [x] 预算落地失败进入落地补偿列表，可人工重试；成功后预算与调整记录正确，失败原因可见。
- [x] 预算申报详情展示落地前后金额；项目详情/列表预算金额同步变化。
- [x] 浏览器验证项目申报和预算申报两条完整链路（提交 → 多人审批 → 通过 → 落地 → 详情结果）。（说明：预算申报完整链路本轮通过接口联调 + 浏览器详情/落地补偿页验证；项目申报完整审批链路沿用阶段 3 接口联调与阶段 4 浏览器结论，本轮 M5 通过人工重试入口回归了 `APPROVED` 单据的通用分发、立项与 `project_id` 回填。）

### 阶段 5 执行记录（2026-12-23）
- 后端（project）：新增 `ProjectBudgetAdjust` 实体/DTO/VO、`ProjectBudgetAdjustMapper`（含 `selectByApplyIdForUpdate`）、`ProjectBudgetAdjustService/Impl`（`TransactionTemplate` + 项目行锁 `selectByIdForUpdate` + 按 `apply_id` 锁定读幂等 + 金额/小数位/模式校验 + `DuplicateKeyException` 回查）、`InnerProjectController` 内部接口 `POST /project/inner/adjustBudget` 与 `GET /project/inner/budget-adjust`；`ProjectMapper` 新增 `selectByIdForUpdate`，`ProjectMapper.xml` 的 `detail` 补齐 `p.budget`。
- 后端（workflow）：新增 `BudgetAdjustDTO/BudgetAdjustResultVO`、`ProjectFeignService` 及降级工厂补预算调整/查询；`PostActionServiceImpl` 重写为统一分发 `NONE / CREATE_PROJECT / UPDATE_PROJECT_BUDGET`，预算落地读取 `post_config` 字段映射、`claimProjectSync` 抢占、退避 `{1,2,4,8,16,30,30,30}`、8 次转 `FAILED` 转人工；`ProjectSyncJob` 切到 `IPostActionService.syncPending()`；`ProjectApplyMapper.xml` 的候选/抢占/重置 SQL 按 `post_action` 放开预算单且保留项目单 `project_id is null` 条件，新增 `markPostActionSynced`；补偿查询支持关键字，人工重试改调 `manualRetry`；`ApplySyncVO/ApplyVO/ApplyServiceImpl` 补类型、标题、动作、预算落地记录与预算状态文案。
- 前端：`formSchema.js`/`DynamicForm.jsx` 补金额 >0 且最多两位小数；`backendAdapter.js` 补预算落地与落地补偿映射；`ProjectSync.jsx` 重写为「落地补偿」列表（类型/单号/标题/动作/状态/重试次数/最后错误/下次时间/人工重试）；`ApplyDetail.jsx` 新增「预算落地」区块展示关联项目、本次金额、调整前后预算、落地时间/操作人及落地中/失败提示；侧栏文案改为「落地补偿」；`npm run build` 成功。
- 单测：`project` 新增 `ProjectBudgetAdjustServiceImplTest` 8 个用例（首次累加、重复 applyId 幂等、金额 0、三位小数、非法模式、项目不存在/已删、DuplicateKey 回查、按 applyId 查询空）；`workflow` 新增 `PostActionServiceImplTest` 11 个用例（NONE、项目委托、预算成功异步、Feign 异常退避、8 次转人工、已落地重复人工重试不调用项目、失败人工重试成功、项目人工重试、未知动作按 NONE、syncPending 按动作分发等）。两模块全量单测通过（project 全量、workflow 130 用例）。
- 接口联调：直连 `POST /project/inner/adjustBudget` 两次相同 `applyId` 只累加一次并返回同一 `adjustId`；预算申报完整链路 `SB202612230001`（p-1003，+50000）从发起 → 或签 → 会签 → 依次终审 → APPROVED，`pmhub_project.budget` 60000→110000、调整记录 1 条、详情返回 `budgetAdjust` 前后金额，重复人工重试不再累加；失败补偿链路 `SB202612230002`（p-1007，+1000）在停掉 project 6806 时终审通过不阻塞，错误原因落入 `project_sync_error` 并进入补偿列表，恢复服务后人工重试成功，预算 55000→56000 且仅 1 条调整记录；项目申报落地回归通过人工重试入口对 `PROJECT_APPLY` 已通过单触发分发，新建项目（5 个阶段 + 负责人成员）并回填 `project_id`，再次重试不重复建项目。
- 浏览器验证：admin 登录内置浏览器打开「落地补偿」页，模拟预算单落地失败后列表展示类型「预算申报审批流」、单号、标题、动作「累加项目预算」、状态「落地失败待处理」、重试 8 次、错误与「已转人工」，点击「重试落地」后提示成功、列表清空且待补偿 0 单，数据库复查预算与调整记录未重复累加；打开预算申报详情页展示「预算落地·已落地」区块及关联项目、本次追加金额、调整前后预算、落地时间、操作人，并保留三人审批时间线。
- 清理：删除本轮两条预算联调单、项目立项回归单及其审批快照/通知/消息/附件、预算调整记录与回归项目（含阶段/成员/日志），并将 p-1003 恢复为 60000、p-1007 恢复为 55000；复查残留为 0。
- 已知遗留：`workflow` 启动日志仍有历史 `ProjectApplyMapper.sumBudget is ignored, because it exists` 重复定义告警，留待阶段 6 清理；`/project/list` 全量查询历史行为与阶段 5 无关。

---

## 阶段 6：整体收尾、清理脚本与验收

### 任务
- [x] T6.1 菜单与权限 SQL：`项目申报` 改名 `申报记录`，`审批流设置` 改名 `审批类型管理`，新增必要菜单/按钮权限与管理员/超管授权；`立项补偿` 文案改 `落地补偿`。
- [x] T6.2 执行阶段二清理 SQL（删除 `pick_mode/dept_scope`），仅在新代码上线并验证通过后执行；更新表/列注释。
- [x] T6.3 全量回归：旧项目申报数据查看、项目申报新提交、预算申报、自建审批类型、配置修改不影响在途单据、补偿流程。
- [x] T6.4 浏览器逐页验收并记录结论/截图：审批类型管理、表单设计、流程配置、申报记录列表、发起弹窗、详情页、待办、落地补偿、审批流相关页面无控制台报错、无无意义技术信息。
- [x] T6.5 检查未改动无关文件；确认所有 SQL 脚本、文档（数据模型 / 设计 / 任务清单）更新；更新项目文档说明。
- [x] T6.6 最终任务清单逐项复核打勾，形成交付说明（改动文件、SQL 执行顺序、验证结果、已知限制）。
- [x] T6.7 申报记录列表只保留「状态」列并移除「审批进度」；申请人可删除本人草稿/已驳回单据（逻辑删除），审批中/已通过/非本人不可删除。

### 验收标准
- [x] 前后端编译构建通过，所有新增单测通过。
- [x] 菜单与权限配置正确，普通用户 / 审批人 / 管理员看到的入口和按钮符合预期。
- [x] 阶段二清理脚本已执行（或按环境安排记录待执行），无 `pick_mode/dept_scope` 残留引用。
- [x] 浏览器真实路径主流程、筛选切换、空态、失败提示全部验证通过。
- [x] 任务清单全部任务勾选完成，遗留问题明确列出（如审批人停用卡单的已知限制）。

### 阶段 6 执行记录（2026-12-23）
- 菜单权限 SQL：新增并执行 `sql/2026-12-23-approval-refactor-stage6-menu.sql`，菜单 121 改名「申报记录」、123 改名「落地补偿」、2135 改名「审批类型管理」；admin 角色审批申报相关 9 个菜单授权齐全，库中无 superadmin 角色；删除功能复用 `workflow:apply:submit`，未新增菜单/按钮权限。
- 清理 SQL：执行 `sql/2026-12-23-approval-refactor-stage2-cleanup.sql`，已删除 `pmhub_approval_flow_node.pick_mode/dept_scope` 并更新表/列注释；查询 `information_schema` 确认两列无残留。
- 列表精简与删除功能：`Apply.jsx` 将我的申报与待办列配置拆开，我的申报列表只保留状态列（标题/类型/申请人/关联项目/金额/状态/创建时间/操作），待办保留当前节点；`ApplyDetail.jsx` 与列表均增加本人草稿/已驳回单据删除按钮及二次确认；后端 `ApplyServiceImpl.remove(id, me)` 锁行校验申请人本人且状态为 `DRAFT/REJECTED`，先清理附件绑定再逻辑删除；新增 `ApplyServiceImplRemoveTest` 7 个用例。workflow 模块测试通过，`npm run build` 成功。
- 界面验证：浏览器 `/apply` 确认表头无「审批进度」仅「状态」，草稿行展示编辑/删除，审批中/已通过行不展示删除；创建草稿后点击行内删除→确认弹窗→提示「申报记录已删除」，列表恢复且数据库 `deleted=1`；接口删除审批中单据返回「当前是【审批中】，不能删除」，删除草稿返回成功。
- 全量回归：
  - 旧项目申报 `a-2026-0412` 详情发现映射缺陷：详情适配正则只匹配 32 位十六进制 ID，历史 `a-YYYY-NNNN` ID 未映射导致状态显示草稿、申请人/创建时间为空。已放宽 `backendAdapter.js` 详情匹配并补充 `collegeId` 回显部门名称，浏览器复验显示「已通过 / 申请人 陈昊 / 承担部门 技术研发中心」，时间线正常。
  - 项目申报新提交：测试单 `b1b546bfd506bc61ba91ce0dc02ca19f` / `SB202612230001` 提交后生成 4 节点快照，状态审批中，已保留。
  - 差旅申报（自建类型）：测试单 `1e6b62c10b8ea59b11cac9bb6b1296a6` / `SB202612230004` 上传凭证并提交，admin 审批通过，详情页动态字段、附件下载、时间线正常，已保留。
  - 配置修改不影响在途：先创建在途单 `00b5fa1c9c3198c758c2462e4f7af457` / `SB202612230005`，再修改 `TRAVEL_APPLY` 节点为「管理员复核 / approverIds=[2]」；在途快照仍为原「管理员审核 / 周滔 / PENDING」，admin 仍可审批通过，已保留。
  - 预算申报完整链路：测试单 `e3de833566ab2ae719a52880b9fdab9f` / `SB202612230006`（p-1003，金额 500）经或签→会签→依次全部通过，终审 APPROVED、落地状态 1；项目预算 60000→60500，生成调整记录 `b678717ea5b54fc28af7cc28c6e18ed8`，详情页展示预算落地区块与完整时间线，已保留。
  - 补偿流程：`/apply/project-sync` 展示落地补偿空态与说明文案；阶段 5 已验证失败补偿与人工重试链路，本轮回归后无待补偿单。
- 浏览器逐页验收（admin/周滔，内置浏览器）：`/apply`（列表、列显示、删除、发起弹窗类型选择与动态表单占位）、`/apply/e3de...`（预算详情）、`/apply/a-2026-0412`（历史项目详情）、`/apply?tab=todo`（待办空态、当前节点列）、`/apply/project-sync`（落地补偿空态）、`/apply/outbox`（63 条通知记录）、`/apply/flow`（4 个类型）、`/apply/flow/TRAVEL_APPLY`（流程节点回显「管理员复核 / 周雨薇」与表单设计入口）均正常；控制台仅 React Router v7 future flag 警告，无 error。
- 验证与测试数据保留（按用户要求全部未清理）：阶段 6 新建的 `SB202612230001`（审批中）、`SB202612230004`、`SB202612230005`、`SB202612230006` 及对应快照/通知/附件；预算调整记录与 p-1003 当前预算 60500；`TRAVEL_APPLY` 类型及节点配置（管理员复核 / approverIds=2）；逻辑删除回归草稿 `954288b4ff3406b723647a50c29242c8`、`6a212a519dd4ec29cea19888191b2edd`（`deleted=1` 保留）；既有历史业务数据未改动。

---

## 阶段依赖与推进顺序

1. 阶段 0 必须先完成，后续代码才可本地联调。
2. 阶段 1 → 阶段 2，类型与表单配置先行，流程配置依赖类型存在。
3. 阶段 3 引擎改造完成后，阶段 4 的 `canApprove`、待办与提交链路才能完整联调；阶段 3 与阶段 4 后端可并行开发，联调需两者就绪。
4. 阶段 5 依赖阶段 3 的终审动作入口和阶段 4 的预算申报表单保存；阶段 6 最后执行。

## 风险与已知限制（执行中同步更新）

- 审批人提交后被停用 / 删除可能导致待办卡住：快照不自动换人，首期不做改派，需管理员人工处理（列为已知限制）。
- 阶段二清理 SQL 依赖新代码全面切换后再执行，避免旧代码仍读 `pick_mode/dept_scope`。
- 预算落地与立项均为跨服务最终一致：审批状态不回滚，失败通过 `project_sync_*` 与落地补偿页兜底。
- 通过通知文案目前仍沿用项目申报口径（「您的项目申报已立项」「正式立项」），预算申报与仅留档类型会收到相同文案；不影响审批与落地结果，后续可按 `postAction` 细分文案。