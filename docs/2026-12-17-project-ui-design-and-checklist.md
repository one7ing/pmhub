# PMHub 项目管理对标 ONES —— 设计方案与开发任务清单

- 日期：2026-12-17
- 范围：仅「项目管理」应用（项目 / 工作项 / 台账 / 预算 / 项目详情）
- 目标：信息架构与交互对标 ONES，视觉沿用现有设计 token，先做紧凑列表标杆，确认后推广
- 数据权限：管理层/超管全部，部门负责人本部门，项目经理/项目成员/普通用户仅自己负责或参与（`ProjectScopeResolver` 已落地，role_key 已对齐）
- **执行顺序（已确认）：阶段一后端全部完成并自测 → 阶段二前端全部完成 → 阶段三统一联调与浏览器验收**
- **废弃策略（已拍板方案 1）：前后端同期上线，不保留旧版本兼容层；确认无引用的旧接口/代码同批直接删除或原地改造，数据库表与历史列保留**

---

## 一、信息架构（第②步定稿）

### 左侧导航分两组

```
项目管理
├─ 协作
│  ├─ 项目        /projects
│  └─ 工作项      /work-items
└─ 汇总
   ├─ 项目台账    /ledger
   └─ 预算经费    /budget
```

- 删除「任务排期」菜单与前端路由入口（后端 schedule 接口经 B0 引用核查后决定是否删除；排期/依赖/里程碑**数据表保留**，不删库）。
- 变更 / 成果 / 评审 / 统计分析 / 驾驶舱旧路由继续重定向到 `/projects`；旧页面组件与 api 调用在前端批次删除，仅保留重定向规则。
- 侧栏分组用小号灰色组标题（协作 / 汇总），仅项目管理应用启用，不影响其他应用。

### ONES 功能命名对齐（不新造模块）

需求 / 任务 / 缺陷是同一工作项模型的三个类型（`REQUIREMENT / TASK / BUG`，前后端已存在），统一以 ONES 名称作为可见入口：

- 全局「工作项」页与项目详情「工作项」Tab 内，顶部均设类型子页签：`全部 / 需求 / 任务 / 缺陷`（带计数），再叠加 `全部 / 我负责的 / 我创建的` 视图筛选。
- 项目详情不把需求/任务/缺陷拆成并列一级 Tab，避免与台账/预算/报表等挤成 10 个 Tab。
- 台账、预算、申报审批为 PMHub 科研特色，ONES 无对应组件，保留业务命名，不强行套 ONES。
- 迭代、规划、甘特、看板、风险、发布、模块、工时本期不加入口。

### 项目详情 Tab（顺序）

`概览 | 工作项 | 台账 | 预算 | 报表 | 成员 | 文件 | 动态`

- 台账、预算为两个独立 Tab。
- 报表保留但精简为 3–4 张核心图。
- 项目设置为抽屉：基本信息、负责人、起止、描述、**项目状态手动维护（进行中/已结项/已终止）**、归档/删除。

### 双层汇总入口

- 台账、预算左侧菜单 = 跨项目汇总页；点击某行进入 `/projects/:id?tab=ledger|budget`。
- 旧 `/ledger/:projectId`（中期/结项/终止审批详情）重定向到 `/projects/:id?tab=ledger`，并与详情「台账」Tab 同批上线；旧 `LedgerDetail` 页面组件删除，仅保留路由重定向。
- 预算全局页不再要求先在顶栏选择项目；顶栏项目切换器仅在项目详情、项目内工作项等有项目上下文的页面显示。

---

## 二、视觉与交互设计规范（第③步）

不更换色板与字体，复用 `tailwind.config.js` 与 `src/styles/index.css` 既有 token（brand `#1F6FFF`、ink 文字层级、line 分隔、语义浅底标签、暗色主题）。本次只统一项目模块的**页面骨架与密度**。

### 1. 列表页骨架（ONES 式紧凑单卡）

```
页头：18px/600 标题 + 12.5px 说明（可选）              右侧主操作
视图页签：全部 / 进行中 / 已结项 / 已终止（带计数）
工具条：搜索 + 筛选 + 排序 + 密度 + 列设置 + 导出
─────────────────────────────────────────────
表格（表头浅灰、行高 44px / 紧凑 38–40px、行 hover）
─────────────────────────────────────────────
分页（固定在卡片底部右侧）
```

- 列表内容收进**同一张白卡**，页头/页签/工具条/表格/分页用分隔线分区；减少多卡片嵌套与大间距。
- 项目模块暂不全局修改 `PageHeader` 的 30px 大标题，先在模块内用紧凑页头；标杆确认后再抽公共模板推广。
- 最大宽度沿用 1440px；窄屏工具条折行、表格横向滚动，不做移动端适配。

