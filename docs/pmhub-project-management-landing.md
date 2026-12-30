# PMHub 项目管理模块改造落地文档（对标 ONES）



* 适用范围：PMHub「项目管理」应用（项目列表、项目详情、工作项、我的工作项、项目内排期 / 报表 / 台账 / 预算 / 变更 / 成果、项目设置）

* 不改范围：测试管理、申报审批、提醒中心、监控中心、系统管理

* 参考原型：ONES Project 项目管理（项目列表公共视图、可配置项目组件、统一工作项、视图与详情页骨架）

* 日期：2026-12-17

## 1. 改造目标

把 PMHub 项目管理从 “9 个平铺菜单 + 固定 7 个页签 + 一张任务表” 收拢为 ONES 的三层结构：



1. **项目列表**：公共视图 + 服务端筛选 / 排序 + 模板化新建。

2. **项目内组件页签**：按项目模板显示（概览、工作项、排期、报表、成员、文件、动态，以及科研类的台账、预算、变更、成果）。

3. **统一工作项**：需求 / 任务 / 缺陷三类共用一张表、一套视图、一套详情页骨架；新建 / 编辑 / 详情不再区分 “任务页” 和 “项目内工作项页”。

## 2. 功能取舍清单（本稿默认拍板，可直接改表）

### 2.1 采纳 ONES 的做法



| ONES 能力  | 在 PMHub 的落地方式                                                                      |
| -------- | ---------------------------------------------------------------------------------- |
| 项目列表公共视图 | 项目页签改为：全部项目、在研、中期已通过、已结项、已终止、已归档；筛选 / 排序 / 分页全部走服务端                                |
| 项目模板     | 精简为 3 个：科研项目、研发项目、通用协作；模板决定项目内显示哪些组件与阶段初始值                                         |
| 项目组件化导航  | 项目详情页签由模板 + 项目设置决定，不再写死 7 个页签；设置页勾选启停、调整顺序                                         |
| 统一工作项    | `pmhub_project_task` 扩展为工作项：增加类型（需求 / 任务 / 缺陷）、编号（项目前缀 - 序号）、父子关系、开始 / 结束 / 截止时间   |
| 工作项列表视图  | 表格布局 + 视图页签（全部 / 我负责的 / 未开始 / 进行中 / 已完成 / 已逾期）+ 基础筛选 + 排序 + 分组 + 列设置 + 保存公共 / 私有视图 |
| 工作项详情页骨架 | 标题 + 编号、属性区、描述、子工作项、关联工作项、动态 / 评论、附件、关注者；复用现有 detail/queryChildTask/log/comment 接口 |
| 统一新建弹窗   | 弹窗内可切换所属项目、工作项类型，按类型展示字段，支持 “继续创建下一个”                                              |
| 甘特图      | 把现有排期页升级为按日期刻度绘制的时间轴甘特图，保留依赖、工期、里程碑、关键路径                                           |
| 项目内报表    | 预置 5 张：工作项状态分布、逾期清单、成员工工作量、需求 / 缺陷趋势、燃尽图                                           |
| 项目设置     | 项目基本信息 / 状态、成员与角色、组件开关与顺序、工作项类型开关                                                  |

### 2.2 ONES 有但本期不做



| ONES 能力                                                             | 处理                                           |
| ------------------------------------------------------------------- | -------------------------------------------- |
| 迭代 Sprint、史诗 Epic、用户故事、发布 Release、路线图、基线、里程碑 / 交付物组件                | 不做。保留 PMHub 现有项目阶段 + 里程碑 + 排期                |
| ONESQL 高级筛选、看板 / 卡片工作项视图                                            | 不做。首期只做表格视图与基础筛选；看板二期评估                      |
| 自定义工作项类型、自定义字段设计器、工作流编辑器、属性联动、工作项审批、可疑分析、关系追溯图、版本对比                 | 不做。三类工作项字段在代码内固定                             |
| 工时登记、成员排期日历、资源管理                                                    | 不做界面。`pmhub_project_task_work_time` 表保留，二期评估 |
| 项目集、效能仪表盘、ONES Wiki、ONES Desk、流水线集成、应用中心、AI 助手、工作项通知 / 提醒计划、权限矩阵编辑器 | 不做。通知沿用现有提醒中心                                |
| 概览拖拽小组件、全屏 / 播放模式                                                   | 不做。概览固定卡片布局                                  |

