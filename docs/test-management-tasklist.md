# 测试管理对齐改造任务清单



* 日期：2026-12-18
* 配套设计：`docs/test-management-design.md`
* 调研依据：`docs/ones-test-management-research.md`
* 口径：测试管理父菜单下 概览 / 用例 / 计划 / 测试 四个子菜单；不保留配置中心；多团队共用用例库；关联工作项与缺陷对接 `pmhub_project_task`；报告实时聚合（不留痕）；导入导出复用现有异步框架
* 使用方式：每完成一项把 `[ ]` 改为 `[x]`；每个阶段必须完成代码自查、单元测试和浏览器真实路径验收后，再进入下一阶段

## 0. 开工前确认（按设计文档第 0 节默认口径确认）

* [x] 用例库共享后默认「所有登录用户可查看」，写操作按权限配置 / 管理员
* [x] 「提缺陷」直接写 `pmhub_project_task`（`workItemType='BUG'`）并复用其 `seq_no` / `identifier` 编号生成
* [x] 报告「导出文档」格式 `.docx`（复用现有 POI 依赖，未引新依赖）
* [x] 测试阶段默认维持 UNIT / INTEGRATION / SYSTEM / RELEASE / REGRESSION 5 项（已支持计划属性中配置阶段选项与自定义属性）
* [x] 历史数据：既有 `tc_case` / `tc_module` 按 `project_id` 生成默认用例库并回填 `library_id`；`tc_report.snapshot_json` 停用不删列

***

## P0 数据与底座

### 0.1 SQL 脚本 `sql/2026-12-18-test-module-align.sql`

* [x] 新建脚本，全部幂等（`CREATE TABLE IF NOT EXISTS` / `INSERT IGNORE` / 删列删索引前查 `information_schema`）
* [x] 新建表：`tc_library`、`tc_library_favorite`、`tc_library_permission`
* [x] 新建表：`tc_case_property`、`tc_case_property_config`、`tc_case_property_value`
* [x] 新建表：`tc_plan_config`、`tc_plan_permission`、`tc_work_item_link`
* [x] 新建表：`tc_report_template`
* [x] 初始化 11 个系统用例属性（含 priority / caseType 可编辑选项）
* [x] 初始化内置「默认配置」用例属性配置（`system_flag=1`）
* [x] 初始化默认报告模板（OVERVIEW / CASE\_RESULT\_DIST / CASE\_MODULE\_DIST / DEFECT\_PRIORITY\_DIST / DEFECT\_LIST / RICH\_TEXT）
* [x] 按 `tc_case` / `tc_module` 的 `project_id` 建用例库并回填 `library_id`
* [x] 改造 `tc_module`：加 `library_id`、建新索引、删 `project_id` 与旧索引
* [x] 改造 `tc_case`：加 `library_id` / `deleted_by` / `deleted_time`，`remark` 改 `TEXT`，换唯一键 `uk_library_no(library_id, case_no)`，删 `project_id`
* [x] 改造 `tc_plan`：加 `owner_ids` / `owner_names` 并用旧负责人回填
* [x] 改造 `tc_plan_case`：加 `result_remark` / `executed_by_id` / `executed_by_name`
* [x] 改造 `tc_report`：加 `template_id`（存量置默认模板）；`snapshot_json` 停用（保留列）
* [x] 本地 `pmhub-project` 库连续执行两遍脚本无报错

### 0.2 实体、Mapper 与 DTO/VO

* [x] 新增实体：`TcLibrary`、`TcLibraryFavorite`、`TcLibraryPermission`
* [x] 新增实体：`TcCaseProperty`、`TcCasePropertyConfig`、`TcCasePropertyValue`
* [x] 新增实体：`TcPlanConfig`、`TcPlanPermission`、`TcWorkItemLink`、`TcReportTemplate`
* [x] 改造实体：`TcCase`、`TcModule`、`TcPlan`、`TcPlanCase`、`TcReport`
* [x] 对应 Mapper 接口与需要的 XML 统计 SQL
* [x] DTO/VO：属性保存、用例保存 / 批量、模块树、计划保存 / 批量、执行保存、配置矩阵、报告详情聚合 VO 等
* [x] 入参校验（非空、长度、枚举合法值、ID 归属校验）