### 2. 字号与颜色

| 元素 | 规范 |
| --- | --- |
| 页面标题 | 18px / 600 / `text-ink-0` |
| 视图 Tab | 13.5px，激活 600 + 2px brand 下划线，计数用浅底徽标 |
| 工具条控件 | 高 32px，13px |
| 表头 | 12px / 500 / `text-ink-3`，背景 `surface-header` |
| 表格正文 | 13.5px / `text-ink-1`，次要信息 12.5px `text-ink-3` |
| KPI 数字 | 22px / 600 `font-num`，标签 12px `text-ink-3` |
| 主按钮 | brand-500 实底白字；次按钮白底 `line-1` 描边 |
| 行交互 | hover `surface-hover`，选中 `surface-active`，可点击行 pointer |

状态标签统一用 `Tag` 浅底样式：

- 项目状态：进行中=brand、已结项=success、已终止=info、已归档=info。
- 工作项类型：任务=brand、需求=purple、缺陷=danger。
- 优先级：高=danger、中=warning、低=info。
- 预算执行率：≤80% 常规；80%–100% warning；超支（>100% 或剩余为负）danger，进度条同色。

### 3. 详情与弹层

- 详情头部白卡：图标 + 名称 + 编号 + 状态标签，右侧负责人/周期摘要与「设置/更多」。
- 工作项详情用右侧 `Drawer`（720–880px）：编号+标题 → 属性条 → 描述 → 子任务/评论动态/附件。
- 新建/编辑、登记支出用 `Modal` 或窄抽屉；删除、归档等危险操作二次确认。
- 加载用表格骨架，空态用 `Empty`，失败用 Toast 并保留重试入口。

### 4. 台账/预算汇总口径

- 台账 KPI：项目总数、进行中、整体完成率、预算总额/已支出/执行率；**不出现**中期通过、待审、结项验收等审核指标。
- 台账列：项目（编号+名称）、负责人、部门、进度、工作项完成 x/y、预算、已支出、执行率、起止、状态。
- 预算 KPI：总预算、累计支出、剩余预算、整体执行率、超支项目数。
- 预算汇总表：项目、部门、预算、支出、剩余、执行率、超支标记；预留「按项目/按科目/按部门」维度切换（科目、部门聚合为第二期，前端先留位）。
- 所有汇总由后端按 `ProjectScopeResolver` 范围统计，禁止前端拉全量再过滤。

---

## 三、开发任务清单

> 推进顺序（用户指定）：**阶段一后端全部完成并自测 → 阶段二前端全部完成 → 阶段三浏览器联调验收**。
> 每完成一项把 `[ ]` 改为 `[x]`。后端改动需 `mvn package` 并重启对应服务。

### 废弃代码处理原则（方案 1，先读）

1. **不保留旧版本兼容层**：本系统约 100 人内部使用、前后端同期上线，没有外部旧版前端共存负担。B0 核查确认仅旧前端使用、且无定时任务 / 消息监听 / 工作流回调 / Feign / 导出引用的旧接口、Service 方法、DTO、前端 api/adapter/组件，在对应批次**直接删除或原地改造**，不为"可能还用"新增重复接口。
2. **谁替换谁删除**：前端每切换一个模块，同批删除该模块旧 api 函数、adapter 分支、页面组件与死 import；后端每改造一个口径，同批删除被替代的旧接口方法，不长期并存。
3. **数据库表与历史列保留**：排期、审批单据、中期/结项、变更等表及 `counselor_id` 等历史列存的是业务数据与审批留痕，**本期不 drop**；在第五节《废弃资产处置表》登记为"保留数据/僵尸字段"，将来确认无历史查询与导出需求后，单独出 drop SQL 由用户在线上执行。
4. **审批/工作流链路先核实再删**：中期、结项、终止、变更可能被 workflow 通用审批引擎按业务类型回调或发通知，未确认回调与消息链路前，不删对应后端 Service；确认无引用的纯 CRUD/统计接口才可直接删。
5. 删除后必须重新编译、打包、冒烟，避免误删被反射、MyBatis XML、定时任务或工作流配置引用的方法。

### 阶段一：后端接口、聚合、废弃清理与单测

#### B0. 接口缺口与废弃引用核查（✅ 已完成）