### 2.3 PMHub 现有需要删除 / 合并的



| 现状                                              | 处理                                   | 说明                                                                      |
| ----------------------------------------------- | ------------------------------------ | ----------------------------------------------------------------------- |
| 侧栏独立「任务排期」页 `/schedule`                         | **删除页面**，并入项目详情「排期」页签                | 复用现有 `/project/task/schedule/*`、dependency 接口；`/schedule` 重定向到当前项目的排期页签 |
| 侧栏独立「项目台账」页 `/ledger`                           | **删除列表页**，台账作为项目详情「台账」页签；统计卡并入项目列表顶部 | 保留 `/ledger/:projectId` 详情页与中期 / 结项提交审核能力，入口改到项目详情                      |
| 侧栏独立「预算经费」页 `/budget`                           | **删除独立页**，改为项目详情「预算」页签               | 页面改为跟随当前项目，不再要求手动选择项目                                                   |
| 项目详情旧「工作项」表格与旧「新建工作项」弹窗                         | **删除重写**                             | 替换为统一 WorkItemTable + WorkItemCreateModal                               |
| 「我的任务」页面                                        | **删除重写**为「我的工作项」                     | 复用 `queryMyTaskList`，新增类型 / 视图筛选                                        |
| 项目列表前端负责人过滤、前端排序、当前页 CSV 导出                     | **删除**                               | 改服务端筛选 / 排序；导出改为服务端全量导出                                                 |
| 新建项目弹窗的「承担部门」下拉（当前 value 恒为 null、onChange 为空实现） | **删除**                               | 部门信息由项目负责人 / 成员带出，或二期再补真实字段                                             |
| 项目列表顶部「更多 → 批量归档 / 批量删除」                        | **保留**但改为服务端批量接口                     | 当前为前端循环单条调用                                                             |

### 2.4 PMHub 保留（科研特色，不进 ONES 体系）

项目申报 / 立项同步（申报审批应用）、~~项目台账的中期检查与结项验收~~、项目变更审批、~~项目评审（排名公示 / 我的评审 / 评分指标）、项目成果~~、预算经费、统计分析（全局数据统计）、测试管理三页。

## 3. 目标信息架构与路由

### 3.1 侧栏「项目管理」



| 菜单       | 路由                                                | 变化                            |
| -------- | ------------------------------------------------- | ----------------------------- |
| 项目       | `/projects`                                       | 重写：公共视图、服务端筛选 / 排序、模板化新建      |
| 我的工作项    | `/work-items`（原 `/tasks` 重定向）                     | 重写                            |
| 项目变更     | `/changes`                                        | 保留                            |
| 项目成果     | `/achievements`                                   | 保留                            |
| 项目评审     | `/reviews`                                        | 保留                            |
| 数据统计     | `/analytics`                                      | 保留（原统计分析）                     |
| ~~项目台账~~ | `/ledger` → `/projects?view=ledger`               | 删除列表页；`/ledger/:projectId` 保留 |
| ~~任务排期~~ | `/schedule` → `/projects/:projectId?tab=schedule` | 删除独立页                         |
| ~~预算经费~~ | `/budget` → `/projects/:projectId?tab=budget`     | 删除独立页                         |

同步更新 `nav.js`、`AppRoutes.jsx`（旧路径做 `<Navigate>` 兼容）、`sys_menu` 菜单 SQL。

### 3.2 项目详情组件页签