### 0.3 公共底座

* [x] `TestAccessGuard`：用例库 5 项权限判断（管理员 / 创建人 / `tc_library_permission` 的 ROLE 与 USER）
* [x] `TestAccessGuard`：计划 / 报告沿用 `ProjectAccessGuard` + `tc_plan_permission` 追加授权
* [x] 枚举 / 常量类：执行结果、执行配置矩阵、报告组件类型、用例属性类型、工作项优先级 / 状态映射
* [x] `TestWorkItemLinkService`：关联增删查、工作项存在与项目归属校验、工作项摘要 VO
* [x] 工作项选择器数据源（复用现有工作项列表接口）

***

## P1 用例（后端 + 前端）

### 1.1 后端

* [x] `TestLibraryController/Service`：list（搜索 + 用例数 + 收藏）、detail、save、delete、favorite、permission list/save
* [x] `TestCasePropertyController/Service`：property list / save / delete；property-config list / detail / save / copy / delete
* [x] 模块接口（`TestCaseController`）：tree（含计数）、save（层级 ≤ 12 校验）、delete（有子模块 / 子用例禁删）、move（排序 / 换父）
* [x] 用例分页：`libraryId` + `moduleId`（含虚拟 `__none__` 无所属模块）+ `includeSub` + `priority` + `caseType` + `keyword` + `sort`
* [x] 用例详情：步骤、自定义属性值、关联工作项、关联缺陷
* [x] 用例保存：步骤整组重写、备注富文本、自定义属性值、工作项 / 缺陷关联整组重写
* [x] 用例编号：`library_id` 内递增 `TC-xxx`
* [x] 用例复制、删除（软删写 `deleted_by/deleted_time`）、启停 toggle
* [x] 用例批量：`MOVE` / `COPY` / `DELETE` / `LINK_PLAN`
* [x] 回收站：page、restore、purge、clear
* [x] 导入导出：模板下载、导入（异步 + 错误文件）、导出（异步，选中 / 全部）
* [x] 单元测试：用例服务正常 / 边界 / 非法参数 / 依赖异常（已补 `TestCaseServiceImplTest` 16 个用例，覆盖保存、编号生成与重试、软删、批量 MOVE、参数校验等）

### 1.2 前端

* [x] 路由与菜单：`/test/cases`（「用例」父菜单项不变）
* [x] 用例库列表页：搜索、表格（名称★ / 用例数 / 更新时间 / 设置）、新建用例库弹窗
* [x] 用例库详情页：用例库下拉切换、页签（用例 / 用例库设置）
* [x] 左栏功能模块树：多层展开、新建 / 重命名 / 删除 / 移动、排序、所有用例与无所属模块计数
* [x] 工具栏：导入用例▾、导出用例▾、新建用例；批量 关联测试计划 / 移动 / 复制 / 删除；布局（详情 / 表格）、含子模块、排序、筛选、搜索、计数条
* [x] 右侧详情面板：编号 + 操作图标、上一条 / 下一条、前置条件、步骤表、备注、属性、关联工作项 / 关联缺陷
* [x] 新建 / 编辑用例弹窗：步骤拖拽排序、富文本备注、关联工作项 / 缺陷、继续创建下一个、属性必填校验
* [x] 工作项选择器弹窗（项目 / 类型 / 搜索，缺陷选择固定 BUG）
* [x] 用例库设置页 6 个页签：用例库信息、用例属性、属性配置、权限配置、回收站、删除用例库
* [x] `src/api/test.js` 新增接口函数；`src/lib/backendAdapter.js` 补 `{rows,total}` → `{list,total}` 映射
* [x] 空态、必填提示、失败提示
* [x] `npm run build` 通过