- [x] B0-1. 核对 `pmhub_project.budget`（decimal(12,2)）与 `pmhub_project_expense`（project_id/item_code/amount/expense_date/handler_id/handler_name/invoice_file/remark/deleted），现有 `sumByProject`/`sumGroupByItem`/`selectBudgetForUpdate` 可复用；`deleted=0` 过滤齐全。
- [x] B0-2. 核对 `ledger/page`、`ledger/stats`、`ledger/detail` 返回字段：page 只有 budget，缺已支出/执行率/工作项完成 x/y；stats 全是审核 KPI 需重写；detail 含 milestone/terminate 等审核字段需瘦身。`ledger/report/{projectId}` 结题报告依赖里程碑/评审/成果，随结项验收一并删除。
- [x] B0-3. 核对 `task/list`：已有 `workItemType`/`userId`/`status`/`taskPriority`/`overdue`/`keyword`/`sortField`/`sortOrder`/分页；**缺**项目数据范围（现仅按任务成员表过滤）、`我创建的`、类型计数；`created_by` 存登录名但列表被覆盖成执行人昵称，需补 `createdByName`。
- [x] B0-4. 核对项目列表：`/project/list` 仅 `type=my/collect/recycle`，缺负责人/部门筛选、排序、视图计数；`runStage` 由 `editProject` 全量 updateById，需改为显式字段更新并把 `apply_no` 空串归一为 null。报表 4 图可复用 `task/list`（含 overdue）+ `task/burnDownChart`，成员负载由项目任务列表聚合，无需新增接口。
- [x] B0-5. 《废弃资产处置表》已填写结论（见第五节）；已确认所有删除项只被旧前端或彼此引用，无定时任务/监听器/其他服务 Feign 依赖（`MaterialNotifyJob` 仅被 `/notify/scan` 调用，`ProjectChangeFeignService` 仅被 workflow change 使用，监控 `/change-effect` 仅读旧表）。

**B0 核查结论摘要**

1. 预期待删的 schedule / milestone / terminate / change / achievement / review / cockpit 后端代码均只服务于已下线前端，确认**全量删除代码、保留表与历史数据**；`ProjectTaskServiceImpl` 对 `TaskScheduleService` 有 2 处调用（删任务清依赖、拆子任务前查依赖）需同步清理；`ProjectNotifyController /scan` 依赖 `MaterialNotifyJob` 需同步删除；workflow 监控 `change-effect` 指标需同步删除（前端监控 B4 卡片在 F 阶段去掉）。
2. 预算跨项目汇总（overview + 按项目分页）是完全缺失的新能力；台账 page 缺“已支出/执行率/工作项完成数”，在原有 VO 上补字段；台账 stats 原地重写为精简 KPI；台账 detail 原地瘦身为只读摘要。
3. 工作项全局视图需在原 `task/list` 上补数据范围、`view=all|mine|created`、创建人昵称与 `/task/type-counts` 计数；默认 `view=mine` 保持工作台“我的任务”与原调用方语义不变。
4. `runStage` 枚举现有 1 在研 / 2 中期已通过 / 3 已结项 / 9 已终止；中期下线后，视图口径为 进行中 = runStage ∈ (1,2)，已结项 = 3，已终止 = 9；`ProjectRunStageEnum` 的 2 对外统一显示“进行中”，手动维护只写 1/3/9。

#### B1. 角色与数据权限（已完成）

- [x] B1-1. `sys_role.role_key` 与审批节点 `role_key` 对齐：`project_manager/dept_leader/management/member`，脚本 `sql/2026-12-17-align-role-keys.sql` 已执行。
- [x] B1-2. `RoleKeys` 常量重命名；`ProjectScopeResolver` 落地 管理层 ALL / 部门 COLLEGE / 项目经理与成员 SELF；workflow 审批侧保持原行为。
- [x] B1-3. 多角色台账接口实测：admin/management=全部、dept_leader=本部门、project_manager/member=仅本人相关。

#### B2. 预算跨项目汇总（对应前端 F-4/F-5，属新增能力）

- [x] B2-1. 新增 `GET /project/expense/overview`：按数据范围返回总预算、累计支出、剩余、整体执行率、超支项目数。
- [x] B2-2. 新增 `GET /project/expense/page-by-project`：按项目聚合的明细分页（项目、部门、预算、支出、剩余、执行率、超支标记），支持搜索/部门筛选。
- [x] B2-3. 复用 `ProjectScopeResolver`，禁止前端传范围参数；入参校验、分页默认值、无预算/无支出/超支/负数边界处理。
- [x] B2-4. 单元测试：ALL/COLLEGE/SELF 三档、部门负责人无部门、无支出、预算为 0、超支计算。
- [x] B2-5. 单项目 `expense/summary`、`expense/page`、`expense/add`、`expense/delete` 保留并确认"已结项/终止禁止登记"规则；若存在被替代的旧预算统计接口，按 B0 结论同批删除。

#### B3. 台账精简口径（对应前端 F-3，优先原地改造）