| 页签 key       | 名称  | 科研项目 | 研发项目 | 通用协作 | 内容                                   |
| ------------ | --- | ---- | ---- | ---- | ------------------------------------ |
| overview     | 概览  | ✓    | ✓    | ✓    | 项目简介、工作项完成情况、阶段进度、基本信息、最近动态、燃尽图      |
| work-items   | 工作项 | ✓    | ✓    | ✓    | 统一工作项视图组件                            |
| schedule     | 排期  | ✓    | ✓    | ✓    | 时间轴甘特图、依赖、工期、里程碑、重算                  |
| reports      | 报表  | ✓    | ✓    | —    | 项目内预置报表                              |
| ledger       | 台账  | ✓    | —    | —    | 中期检查、结项验收、终止申请（复用 LedgerDetail 内容）   |
| budget       | 预算  | ✓    | —    | —    | 预算汇总、支出明细、登记支出                       |
| changes      | 变更  | ✓    | ✓    | ✓    | 项目变更记录与发起变更                          |
| achievements | 成果  | ✓    | ✓    | ✓    | 项目成果列表与登记                            |
| members      | 成员  | ✓    | ✓    | ✓    | 成员列表、添加 / 移除、项目角色                    |
| files        | 文件  | ✓    | ✓    | ✓    | 项目文件列表、上传、重命名、删除                     |
| activity     | 动态  | ✓    | ✓    | ✓    | 项目动态                                 |
| settings     | 设置  | 仅管理员 | 仅管理员 | 仅管理员 | 嵌项目设置页或独立路由 `/projects/:id/settings` |

页签显隐与顺序来自项目组件配置；首期可用「项目模板 → 默认组件列表」+「项目设置里勾选开关、上下移动」实现，不必做 ONES 的拖拽组件库。

## 4. 前端改造方案

### 4.1 文件清单

新增：



| 文件                                                   | 作用                                                                                                   |
| ---------------------------------------------------- | ---------------------------------------------------------------------------------------------------- |
| `src/pages/projects/ProjectList.jsx`                 | 新项目列表（替换 `Projects.jsx` 主体）                                                                          |
| `src/pages/projects/ProjectDetail.jsx`               | 新项目详情壳（页签动态渲染），拆分为 `components/project/*` 子页签                                                        |
| `src/pages/workitems/MyWorkItems.jsx`                | 我的工作项                                                                                                |
| `src/components/workitem/WorkItemView.jsx`           | 统一工作项视图：视图页签 + 工具栏 + 筛选 + 表格 + 批量操作                                                                  |
| `src/components/workitem/WorkItemFilterPanel.jsx`    | 基础筛选面板（类型 / 状态 / 优先级 / 负责人 / 阶段 / 截止日期 / 关键词）                                                        |
| `src/components/workitem/WorkItemColumnSettings.jsx` | 列显示与顺序配置                                                                                             |
| `src/components/workitem/WorkItemViewModal.jsx`      | 保存 / 管理公共、私有视图                                                                                       |
| `src/components/workitem/WorkItemCreateModal.jsx`    | 新建工作项（切换项目 / 类型，继续创建下一个）                                                                             |
| `src/components/workitem/WorkItemDetailDrawer.jsx`   | 工作项详情（属性、描述、子工作项、关联、动态、评论、关注者）                                                                       |
| `src/components/workitem/WorkItemTable.jsx`          | 表格（层级展开、行内改状态 / 负责人、勾选）                                                                              |
| `src/components/workitem/GanttChart.jsx`             | 时间轴甘特图（日期刻度、条、依赖线、里程碑菱形、今日线）                                                                         |
| `src/components/project/ProjectTabs.jsx`             | 项目内组件页签渲染                                                                                            |
| `src/components/project/tabs/*.jsx`                  | overview / work-items / schedule / reports / ledger / budget / members / files / activity / settings |
| `src/api/workitem.js`                                | 工作项与视图 API（包装现有 `/project/task/*` + 新接口）                                                             |
| `src/api/projectView.js`                             | 项目列表视图、项目组件配置 API                                                                                    |