***

## P2 概览与计划（后端 + 前端）

### 2.1 后端

* [x] `TestOverviewController`：`GET /project/test/overview`（我负责的 / 未完成的计划、共享用例库 + 用例数 + 收藏）
* [x] 计划分页：`projectId` + `status` + `keyword` + `sort`，行含结果分布
* [x] 计划详情：plan（负责人多选、状态、统计、合并后的执行配置）+ cases + 已关联报告
* [x] 计划保存（负责人多选、测试阶段、关联项目）、状态流转 `plan/status`、删除
* [x] 添加关联用例 `addCases`（跨用例库多选，重复跳过，返回 added/skipped）
* [x] 移除用例、批量 `case/batch`（SET\_EXECUTOR / SET\_RESULT / REMOVE / LINK\_PLAN）
* [x] 计划用例导出 `plan/exportCases`（`PlanCaseExportAsyncExecutor`）
* [x] `GET /plan/case/detail/{planCaseId}`：含 prevId/nextId、用例关联工作项、执行结果关联工作项、合并执行配置
* [x] `POST /plan/execute`：步骤级 actual/result、resultRemark；按合并执行配置校验（stepActual / remark / needDefect）；重算 `case_total/case_executed/pass_rate` 写回
* [x] `POST /plan/executeAll`（全部未执行标通过）
* [x] 工作项关联：`workItem/add`、`workItem/remove`
* [x] 提缺陷 `plan/case/defect`：在计划关联项目新建 BUG 工作项 + 关联记录（同一事务，复用项目工作项编号生成）
* [x] 执行配置：`GET/POST /plan/config`（PLAN / PROJECT 默认、设为项目默认）
* [x] 计划属性（测试阶段选项 + 自定义属性）：新增 `tc_plan_property` / `tc_plan_property_value` 两张表与 `GET/POST /plan/property/config` 接口；测试阶段选项可配置（默认 5 项），自定义属性支持单行文本/数字/单选菜单、必填、启用与排序；新建/编辑计划弹窗与计划设置「计划属性」页签接入，计划详情返回 `properties/propertyValues/stageOptions`
* [x] 计划权限 list/save
* [x] `GET /plan/reports`（查看测试报告 (N) 下拉）
* [x] 单元测试（执行校验各分支、跨库加用例、提缺陷事务回滚、编号并发）：已补 `TestPlanServiceImplTest` 12 个用例与 `TestPlanPropertyServiceTest` 16 个用例，覆盖步骤结果/备注/缺陷必填校验、跨库加用例去重、提缺陷新建 BUG 并关联、事务注解校验、阶段与自定义属性校验及保存

### 2.2 前端

* [x] 菜单与路由：`nav.js` 新增「概览」`/test/overview`；计划详情 `/test/plans/:id`、计划设置 `/test/plans/:id/settings/:tab`、执行页 `/test/plans/:id/execute/:planCaseId`
* [x] 概览页：测试计划卡片（我负责的 / 未完成的、新建测试计划）+ 用例库卡片（星标、新建用例库）
* [x] 计划列表页：状态页签、排序 / 筛选 / 搜索、结果分布缩略条、执行 / 设置 / 删除
* [x] 新建 / 编辑计划弹窗：负责人多选、阶段、关联项目
* [x] 计划详情页：状态切换、导出用例、查看测试报告 (N)▾、添加关联用例弹窗（用例库 / 模块树 + 可选用例列表）、批量操作、进度条、表格列
* [x] 执行页：顶栏（返回、上下条、保存、保存并下一条）、左栏（用例信息、三个页签、按步骤执行表）、右栏（结果胶囊、最后执行时间、执行结果备注、关联缺陷 / 工作项、+ 关联已有、+ 提缺陷弹窗）
* [x] 执行页按矩阵提示必填项，保存时后端逐项校验并提示
* [x] 计划设置页 5 个页签：测试计划信息、计划属性（测试阶段选项 + 自定义属性）、执行配置（矩阵 + 设为项目默认）、权限配置、更多（删除）
* [x] 空态与失败提示
* [x] `npm run build` 通过