- [x] B3-1. `ledger/page` 列表数据满足新列：进度、工作项完成 x/y、预算/已支出/执行率、负责人、部门、起止、状态；移除仅服务中期/结项审核页的无用字段组装（若该审批接口整体删除）。
- [x] B3-2. 台账汇总直接改造现有 `GET /project/ledger/stats` 为精简 KPI（项目总数、进行中、整体完成率、预算总额/已支出/执行率）；仅当 B0 确认 `/stats` 被其他不可改调用方依赖时，才新增 `/overview` 并在同批删除旧 stats，不长期并存。
- [x] B3-3. 部门/负责人/阶段/关键字筛选与导出在新口径和数据范围内生效；导出中审核相关列同步删除。
- [x] B3-4. 单项目台账摘要：复用或裁剪 `ledger/detail`，只返回进度、任务完成、周期、预算执行；若旧 detail 仅服务审批页，随审批接口按 B0 结论删除或瘦身。
- [x] B3-5. 经 B0 确认无 workflow 回调/消息/导出引用后，删除 milestone（提交/审核）、terminate（申请/审核）等本期下线的审批接口及其专属 DTO/Service 方法；**审批单据表与历史数据保留**。

#### B4. 工作项类型与视图（对应前端 F-2）

- [x] B4-1. `task/list` 支持按 `workItemType`（REQUIREMENT/TASK/BUG）、负责人、创建人、固定视图（全部/我负责的/我创建的）、项目/状态/优先级筛选与排序分页。
- [x] B4-2. 提供类型计数（独立计数接口或分页返回 `typeCounts`），支持子页签 `全部/需求/任务/缺陷` 徽标随筛选联动；若已有计数接口则原地扩展，不新增重复接口。
- [x] B4-3. 核对详情、评论（提交体 `{taskId, projectId, comment}`）、动态、附件、子任务接口；缺字段补齐；被替代的旧任务视图/排期查询接口按 B0 结论删除。

#### B5. 项目列表与状态维护（对应前端 F-1/F-5）

- [x] B5-1. 提供项目视图计数（全部/进行中/已结项/已终止），或明确由前端按筛选 total 汇总的调用方式；负责人/部门/排序/关键字后端生效。
- [x] B5-2. 项目更新支持显式维护 `runStage`（进行中/已结项/已终止）；更新接口只处理提交字段，规避空 `applyNo` 触发唯一键冲突。
- [x] B5-3. 编号前缀 `prefix` 展示与列表/详情一致。
- [x] B5-4. 经 B0 确认后，删除变更/成果/评审/统计分析/驾驶舱等已下线模块中无引用的 Controller/Service/Mapper 方法与 DTO；**对应业务表保留**；存在 workflow 回调的变更服务仅删除前端入口与无引用接口，保留回调实现。

#### B6. 精简报表口径（对应前端 F-5）

- [x] B6-1. 工作项状态分布、完成趋势、成员负载、逾期清单四类数据：优先复用并原地扩展 `task/situation`、`burnDownChart` 等；缺口新增只读聚合接口并接入数据范围。
- [x] B6-2. 若某张图后端成本过高，在进入前端前明确标注降级（前端占位或本期去掉），不把缺口留到联调阶段。

#### B7. 后端打包、废弃删除与接口自测

- [x] B7-1. `mvn -o -pl pmhub-modules/pmhub-project -am -DskipTests package`（如改 workflow 则一并打包），重启 6806/6808。
- [x] B7-2. 网关冒烟：登录、`getInfo`、项目列表、台账 page/stats、预算 overview/page-by-project、工作项 list/计数、报表接口。
- [x] B7-3. 用 admin/部门/项目经理/成员 token 核对范围与返回结构，记录接口结论供联调对照。
- [x] B7-4. 对照第五节处置表确认该删的后端代码已删除、编译与单测通过、无残留 Mapper/XML/定时任务引用；保留项均有原因说明。

**后端实测结论（B7 记录，供联调对照）**