修改：`layout/nav.js`、`router/AppRoutes.jsx`、`api/project.js`、`api/task.js`、`api/schedule.js`、`lib/backendAdapter.js`、`store/project.js`（当前项目上下文）。

删除：旧 `pages/Projects.jsx`、`pages/ProjectDetail.jsx`、`pages/Tasks.jsx`、`pages/Schedule.jsx`、`pages/Ledger.jsx`、`pages/Budget.jsx`（内容迁移到 components/project/tabs；`LedgerDetail.jsx` 保留为台账页签内容组件）。

### 4.2 页面级设计规范

**项目列表（**`/projects`**）**



* 页头：标题「项目」；下方公共视图页签：全部项目 / 在研 / 中期已通过 / 已结项 / 已终止 / 已归档（`runStage` + `archived` 参数）。

* 工具栏：左侧「新建项目」主按钮 + 共 N 个；右侧：视图管理（保存视图）、筛选、搜索框（项目名称 / 标识 / 负责人）、表格 / 卡片切换、列设置。

* 表格列：项目名称（图标 + 名称 + 收藏星标）、项目状态、项目负责人、工作项完成度、工作项数、截止时间、操作；列顺序 / 显隐可配置并持久化到 localStorage（首期不做服务端项目视图）。

* 筛选弹层：项目负责人、项目类型、承担部门（如后端有值）；「清除筛选」。

* 行为：点击行进入 `/projects/:id` 并设置顶部当前项目；操作菜单：打开、收藏 / 取消收藏、归档 / 取消归档、删除（确认弹窗）。

* 新建项目弹窗：项目名称（必填）、项目模板（科研项目 / 研发项目 / 通用协作）、项目负责人、开始 / 结束时间、项目简介、项目成员（可选）；创建后自动写入负责人为成员并按模板初始化阶段。

* 分页：服务端分页；导出：调用后端导出接口（全部符合当前筛选的数据），不再前端拼 CSV。

**项目详情壳**



* 顶部：项目图标、项目名称、状态 Tag、收藏、更多（导出结项报告 / 归档 / 删除）、设置按钮。

* 二级页签由 `ProjectTabs` 渲染；当前页签写进 URL `?tab=`；切换不刷新页面。

* 顶部「项目：xxx ▾」切换项目时整页数据刷新（沿用 `useProjectStore`）。

**工作项页签 / 我的工作项（共用&#x20;**`WorkItemView`**）**



* 顶部视图页签：全部、我负责的、未开始、进行中、已完成、已逾期（项目内再加「需求 / 任务 / 缺陷」类型页签或合并进筛选，二选一，默认用类型筛选下拉）。

* 工具栏：`+ 新建工作项`（主按钮）、批量操作（批量改负责人 / 状态 / 优先级 / 删除，勾选后出现）、右侧：筛选（带条件数徽标）、搜索、列设置、保存视图。

* 筛选面板：工作项类型、状态、优先级、负责人、所属阶段、截止日期区间、关键词（名称 / 编号）。

* 表格列默认：编号、工作项名称（层级缩进 + 展开箭头）、类型、状态、优先级、负责人、所属阶段、进度、开始 / 结束 / 截止时间、操作；列设置可调整。

* 行内交互：点击行打开详情抽屉；双击标题可快捷改名；状态、负责人、优先级在行内用轻量下拉修改（走真实接口）。

* 分页：服务端分页 `{ list, total }`。

* 空态：「暂无工作项」+ 新建按钮；加载态用 DataTable loading；失败 toast + 保留原数据。

* 视图：保存视图弹窗可填名称、选择公共 / 私有；视图列表支持应用、删除（首期仅项目内公共 / 私有视图）。

**工作项详情抽屉**



* 头部：编号（`PREFIX-123`）+ 标题（可编辑）+ 关闭。

* 属性区：状态、优先级、负责人、工作项类型、所属阶段、开始 / 结束 / 截止时间、进度、创建人、创建时间。