***

## P3 测试（报告，后端 + 前端）

### 3.1 后端

* [x] 报告分页：搜索、排序（创建时间）、列（创建人 / 关联项目 / 关联计划 / 测试人员 / 创建时间）
* [x] 报告保存：`templateId` + `planIds[]` + 测试人员 / 起止日期 / 总结
* [x] 报告详情实时聚合：`overview`、`plans[]`、`distribution`、`moduleDistribution`、`defectPriorityDistribution`（0–4 五级）、`defects[]`
* [x] 报告名称编辑 `report/rename`、总结保存、删除
* [x] 报告导出文档 `report/export`（`ReportExportAsyncExecutor`，按模板组件输出 docx）
* [x] 报告模板：list / detail / save / copy / delete（组件 JSON 校验：类型合法、去重 / 数量 ≤ 20）
* [x] 模板删除后报告详情回退默认模板渲染
* [x] 单元测试（聚合口径、空计划、缺陷被删后计数变化）：已补 `TestReportServiceImplTest` 4 个用例，覆盖活跃/已删计划过滤、同一缺陷重复关联去重、缺陷被删计数变化与优先级分布；测试中同步修正了已删计划与重复缺陷计入统计的问题

### 3.2 前端

* [x] 报告列表页 `/test/reports`：「报告模板」入口、搜索、排序、新建测试报告
* [x] 新建报告两步向导弹窗：① 名称 + 模板卡片（含管理报告模板入口）② 项目下拉 + 计划多选列表
* [x] 报告详情 `/test/reports/:id`：名称就地编辑、编辑组件、导出文档；组件渲染（概览含执行情况表与总结、结果分布、所属模块分布、缺陷优先级分布、关联缺陷列表）
* [x] 报告模板列表页 `/test/reports/templates` 与模板编辑页 `/test/reports/templates/:id/edit`（组件库：5 系统组件 + 富文本模板；上下移动排序、移除、标题编辑、富文本编辑、保存）
* [x] 模板编辑页拖拽排序与组件折叠：已实现 HTML5 拖拽手柄排序、单组件折叠/展开与全部折叠/展开，保留上移/下移按钮作为降级操作；浏览器实测拖拽后顺序变更且取消编辑不会保存默认模板
* [x] 空态（暂无数据 / 暂无缺陷列表）与失败提示
* [x] `npm run build` 通过

***

## P4 联调与验收