1. `mvn -o -pl pmhub-modules/pmhub-project,pmhub-modules/pmhub-workflow -am clean package -DskipTests` 通过；`ExpenseServiceImplTest` 14 个用例全绿。注意删除旧 XML 后必须带 `clean`，否则 `target/classes` 残留的 `ProjectCockpitMapper.xml` 会在启动时报 `CountVO ClassNotFoundException`。
2. 新增/改造接口：`POST /project/stage-counts`（`{all,doing,finished,terminated}`）；`POST /project/list` 支持 `leaderName/collegeId/sortField(createdTime|closeEndTime|runStage|projectName)/sortOrder` 且返回行带 `collegeId/finishTime`；`POST /project/edit` 显式字段更新，`runStage` 仅接受 1/3/9（非法返回“执行阶段只能设置为进行中、已结项或已终止”），结项自动写 `finishTime`、取消结项清空，空 `applyNo` 不再触发唯一键冲突；`POST /project/task/list` 支持 `view=all|mine|created`（默认 mine）、数据范围、保留 `createdBy` 登录名并新增 `createdByName` 昵称；`POST /project/task/type-counts` 返回 `{total,REQUIREMENT,TASK,BUG}`；`GET /project/ledger/page` 与 `POST /project/ledger/export` 新增 `leaderName/collegeId` 筛选参数；`GET /project/expense/overview`、`GET /project/expense/page-by-project` 已上线；`/project/notify/scan` 已删除（404）。
3. 多角色冒烟（密码 123456）：`admin` 项目/台账/预算均 10 条（进行中 6、已结项 2、已终止 2；预算总额 710000、已支出 66300）；`college1`（部门负责人）台账/预算 3 条、项目列表 0 条（我的项目固定 SELF）；`zhouyuwei`（项目经理）项目/台账/预算 8 条（进行中 5、已结项 2、已终止 1）；`student1` 全部 0 条。`task/list` admin `view=mine` 4 条 / `view=all` 5 条、`type-counts` `{REQUIREMENT:1,TASK:3,BUG:0}`；`detail/taskList`、`task/situation`、`task/burnDownChart` 均正常返回。
4. 已知约定：后端 Long 类型计数在 JSON 中为字符串（如 `"10"`），前端展示/比较需 `Number()` 转换；台账 `executeRate` 预算为 0 时为 0，预算汇总接口预算为 0 时为 `null`（展示「—」）。

---

### 阶段二：前端全部页面改造（接口就绪后）

> 每个页面切换时同步删除旧调用与旧组件，不保留新旧两套前端。

#### F-0. 导航、路由与通用件

- [x] F-0-1. `nav.js` 支持「协作/汇总」分组与组标题，删除任务排期子项及 `resolveRoute` 的 schedule 分支。
- [x] F-0-2. `Sidebar.jsx` + `index.css` 渲染组标题（小号灰字、组间距、暗色适配），折叠态不显示标题。
- [x] F-0-3. `Topbar` 项目切换器按路由上下文显隐（项目详情/项目内工作项显示；全局台账/预算/工作项隐藏）。
- [x] F-0-4. `/schedule`、`/ledger/:projectId`、`/changes`、`/achievements`、`/reviews`、`/analytics`、`/cockpit` 仅保留到新页面的重定向；删除对应旧页面组件与其专属 api/adapter。
- [x] F-0-5. 抽紧凑列表布局（页头+视图 Tabs+工具条+单卡表格+分页）、统一标签映射、KPI 指标条组件，不影响其他应用。
- [x] F-0-6. `src/api/project.js`、`src/api/task.js` 与 `backendAdapter.js` 对接新接口；页面不直接 fetch；被替换的旧 api 函数与 adapter 映射同批删除。

#### F-1. 项目列表（视觉标杆页）

- [x] F-1-1. `Projects.jsx` 紧凑 ONES 骨架：视图页签带计数、搜索/负责人/部门/排序/分页后端化。
- [x] F-1-2. 表格列、进度条、编号前缀、收藏、行进详情、列设置/密度/导出。
- [x] F-1-3. 新建/编辑表单与设置抽屉：名称、前缀、负责人、部门、起止、描述、状态（手动 runStage）、归档/删除。
- [x] F-1-4. 删除本页对已下线模块（变更/成果/评审/统计入口与旧统计字段）的引用和死代码。

#### F-2. 工作项（需求/任务/缺陷）

- [x] F-2-1. 全局 `WorkItems.jsx`：类型子页签 `全部/需求/任务/缺陷`（计数）+ 固定视图 全部/我负责的/我创建的；工具条放项目/状态/优先级/负责人/搜索，不重复类型下拉。
- [x] F-2-2. 表格列与右侧详情抽屉（属性、描述、评论/动态、附件、子任务），评论字段对齐。
- [x] F-2-3. 项目详情「工作项」Tab 复用同一表格与抽屉并固定 `projectId`；不做看板/甘特/自定义视图；删除旧排期/甘特/依赖相关前端入口与 api。

#### F-3. 台账（去审核的执行+经费汇总）

- [x] F-3-1. 全局 `Ledger.jsx` 删除中期/结项/终止 KPI、状态列、指导主管、结项审批时间及审核按钮，接入改造后的 stats/page 字段。
- [x] F-3-2. 筛选（部门/负责人/阶段/搜索）、导出、行跳转 `/projects/:id?tab=ledger`。
- [x] F-3-3. 项目详情「台账」Tab：进度、工作项完成、周期、预算执行摘要（只读）；移除 `milestone/*`、`terminate/*` 操作、api 与调用。
- [x] F-3-4. 删除旧 `LedgerDetail.jsx` 审批页组件及其路由 element，仅保留 `/ledger/:projectId` 重定向规则到详情台账 Tab。