* 页签：详情（描述富文本 / 纯文本）、子工作项（列表 + 新建）、关联工作项（添加 / 移除）、动态（时间线，含评论输入框）、附件（如已有文件接口）。

* 所有修改即时调用 `taskEditApi` 并刷新；失败 toast 并回滚显示。

**排期页签（甘特图）**



* 顶部工具条：日期范围（本月 / 本季度 / 自定义）、今天定位、新增依赖、重算排期、显示关键路径开关。

* 左侧任务树：按阶段分组；右侧时间轴：按天 / 周刻度绘制任务条（开始～结束）、进度填充、里程碑菱形、依赖连线、今日竖线；条可拖拽调整起止（调 `duration`/ 编辑接口，首期可只读 + 弹窗改工期）。

* 下方依赖列表（前置 / 后置 / 删除）；点击任务条打开工作项详情抽屉。

**报表页签**



* 预置 5 张卡片：工作项状态分布（环形）、逾期清单（表格）、成员工工作量（横向条形）、需求 / 缺陷趋势（折线）、燃尽图（折线 + 理想线，复用 `burnDownApi`）；支持按阶段 / 时间范围筛选。

**台账 / 预算 / 变更 / 成果页签**



* 台账：复用 LedgerDetail 的统计与操作（中期检查提交、结项验收提交、终止申请），显示预算执行与指导主管。

* 预算：复用 Budget 的汇总卡 + 支出表 + 登记支出弹窗，项目固定为当前项目。

* 变更、成果：复用 Changes/Achievements 的列表与弹窗，默认按当前项目过滤，可切换查看本项目全部。

**项目设置（**`/projects/:id/settings`**&#x20;或抽屉）**



* 基本信息：名称、状态、开始 / 结束时间、简介、负责人（只读或可改）。

* 组件开关与顺序：勾选页签、上下移动、保存。

* 成员与角色：列表、添加、移除（负责人不可移除）。

### 4.3 交互与工程约束



* 页面不直接 `fetch`，统一走 `src/api/*`；字段差异在 `backendAdapter.js` 映射。

* 复用 `ui/` 现有组件（Page、PageHeader、Toolbar、Tabs、DataTable、Dropdown、Modal、Drawer、Select、Input、toast、ConfirmModal），不引入新 UI 库。

* 表格样式对齐现有 `pmhub-web` 设计规范与深色模式；行高、表头、列宽参考 ONES 密度但不改全局主题。

* URL 状态：`?tab=`、`?view=`、分页 / 筛选可选写入 query，刷新可恢复。

## 5. 后端与数据改造

### 5.1 接口清单

**复用（基本不改）**