* [x] 后端编译：`mvn -o -pl pmhub-modules/pmhub-project -am -DskipTests package`
* [x] 后端单测通过：`pmhub-project` 模块 138 个测试全部通过（含历史 `TestConstantsTest` 13、`TestReportTemplateServiceTest` 25，以及新增 `TestPlanPropertyServiceTest` 16、`TestCaseServiceImplTest` 16、`TestPlanServiceImplTest` 12、`TestReportServiceImplTest` 4）
* [x] 前端构建：`cd pmhub-web && npm run build`
* [x] 本地执行 `sql/2026-12-18-test-module-align.sql` 与 `sql/2026-12-18-test-plan-property.sql`（均幂等，连续两遍）
* [x] 浏览器真实路径验收（`admin / 123456`，`http://localhost:8081`，2026-12-21 复验）：
  * [x] 概览：用例库卡片有数据（2 个用例库），顶部页签「我负责的 / 未完成的」正常渲染，空态文案正常
  * [x] 用例：新建用例真实落库（编号 TC-012/TC-013 生成）、详情面板与属性展示正常；模块一级/子模块新建、重命名、上移/下移、删除（含确认框与提示）逐项点击通过；批量复制、批量移动、批量删除、单条删除逐项点击通过；回收站还原、彻底删除、清空回收站逐项点击通过；导入导出通过接口验证异步任务成功（用例导出 14 条、计划用例导出 10 条，结果文件可下载）；验收临时模块与用例已清理，用例库恢复 11 条用例
  * [x] 计划：列表、详情、添加关联用例（选择 TC-011 成功入计划）、执行页选择「通过」保存成功；选择「失败」不填备注保存被拦截；关联已有工作项弹窗选择 MH2026-3 成功并显示计数；提缺陷弹窗创建临时缺陷 MH2026-5 成功并关联执行结果；验收临时计划、执行记录、关联与缺陷工作项已清理
  * [x] 计划设置：执行配置矩阵切换必填项并保存成功（提示「执行配置已保存」）；权限配置添加成员并保存成功（提示「权限配置已保存」）；计划属性页新增阶段选项 SMOKE/冒烟测试与必填单选自定义属性「测试环境」，保存后计划信息页必填拦截、回显、阶段切换、列表与新建弹窗动态展示均正常，随后已恢复默认 5 阶段并清理自定义属性
  * [x] 测试：模板列表 → 复制模板 → 编辑器添加富文本组件并保存（6→7 个组件）→ 新建报告两步向导 → 详情实时聚合（概览、执行情况表、结果分布、模块分布、缺陷分布空态）→ 编辑并保存总结 → 导出 docx 下载校验（包含概览/分布/缺陷列表/总结文字）；报告模板编辑页单组件折叠/展开、全部折叠/展开、拖拽排序（第二组件拖到第一位后顺序变更）逐项点击通过，取消编辑弹出「放弃修改」且默认模板未被修改；验收报告与副本模板已清理
* [x] 验收发现问题先修复并重新验证：
  * 执行页「返回」未触发脏数据确认 → 已改为有未保存修改时弹确认框
  * 报告详情默认模板下概览与富文本「总结」重复展示 → 模板已有「总结」组件时概览不再重复，编辑入口收敛到「总结」组件
  * 计划设置执行配置按钮文案「更新信息」→「保存执行配置」
  * 单测发现 `normalizeMatrix` 入参缺失字段未回落系统默认（FAIL 备注必填会丢失）→ 已修复并补单测
* [x] 更新受影响文档 / 脚本（本清单已回填）
* [x] 交付前检查（AGENTS.md 第 6 节）：未改无关文件；前后端可编译构建；新增接口有校验与空值处理；页面动作真实落库；核心链路已浏览器验证

***

## 进度记录

| 阶段        | 状态  | 完成时间       | 备注                                               |
| --------- | --- | ---------- | ------------------------------------------------ |
| 0 开工前确认   | 已完成 | 2026-12-18 | 按设计文档第 0 节默认口径执行                                |
| P0 数据与底座  | 已完成 | 2026-12-18 | SQL 幂等执行两遍；实体 / Mapper / 底座完成                   |
| P1 用例     | 已完成 | 2026-12-21 | 前后端完成并构建；用例服务 16 个单测通过；模块增删改/排序、批量复制/移动/删除、回收站还原/彻底删除/清空均浏览器逐项验收通过 |
| P2 概览与计划  | 已完成 | 2026-12-21 | 前后端完成并构建；计划属性（阶段选项可配置 + 轻量自定义属性）已完成并通过 16 个单测与浏览器验收；执行/提缺陷 12 个单测通过；执行配置/权限/提缺陷/关联工作项浏览器验收通过 |
| P3 测试（报告） | 已完成 | 2026-12-21 | 实时聚合 + 模板 + docx 导出验证通过；聚合 4 个单测通过并修正已删计划/重复缺陷统计；模板拖拽排序与折叠浏览器验收通过 |
| P4 联调与验收  | 已完成 | 2026-12-21 | 138 个单测通过、前后端构建通过、核心链路与补齐项浏览器验收通过、验收临时数据已清理 |