#### F-4. 预算经费

- [x] F-4-1. 全局 `Budget.jsx` 改汇总页：KPI + 按项目汇总表 + 搜索/部门筛选（**说明：科目/部门维度切换位本期未落无效占位按钮，当前仅按项目汇总**）。
- [x] F-4-2. 项目详情「预算」Tab 迁移单项目能力：预算概况、科目、支出明细、登记/删除；按项目状态禁用登记。
- [x] F-4-3. 空预算/无支出/超支等边界展示与错误提示；删除旧预算页中依赖全局项目切换器的无效逻辑。

#### F-5. 项目详情骨架与精简报表

- [x] F-5-1. `ProjectDetail.jsx` Tab 调整为 8 项，支持 URL `tab`、刷新保持、浏览器返回定位。
- [x] F-5-2. 统一详情头部与概览/成员/文件/动态间距；负责人判定、成员排序沿用已修逻辑。
- [x] F-5-3. 「报表」Tab 落地 4 张图（状态分布、完成趋势、成员负载、逾期清单），使用 B6 接口；降级项按 B6-2 结论处理。
- [x] F-5-4. 设置抽屉显式字段提交，避免空 `applyNo` 唯一键冲突；删除已下线 Tab（成果/评审/变更等）的组件、api 与 adapter 分支。

#### F-6. 前端构建与死代码清理

- [x] F-6-1. `npm run build` 通过，无新增阻断性 eslint/编译错误（2026-12-18 最终构建 8.48s 通过）。
- [x] F-6-2. 全局搜索确认无 `/schedule`、`/ledger/:id` 死链、无已删页面 import、无未使用的 api/adapter 函数与组件；`src/mock` 中仅服务已下线页面的数据单独评估，确认无演示/测试用途后删除，否则在处置表标注保留原因（**结论：`src/mock` 为其他页面保留的 mock 演示夹具，`.env.development` 与 `.env.production` 均设 `VITE_USE_MOCK=false`，运行时不会加载；因被 `http.js` 动态 import，构建仍产出独立 mock chunk，已在处置表登记**）。

---

### 阶段三：前后端联调与浏览器验收

> 后端、前端均完成后统一进行；按 `AGENTS.md` 要求走真实用户路径，不以编译/接口通过代替点击验证。

- [x] V-1. 启动网关与各服务、前端 dev，确认登录与基础冒烟（gateway 6880 / system 6801 / project 6806 / Vite 8081 正常，admin 登录取数正常）。
- [x] V-2. 多角色浏览器验证（admin / 部门负责人 / 项目经理 / 成员至少各一），2026-12-18 无头 Edge(CDP) 真实点击结论：
  - 台账、预算汇总条数符合 ALL/COLLEGE/SELF：admin 项目/台账/预算 10 条，college1（部门负责人）项目 0 / 台账与预算 3 条，zhouyuwei（项目经理）8 条（进行中 5、已结项 2、已终止 1，预算 510000 / 支出 66300 / 13.0%），student1（成员）全部 0 条空态正常；关键字/阶段/部门筛选与空态、导出当前筛选 toast「导出任务已创建，可在异步任务中心下载」均通过。
  - 预算 KPI、按项目汇总、详情内登记/删除支出（登记 100 元后 KPI 更新 ¥100.00，删除恢复 ¥0.00）、空态与确认弹窗通过；**未在 UI 构造“超支”及非可编辑项目（如已结项/已终止）禁用态的真实数据，`canAdd=false` 禁用分支与超支 `warning` 仅代码走查确认**。
  - 项目列表视图计数、搜索/负责人/部门/排序、新建（空名 toast「请输入项目名称」，创建 TMPV 临时项目成功）、编辑、删除（确认后 toast 与列表消失）、执行阶段手动修改（进行中→已结项→进行中，头部标签与保存 toast 正确）、归档/取消归档（设置抽屉与详情更多菜单按钮随状态切换，toast 正确）通过。**归档修复记录**：原后端 `archived()/editProject()` 要求 `published==1`，而新建项目固定 `published=0` 且无发布入口，导致归档恒失败；已去掉该历史限制使归档真正可用，同时前端归档状态判断由 `status===3` 修正为枚举值 `ARCHIVED(2)`。
  - 工作项类型子页签计数（全部 5 / 需求 1 / 任务 4 / 缺陷 0）、我负责/我创建视图、新建缺陷后计数变化、行点击抽屉、发表评论、删除及恢复通过。
  - 详情 8 个 Tab（概览/工作项/台账/预算/报表/成员/文件/动态）URL 直开均渲染，`?tab=` 点击与 `history.back` 同步，报表 4 块正常，成员 1 人 / 文件 3 个 / 动态可见通过。