| 接口                                                                                                                             | 用途               |
| ------------------------------------------------------------------------------------------------------------------------------ | ---------------- |
| `/project/list`、`/project/detail`、`/project/add`、`/project/edit`、`/project/delete`、`/project/archive`、`/project/cancelArchive` | 项目基础             |
| `/project/collect`、`/project/cancelCollect`                                                                                    | 收藏               |
| \`/project/stage/list                                                                                                          | add              |
| \`/project/member/list                                                                                                         | inviteMemberList |
| `/project/log/list`                                                                                                            | 项目动态             |
| \`/project/task/list                                                                                                           | detail           |
| `/project/task/import`、`/project/task/export`、`/project/task/exportAll`                                                        | 导入导出（异步任务）       |
| \`/project/task/schedule/gantt                                                                                                 | recalc           |

**扩展现有接口**



| 接口                                           | 新增参数 / 返回                                                                                                                                                                              |
| -------------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `POST /project/list`                         | 请求增加 `ownerId`、`archived`、`sortField`、`sortOrder`、`runStage`（数组或单值）；返回补齐 `workItemCount`、`closeEndTime`；服务端分页                                                                          |
| `POST /project/add`                          | 增加 `templateCode`、`leaderId`、`beginTime`、`endTime`、`memberIds`；创建时初始化阶段、写入负责人成员、生成 `prefix`                                                                                            |
| `POST /project/task/list`、`/queryMyTaskList` | 增加 `workItemType`、`keyword`、`statusList`、`executorId`、`stageId`、`dueBegin/dueEnd`、`sortField`、`sortOrder`；返回增加 `identifier`、`workItemType`、`startTime/endTime`、`parentId`、`childCount` |
| `POST /project/task/add`                     | 增加 `workItemType`、`parentId`、`stageId`、`beginTime/endTime`（复用现有字段）；服务端生成 `identifier`（`prefix + 自增序号`）                                                                                 |
| `GET /project/task/schedule/gantt`           | 返回任务增加 `startTime`、`endTime`、`progress`、`milestone`、`critical`、`assigneeName`、`workItemType`（已基本具备，补齐并统一日期格式）                                                                          |

**新增接口**



| 方法   | 路径                                       | 说明                                                            |
| ---- | ---------------------------------------- | ------------------------------------------------------------- |
| GET  | `/project/workItem/view/list?projectId=` | 当前项目的工作项视图（公共 + 我的私有）                                         |
| POST | `/project/workItem/view/save`            | 保存 / 更新视图（名称、scope、filterJson、sortJson、columnsJson、isDefault） |
| POST | `/project/workItem/view/delete`          | 删除视图（仅创建者或管理员）                                                |
| GET  | `/project/component/list?projectId=`     | 项目组件配置                                                        |
| POST | `/project/component/save`                | 保存组件显隐与顺序                                                     |
| POST | `/project/exportAll`                     | 按当前筛选导出全部项目（异步任务，返回任务 id）                                     |

### 5.2 数据库变更（脚本：`sql/2026-12-17-project-management-refactor.sql`）

> 线上只执行数据库层面的 SQL 脚本，代码改动不直接上线；脚本需可重复执行（先查 information_schema 再 ALTER）。



```
-- 1. 工作项表扩展（复用现有 task_pid、begin_time、end_time、close_time）
ALTER TABLE pmhub_project_task
  ADD COLUMN work_item_type VARCHAR(20) NOT NULL DEFAULT 'TASK' COMMENT '工作项类型 REQUIREMENT/TASK/BUG',
  ADD COLUMN identifier VARCHAR(64) DEFAULT NULL COMMENT '工作项编号 如 MH2026-12',
  ADD COLUMN seq_no INT DEFAULT NULL COMMENT '项目内序号',
  ADD COLUMN follower_ids VARCHAR(500) DEFAULT NULL COMMENT '关注者ID逗号分隔',
  ADD INDEX idx_project_type_status (project_id, work_item_type, status, deleted),
  ADD INDEX idx_identifier (identifier);

-- 2. 项目表扩展（模板与组件配置）
ALTER TABLE pmhub_project
  ADD COLUMN template_code VARCHAR(32) NOT NULL DEFAULT 'GENERAL' COMMENT '项目模板 SCI/RD/GENERAL',
  ADD COLUMN component_config TEXT DEFAULT NULL COMMENT '项目组件显隐与顺序 JSON',
  ADD COLUMN owner_id BIGINT DEFAULT NULL COMMENT '项目负责人用户ID（与 user_id 对齐）';