- [x] V-3. 旧路由重定向：`/schedule`、`/ledger/:id`、`/changes`、`/achievements`、`/reviews`、`/analytics`、`/cockpit` 均跳转新页面。
- [x] V-4. 空态、加载失败、无权限提示可读；Console 报错与失败网络请求清零。**修复记录**：`college1`/`student1` 调用 `/system/dept/list` 返回 403 触发全局 toast，已为请求层增加 `silent` 选项并在部门下拉静默请求；确认各角色页面无该提示与 Console 错误。
- [x] V-5. 缺陷修复后回归对应路径，均无 Console 错误；保留 `run1`~`run18` 脚本与 `shots/*.png` 截图（含 Projects 归档、执行阶段恢复等）。**环境限制/说明**：内置浏览器在 0x0 视口下无法点击截图，验收改用本机无头 Edge CDP（1440×960）。
- [x] V-6. 更新本清单与 B7/F/V 实测结论；本轮无新增 SQL；确认无无关文件改动（后端仅归档校验与 async export 筛选参数两处）。
- [x] V-7. 对照《废弃资产处置表》逐项关闭：代码删除已完成、保留接口/数据表均有原因、僵尸字段与未来 drop 建议已登记（补充 `src/mock` 保留行）。

---

## 四、明确不做（本期）

- 甘特图/任务排期、依赖、关键路径、里程碑编排、迭代、风险、看板、自定义视图、ONESQL。
  - 处理口径：**前端入口与无引用的后端接口删除；排期/依赖/里程碑数据表与历史数据保留。**
- 中期检查、结项验收、终止申请/审批等审核流。
  - 处理口径：**前端入口与无回调引用的后端接口/DTO 删除；审批单据表、审批记录与 workflow 配置保留。**
- 项目成果、项目评审、跨项目统计分析/驾驶舱、项目变更前端入口。
  - 处理口径：**前端代码删除；后端经引用核查后决定删除，变更等被 workflow 回调依赖的服务保留实现；业务表保留。**
- 预算按科目/部门的复杂可视化与自定义报表设计器（仅预留维度位）。
- 全局更换设计 token、改造其他应用页面（标杆验收后再推广）。
- 本期不 drop 任何数据库列/表；确需清理的历史结构单独出 SQL，由用户在线上执行。

## 五、废弃资产处置表（B0 核查后填写结论）

> 处置分类：`删除代码`（确认无引用的 Controller/Service/DTO/前端组件）、`原地改造`（保留能力但换口径/字段）、`保留数据`（表/列/审批记录，代码可删）、`保留代码`（存在回调/定时任务/Feign/导出等依赖，注明原因）。

| 资产 | 类型 | 处置 | 引用核查结论（B0 已核查） | 批次 |
| --- | --- | --- | --- | --- |
| `/project/task/schedule/*`（甘特、依赖、工期、里程碑编排） | 后端代码 | 删除代码、保留表 | 仅 `ProjectTaskServiceImpl` 两处调用（`removeByTask`、`hasDependency`）及已删的 `ProjectChangeEffectServiceImpl`；无定时任务/Feign/导出引用。删除 TaskScheduleController、TaskScheduleService(+Impl)、TaskSchedule/TaskDependency 及 Mapper、schedule VO、TaskDependencyDTO/TaskMilestoneDTO/TaskDurationDTO；表 `pmhub_task_schedule` 等保留 | B4 |
| `ledger/milestone/submit|audit`、`terminate/apply|audit`、`ledger/report` | 后端审批/导出 | 删除代码、保留单据表 | 仅 `ProjectLedgerServiceImpl`、`ProjectReportServiceImpl`、`MaterialNotifyJob`（只被 `/project/notify/scan` 调用）和旧前端 LedgerDetail/ProjectDetail 使用；workflow 无回调（`ApprovalFeignService` 只查审批轨迹）。删除 4 个审批端点、report 端点、Service 审批方法、Milestone/Terminate 实体/Mapper/枚举/DTO/VO、ProjectReportServiceImpl/ReportDocxBuilder/ProjectReportVO、MaterialNotifyJob、`/notify/scan`；审批单据表保留 | B3 |
| 项目变更（project 侧 inner/context/effect + workflow change 整包 + Feign + api DTO） | 后端代码 | 删除代码、保留表 | workflow 内除 change 包外仅监控指标 `changeEffect()` 与注释引用；无监听器/定时任务依赖（`ChangeEffectJob` 在 change 包内一并删）；`pmhub-api-workflow` 的 `ChangeEffectDTO`/`ProjectChangeSnapshotDTO` 仅被变更使用。删除 project 侧 `InnerChangeController`、`ProjectChangeContextController`、`IProjectChangeEffectService(+Impl)`、`ProjectChangeEffect(+Mapper/XML)`；workflow 侧 `change/**` 全部、`ChangeEffectJob`、`ProjectChangeFeignService`；监控 `changeEffect` + mapper 两个 count + XML；前端 `api/change.js`（已是死文件）、监控 B4 卡片在 F 阶段去掉；表 `pmhub_project_change`、`pmhub_change_node`、`pmhub_project_change_effect` 保留 | B5 + F |
| 项目成果 achievement | 后端模块 | 删除代码、保留表 | 仅 `ProjectReportServiceImpl`（同时删除）引用；前端 api 已无人引用。删除 Controller/Service(+Impl)/实体/Mapper/枚举/DTO/VO | B5 |
| 项目评审 review | 后端模块 | 删除代码、保留表 | 仅自身与 `ProjectReportServiceImpl` 引用。删除 ReviewController、IReviewService(+Impl)、ReviewAssign/ReviewItem/ReviewScore 及 Mapper/XML、Review 全部 DTO/VO | B5 |
| 统计驾驶舱 cockpit（project + workflow apply 侧） | 后端模块 | 删除代码、保留表 | 仅各自 Controller/Service/Mapper/VO 内部引用；前端 `api/cockpit.js` 已无人引用。删除 `ProjectCockpitController/IProjectCockpitService(+Impl)/ProjectCockpitMapper(+XML)/vo.cockpit.*`；删除 `ApplyCockpitController/IApplyCockpitService(+Impl)/ApplyCockpitVO` 及 `ProjectApplyMapper(+XML)` 中仅驾驶舱使用的 `countCockpitBy*`/`selectCockpitYears` | B5 |
| 旧 `ledger/stats` 审核类 KPI | 统计接口 | **原地改造** | 只被前端 Ledger.jsx 调用；改为精简 KPI（total/doing/finished/terminated/overallProgress/budgetTotal/spentTotal/executeRate），不新增重复接口 | B3 |
| `ledger/detail` 中期/结项字段 | VO/接口 | **原地瘦身** | 只被旧 LedgerDetail.jsx 使用；瘦身为项目详情台账 Tab 的只读摘要（进度、工作项完成、起止/计划时间、预算/支出/执行率），移除里程碑/终止/审核字段 | B3 |
| `ledger/page`、`ledger/export` | 查询/导出 | **原地改造** | 补已支出/执行率/工作项完成 x/y；导出列移除审核相关、加支出与执行率 | B3 |
| `/project/statistics`、`taskStatisticsByDate` | 首页统计 | **保留代码** | `Workbench.jsx` 和项目概览仍调用，不属于被删的统计分析页 | 保留 |
| 旧 `LedgerDetail.jsx`、`Schedule.jsx` | 前端组件 | 删除组件、只留路由重定向 | 路由表、菜单、跨页跳转、adapter | F-0/F-3 |
| `api/achievement.js`、`change.js`、`cockpit.js`、`review.js`、`schedule.js` | 前端代码 | 删除 | 全局 import 搜索已无引用，仅 `schedule.js` 被 `Schedule.jsx` 使用 | F 各批次 |
| `src/mock/*` | 前端演示夹具 | 保留代码 | 其他应用 mock 演示数据；`.env.development`/`.env.production` 均 `VITE_USE_MOCK=false`，运行时不会加载；因 `http.js` 动态 import 仍会产出独立 mock chunk，仅影响包体不影响功能，本期不删以免破坏 mock 演示入口 | F-6 |
| `Notify.jsx` 扫描按钮 + `projectNotifyScanApi` | 前端代码 | 删除 | 仅该页调用 `/project/notify/scan` | F-0 |
| 监控 B4「变更生效」卡片与 `monitorUtils` B4 | 前端代码 | 删除 | 对应后端 `change-effect` 指标已删 | F-0 |
| `counselor_id/college_leader_id/school_leader_id`、`created_by` 等列 | 数据库列 | 保留数据 | 审批人字段仍是 `ApproverResolver` 与 DTO 协议；`pmhub_project_task.created_by` 继续作为“我创建的”过滤依据 | 不 drop |
| 排期、审批、变更、成果、评审、驾驶舱相关表 | 数据库表 | 保留数据 | 历史单据与审计留痕；监控 change-effect SQL 若保留也仍可读 | 不 drop |
| 预算跨项目 overview / 按项目聚合 | 新增接口 | 新增（原系统缺失） | `GET /project/expense/overview`、`GET /project/expense/page-by-project`，接入 `ProjectScopeResolver` | B2 |

> 结论列已按 B0 核查结果填写；后续如新增删除项需同步补充本表。