-- 3. 工作项视图表
CREATE TABLE IF NOT EXISTS pmhub_work_item_view (
  id VARCHAR(64) NOT NULL,
  project_id VARCHAR(64) NOT NULL COMMENT '项目ID，0 表示我的工作项视图',
  name VARCHAR(64) NOT NULL COMMENT '视图名称',
  scope VARCHAR(16) NOT NULL DEFAULT 'PRIVATE' COMMENT 'PUBLIC/PRIVATE',
  filter_json TEXT DEFAULT NULL,
  sort_json VARCHAR(500) DEFAULT NULL,
  columns_json TEXT DEFAULT NULL,
  is_default TINYINT(1) NOT NULL DEFAULT 0,
  created_by VARCHAR(64) DEFAULT NULL,
  created_time DATETIME DEFAULT NULL,
  updated_by VARCHAR(64) DEFAULT NULL,
  updated_time DATETIME DEFAULT NULL,
  PRIMARY KEY (id),
  KEY idx_project_scope (project_id, scope)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='工作项视图';

-- 4. 菜单调整（示例：删除独立菜单、改名、重定向）
-- 具体 menu_id 以线上 sys_menu 为准，先查再改，不写死 ID
-- UPDATE sys_menu SET menu_name='我的工作项', path='work-items' WHERE path='tasks';
-- UPDATE sys_menu SET visible='1' WHERE path IN ('schedule','ledger','budget');
```

### 5.3 后端实现要点（按 AGENTS.md）



* Controller / Service / DTO / Mapper 分层；新增 DTO 统一校验（非空、枚举合法）；空值 / 边界处理；复用 `AjaxResult` 与已有异常。

* 工作项编号生成：项目内 `seq_no` 原子递增（`SELECT ... FOR UPDATE` 或项目表计数列），避免并发重复；对历史任务做一次性回填（按项目 + 创建时间排序编号）。

* 视图接口做权限校验：私有视图仅创建者可见可删；公共视图仅项目管理员可改。

* 全部接口返回 `{ list, total }` 或既有 `rows` 时在 `backendAdapter.js` 转换；状态枚举由后端统一输出 `statusName`、`typeName`。

* 配套单测：覆盖正常 / 边界 / 非法参数 / 依赖异常（Mock Mapper）；本地验证命令 `mvn -o -pl pmhub-modules/pmhub-project -am -DskipTests package`。

## 6. 实施阶段与任务清单

### 阶段 0：数据与接口地基（1-2 天）



* [ ] 执行 / 评审 SQL 变更脚本（工作项扩展、项目扩展、视图表）

* [ ] `/project/list` 服务端筛选 / 排序 / 分页，新增 `ownerId`、`archived`

* [ ] `/project/add` 支持模板、负责人、起止时间、成员

* [ ] `/project/task/list`、`/queryMyTaskList` 扩展筛选与字段返回

* [ ] 工作项编号生成 + 历史任务编号回填

* [ ] 视图接口 `/project/workItem/view/*`、组件配置接口 `/project/component/*`

* [ ] 接口自测（Postman/curl）+ 单测

### 阶段 1：项目列表与新建（1-2 天）



* [ ] 新 `ProjectList.jsx`：公共视图页签、服务端筛选 / 排序 / 分页、列设置、卡片视图

* [ ] 新建项目弹窗：模板 / 负责人 / 起止时间 / 成员

* [ ] 导出改为后端全量导出

* [ ] 删除 “承担部门” 假控件、前端筛选 / 排序逻辑

* [ ] 路由 `/projects` 接入新页面

### 阶段 2：工作项视图与详情（2-3 天）



* [ ] `WorkItemView`（视图页签、工具栏、筛选面板、表格、列设置、保存视图）

* [ ] `WorkItemTable`：层级展开、行内改状态 / 负责人 / 优先级、勾选批量操作

* [ ] `WorkItemCreateModal`：切换项目 / 类型、继续创建下一个

* [ ] `WorkItemDetailDrawer`：属性、描述、子工作项、关联、动态 / 评论、关注者

* [ ] 项目详情 `work-items` 页签接入；`/work-items` 我的工作项页接入

* [ ] 删除旧 `Tasks.jsx` 与 `ProjectDetail` 中旧工作项列表

### 阶段 3：排期、报表、项目设置与科研页签迁移（2-3 天）



* [ ] `GanttChart.jsx`：时间轴、进度、里程碑、依赖线、今日线

* [ ] 项目详情 `schedule` 页签接入，删除独立 `/schedule` 页

* [ ] `reports` 页签 5 张预置报表（燃尽图接 `burnDownApi`）

* [ ] `ledger`、`budget` 页签迁移（复用 LedgerDetail、Budget 逻辑），删除独立 `/ledger`、`/budget` 页

* [ ] 项目设置：基本信息、组件开关 / 顺序、成员管理

* [ ] `nav.js`、`AppRoutes.jsx`、`sys_menu` 菜单同步，旧路由重定向

### 阶段 4：验证与收尾（1 天）



* [ ] 按第 7 节逐项浏览器点击验证（`npm run dev` + admin/123456）

* [ ] 前端 `npm run build`、后端打包通过

* [ ] 检查无无关文件改动、无遗留旧入口、无控制台报错

## 7. 验收清单（真实用户路径）



1. 登录 → 项目管理 → 项目：切换 6 个公共视图、搜索、按负责人筛选、排序、翻页，列表数据与筛选条件一致；切换卡片 / 表格、列显隐正常。

2. 新建项目：选模板、填负责人 / 起止日期 / 成员，创建成功；进入项目，页签与模板一致；项目列表能看到新项目。

3. 项目 → 工作项：按类型 / 状态 / 优先级 / 负责人 / 阶段筛选；搜索；排序；分组；列设置；保存公共视图与私有视图；刷新后仍生效。

4. 新建工作项：切换项目与类型、填写字段、创建成功；再建一条使用 “继续创建下一个”；新工作项带 `PREFIX-序号` 编号。

5. 工作项详情：修改状态 / 负责人 / 优先级 / 进度 / 日期即时保存；添加子工作项；添加评论，动态时间线出现；刷新后数据一致。

6. 我的工作项：视图页签切换、跨项目列表、行内操作、打开详情抽屉。

7. 排期：查看甘特图按日期绘制；调整工期、新增依赖、设置里程碑、重算排期；关键路径高亮；点击任务打开详情。

8. 报表：5 张报表有数据、口径与列表一致；燃尽图有理想线和实际线。

9. 台账 / 预算页签：中期检查、结项验收、登记支出、删除支出正常；统计卡更新。

10. 项目设置：修改基本信息、启停 / 排序页签、添加 / 移除成员；刷新后生效。

11. 旧入口：访问 `/tasks`、`/schedule`、`/ledger`、`/budget` 能正确跳转，不出现 404 或死链。

12. 空态与异常：无工作项、无报表数据、接口失败均有空态 / 提示，不白屏、不出现技术报错文案。

## 8. 待确认事项（默认值已写入上文）



1. 删除范围：是否确认删除独立「任务排期」「项目台账列表」「预算经费」三个侧栏入口（改为项目内页签）？

2. 工作项类型：首期只做 需求 / 任务 / 缺陷 三类，是否接受？

3. 迭代：本期不做 Sprint / 发布 / 史诗，沿用项目阶段 + 里程碑，是否接受？

4. 看板视图与 ONESQL：本期不做，是否接受？

5. 科研页签（台账 / 预算 / 变更 / 成果）是否都收进项目详情，顶部菜单只保留项目 / 我的工作项 / 项目变更 / 项目成果 / 项目评审 / 数据统计？

6. 项目模板是否只要 科研项目 / 研发项目 / 通用协作 三套？

## 9. 风险与注意



* **兼容旧数据**：`pmhub_project_task` 现有 `status`（0/1/2/3）与 `execute_status` 双状态并存，改造时明确以哪套为准，历史数据映射到新状态，避免页面显示与统计口径不一致。

* **权限**：工作项接口现有 `@RequiresPermissions` 依赖系统菜单权限；新增视图 / 组件接口须补权限点并同步 `sys_menu`，避免 403 或越权。

* **前端引用清理**：删除页面后，`Workbench.jsx`、`ProjectDetail` 内 “查看全部任务 / 查看全部动态” 等跳转需同步改路径。

* **分页与筛选一致性**：所有列表筛选 / 排序 / 导出必须在后端同口径执行，禁止再在前端对当前页数据过滤。

* **上线约束**：线上只执行 SQL 脚本，不直接部署代码；SQL 先备份并按 “先查列是否存在再 ALTER” 的方式编写。