# 工作项逾期能力下线与项目级到期统计改造任务清单

> 背景：工作项已不再维护截止时间/结束时间字段，仅项目保留结束日期。当前工作台「逾期任务」「近 3 天到期」仍沿用工作项 `close_time` 统计，导致统计数存在但列表无法定位、无逾期标志，属于历史遗留口径。
>
> 目标：彻底下线工作项级逾期/到期能力，把到期与逾期提醒统一迁移到项目维度；前后端口径、入口、筛选、展示保持一致。
>
> 推荐方案：完整版（项目级统计）。如暂不做项目级指标，可只执行阶段 1、3、6 中“移除工作项逾期”相关项，并直接删除工作台两张卡片。

---

## 统一业务口径（实施前确认）

- **工作项**：不维护截止时间、结束时间、逾期状态；状态只保留 `未开始(0) / 进行中(1) / 已完成(2)`，进度由 `taskProcess` 维护。
- **项目已逾期**：`deleted = 0` 且 `close_end_time` 不为空且 `close_end_time < 当前时间`，并且项目未结项、未终止（`run_stage not in (3, 9)`）。
- **项目近 3 天到期**：`deleted = 0` 且未结项未终止，`close_end_time` 在当前时间至 3 天内。
- **统计范围**：必须与 `/project/list` 当前用户可见的数据范围一致，不允许全库无权限过滤统计。

---

## 阶段 0：现状确认与备份

### 任务清单

- [x] 记录当前 `/project/statistics` 返回值（重点：`overdueTaskNum`、`taskNum`）。
- [x] 查询并记录 `pmhub_project_task` 中遗留数据：
  - `status = 3` 的记录；
  - `close_time`、`end_time` 非空的记录；
  - `execute_status = 3` 的记录。
- [x] 备份 `pmhub_project_task`、`pmhub_project_task_notify` 相关表数据（导出 SQL 或库级备份）。
- [x] 确认没有外部报表/BI 直接依赖 `pmhub_project_task.close_time`、`end_time`、`status = 3`。
- [x] 确认项目列表/统计的数据权限规则（管理员、部门负责人、普通成员）。

### 验收标志

- 已保存现状数据快照与备份文件；
- 已确认遗留工作项数量清单（例如：仅 3 条旧 seed 数据带 `close_time`）；
- 已确认无外部系统依赖工作项截止时间字段。

---

## 阶段 1：历史数据清理 SQL

### 涉及文件

- 新增：`sql/2026-12-22-work-item-overdue-cleanup.sql`

### 任务清单

- [x] 编写清理脚本，包含：
  - `status = 3` 的工作项按进度回退：`task_process > 0` 改为 `1 进行中`，否则改为 `0 未开始`；
  - `execute_status = 3` 的工作项同步回退为 `1` 或 `0`；
  - 清空工作项遗留的 `close_time`、`end_time`；
  - 清理前输出校验查询、清理后输出校验查询。
- [x] 脚本支持重复执行（幂等），不误伤项目表 `close_end_time`。
- [x] 清理 `pmhub_project_task_notify` 中由工作项过期产生的未处理提醒（或确认保留历史只读）。
- [x] 在本地库执行脚本并核对结果。
- [x] 保留回滚说明（从阶段 0 备份恢复）。

### 验收标志

- 执行后 SQL 校验：
  - `select count(*) from pmhub_project_task where deleted = 0 and status = 3` 结果为 `0`；
  - `select count(*) from pmhub_project_task where deleted = 0 and close_time is not null` 结果为 `0`；
  - 项目表 `pmhub_project.close_end_time` 数据未受影响；
  - 工作项总数与清理前一致。
- 工作项状态和进度关系保持一致（无“已完成但进度非 100”新增异常）。

---

## 阶段 2：后端项目级到期统计与项目列表筛选

### 涉及文件

- `pmhub-modules/pmhub-project/.../domain/vo/project/ProjectStatisticsResVO.java`
- `pmhub-modules/pmhub-project/.../controller/ProjectController.java`
- `pmhub-modules/pmhub-project/.../service/ProjectService.java` / `ProjectServiceImpl.java`
- `pmhub-modules/pmhub-project/.../domain/vo/project/ProjectReqVO.java`
- `pmhub-modules/pmhub-project/.../service/impl/project/...`（项目查询执行器）
- `pmhub-modules/pmhub-project/src/main/resources/mapper/ProjectMapper.xml`
- 对应单元测试

### 任务清单

- [x] `/project/statistics` 新增项目级统计字段：
  - `overdueProjectNum`：已逾期项目数；
  - `dueSoonProjectNum`：近 3 天到期项目数。
- [x] 统计查询改为基于 `pmhub_project`，复用当前用户项目数据范围过滤。
- [x] 统计口径按统一业务口径实现（排除已结项、已终止、已删除、结束时间为空）。
- [x] `/project/list` 支持 `deadlineStatus` 筛选：
  - `overdue`：已逾期项目；
  - `dueSoon`：近 3 天到期项目。
- [x] 项目列表/详情返回 `overdue` 布尔标志（或等价字段），供前端展示。
- [x] 统计数与列表筛选项复用同一套 SQL 条件，避免重复口径。
- [x] 补充单元测试：正常场景、无结束时间、已结项、已终止、边界时间（恰好今天/3 天后）、数据范围过滤。
- [x] 自查空值、时区、日期边界（当天结束时间是否算逾期）。

### 验收标志

- 接口实测：
  - `GET /project/statistics` 返回 `overdueProjectNum`、`dueSoonProjectNum`；
  - `POST /project/list` 传 `deadlineStatus=overdue` 的总数等于 `overdueProjectNum`；
  - 传 `deadlineStatus=dueSoon` 的总数等于 `dueSoonProjectNum`；
- 不同角色登录统计数与项目列表范围一致；
- 单元测试全部通过，后端编译通过。

---

## 阶段 3：后端清理工作项逾期逻辑与定时任务

### 涉及文件

- `pmhub-modules/pmhub-project/.../service/ProjectTaskService.java`
- `pmhub-modules/pmhub-project/.../service/impl/ProjectTaskServiceImpl.java`
- `pmhub-modules/pmhub-project/.../domain/vo/project/task/TaskReqVO.java`
- `pmhub-modules/pmhub-project/src/main/resources/mapper/ProjectTaskMapper.xml`
- `pmhub-modules/pmhub-project/.../job/TaskOverdueStatusJob.java`
- `pmhub-modules/pmhub-project/.../job/TaskOverdueWeekNotifyJob.java`
- `pmhub-modules/pmhub-project/.../job/TaskOverdueNotifyJob.java`
- `pmhub-modules/pmhub-project/.../job/TaskNotifyJob.java`
- `pmhub-modules/pmhub-project/.../mapper/ProjectMetricsMapper.java`
- `pmhub-modules/pmhub-project/src/main/resources/mapper/metrics/ProjectMetricsMapper.xml`
- `pmhub-modules/pmhub-project/.../metrics/ProjectBusinessMetrics.java`
- `pmhub-modules/pmhub-project/.../monitor/service/ProjectMonitorMetricsService.java`
- 对应单元测试

### 任务清单

- [x] `/project/statistics` 移除或废弃 `overdueTaskNum`：
  - 删除 `ProjectController` 中对 `queryOverdueTaskNum()` 的调用；
  - 过渡期如仍需兼容旧响应，可暂时返回 `0` 并标注 `@Deprecated`。
- [x] `queryTaskStatisticsList()` 去掉工作项「已逾期」统计桶。
- [x] 删除/废弃 `queryOverdueTaskNum()` 及工作项 `overdue` 查询条件。
- [x] 删除/停用工作项截止时间相关定时任务：
  - `TaskOverdueStatusJob`
  - `TaskOverdueWeekNotifyJob`
  - `TaskOverdueNotifyJob`
  - `TaskNotifyJob` 中依赖工作项 `close_time` 的提醒逻辑
- [x] 工作项详情/子工作项接口不再返回或不再依赖 `closeTime / endTime` 业务字段（字段可暂保留兼容）。
- [x] 监控指标改造：
  - 删除工作项 `countOverdueTasks / minOverdueCloseTime` 指标；
  - B7「任务逾期」改为项目逾期指标，或从监控项下线并同步前端标签。
- [x] 工作项新增/编辑保持现有状态与进度联动，不引入截止时间字段。
- [x] 补充/调整单元测试，确认删除逾期统计后无 NPE、无空统计异常。

### 验收标志

- 代码检索 `overdueTaskNum`、`queryOverdueTaskNum`、`TaskOverdueStatusJob`、工作项 `overdue` SQL 已无有效调用（兼容废弃处应有明确注释）；
- `/project/statistics` 不再基于 `pmhub_project_task.close_time` 统计；
- 项目服务启动无定时任务报错；
- 工作项新增、编辑、列表、详情接口回归通过；
- 监控指标接口无“任务逾期”旧口径数据或已切换为项目口径。

---

## 阶段 4：前端工作台 KPI 改造

### 涉及文件

- `pmhub-web/src/pages/Workbench.jsx`
- `pmhub-web/src/lib/backendAdapter.js`（如统计字段映射需要）

### 任务清单

- [x] 删除工作项逾期计算：
  - 移除 `tasks.filter((t) => t.status === 3)`；
  - 移除 `stats?.overdueTaskNum` 取值；
  - 移除依赖工作项 `closeTime` 的 `dueSoon` 计算。
- [x] 两张 KPI 改为项目级：
  - 「近 3 天到期项目」读取 `dueSoonProjectNum`，点击跳转 `/projects?deadline=dueSoon`；
  - 「已逾期项目」读取 `overdueProjectNum`，点击跳转 `/projects?deadline=overdue`。
- [x] 指标卡副文案同步调整（例如“暂无到期项目”“需尽快关注”）。
- [x] 如后端字段为空时显示 `0`，不出现 `undefined`。
- [x] 工作台下方任务列表继续保留，不受影响。

### 验收标志

- 工作台不再调用/展示 `overdueTaskNum`；
- 四张指标卡显示正常，数字与 `/project/statistics` 返回一致；
- 点击「近 3 天到期项目」跳转 `/projects?deadline=dueSoon`，点击「已逾期项目」跳转 `/projects?deadline=overdue`；
- 没有到期项目时显示 `0` 与空态文案，不出现报错。

---

## 阶段 5：前端项目列表筛选与逾期标识

### 涉及文件

- `pmhub-web/src/pages/Projects.jsx`
- `pmhub-web/src/api/project.js`（如需新增参数类型说明）
- 项目卡片/表格相关组件

### 任务清单

- [x] `Projects.jsx` 读取 URL 参数 `deadline=overdue|dueSoon`，初始化筛选状态。
- [x] 调 `/project/list` 时传 `deadlineStatus`。
- [x] 顶部展示当前到期筛选提示（如“已逾期项目”），支持清除筛选。
- [x] 切换筛选时重置分页为第 1 页，并同步 URL 参数。
- [x] 项目行/卡片对 `overdue === true` 展示红色「已逾期」标记。
- [x] 筛选后的列表总数与工作台卡片数字一致。
- [x] 空态文案明确，例如“暂无已逾期项目”。

### 验收标志

- 从工作台点击「已逾期项目」进入项目页，筛选条件自动生效且条数一致；
- 点击「近 3 天到期项目」同理；
- 清除筛选后恢复全部项目；
- 分页、搜索、其他筛选与到期筛选可同时生效；
- 逾期项目在列表中有明确红色标记。

---

## 阶段 6：前端项目概览、报表与工作项去逾期

### 涉及文件

- `pmhub-web/src/pages/project/ProjectOverview.jsx`
- `pmhub-web/src/pages/project/ProjectReports.jsx`
- `pmhub-web/src/lib/constants.js`
- `pmhub-web/src/pages/project/workItemUi.jsx`
- `pmhub-web/src/pages/project/WorkItemTable.jsx`
- `pmhub-web/src/pages/project/WorkItemDrawer.jsx`
- `pmhub-web/src/pages/project/WorkItemModal.jsx`
- `pmhub-web/src/pages/WorkItems.jsx`

### 任务清单

- [x] `ProjectOverview.jsx`：
  - 删除顶部「已逾期」工作项指标卡；
  - 工作项分布去掉「已逾期」项，只保留未开始 / 进行中 / 已完成；
  - 调整顶部指标卡布局（3 列或补充合理的项目级指标）。
- [x] `ProjectReports.jsx`：
  - 移除工作项「逾期清单」卡片；
  - 确认其他报表不依赖 `closeTime`。
- [x] `constants.js`：
  - `TASK_STATUS_OPTIONS` 去掉「已逾期」选项；
  - 保留对历史 `status = 3` 的兼容映射（按进度映射为 1 或 0），避免阶段 1 SQL 执行前页面显示异常。
- [x] `workItemUi.jsx`：状态徽标不再展示“已逾期”，历史 `status=3` 走兼容显示。
- [x] 工作项表格 `/ 抽屉 / 弹窗`：
  - 不展示工作项截止时间/逾期字段；
  - 弹窗进度、状态联动保持正常（100 自动完成，改低自动进行中）。
- [x] `WorkItems.jsx`：
  - 清理 `tab=overdue` 相关入口/参数（如存在）；
  - 状态筛选不再出现“已逾期”。

### 验收标志

- 项目概览不再出现工作项「已逾期」指标和分布项；
- 项目报表无「逾期清单」；
- 工作项列表状态筛选只有未开始/进行中/已完成；
- 工作项表格无错列、无空白截止时间列，状态与进度显示正常；
- 旧数据 `status=3` 兼容不显示为空白或异常。

---

## 阶段 7：提醒中心与历史通知兼容

### 涉及文件

- `pmhub-web/src/pages/Notify.jsx`
- `pmhub-web/src/lib/backendAdapter.js`
- 后端通知相关逻辑（阶段 3 已停用发送）

### 任务清单

- [x] 确认工作项逾期/临期提醒不再新增；
- [x] 历史 `TASK_OVERDUE / TASK_NEAR` 提醒保持可读展示，不报错；
- [x] 提醒中心筛选与空态文案按需要调整（可保留历史分类）；
- [x] 如项目级到期提醒后续需要生成，单独建任务，不在本次范围强捆绑。

### 验收标志

- 提醒中心打开正常，历史通知可见；
- 新操作工作项不会产生新的“任务逾期”提醒；
- 提醒中心无接口 500 或字段缺失报错。

---

## 阶段 8：联调与浏览器真实验收

### 验证命令

```bash
# 后端编译
mvn -DskipTests package

# 项目模块单模块编译
mvn -o -pl pmhub-modules/pmhub-project -am -DskipTests package

# 前端构建
npm --prefix C:\pmhub\pmhub-web run build
```

### 浏览器点击验证清单

- [x] 登录 `admin / 123456` 进入工作台：
  - 四张 KPI 数值与 `/project/statistics` 一致；
  - 「已逾期项目」「近 3 天到期项目」点击跳转正确；
- [x] 项目列表：
  - URL 带 `deadline=overdue` / `deadline=dueSoon` 时筛选生效；
  - 筛选条数与工作台卡片一致；
  - 逾期项目标红显示；
  - 清除筛选恢复全部；
- [x] 项目详情 → 概览：
  - 无工作项「已逾期」指标卡和分布项；
  - 项目信息中项目结束日期正常展示；
- [x] 项目详情 → 报表：无工作项「逾期清单」；
- [x] 全局工作项 / 项目内工作项：
  - 列表正常加载，无截止时间列；
  - 状态筛选无「已逾期」；
  - 编辑已完成工作项改低进度后退回进行中，再改回 100 正常；
- [x] 提醒中心打开正常；
- [x] 控制台无报错，关键页面留截图/DOM 和接口验证记录。

### 验收标志

- 后端编译、前端构建均通过；
- 上述真实点击路径全部通过并留有验证截图/记录；
- 页面无报错、无无意义技术信息、无错位或空字段。

---

## 阶段 9：发布与回滚说明

### 任务清单

- [x] 确认线上执行顺序：
  1. 备份数据库；
  2. 执行历史数据清理 SQL；
  3. 发布后端服务；
  4. 发布前端静态资源；
- [x] 准备回滚方案：
  - 后端/前端回滚上一版本；
  - 数据按阶段 0 备份恢复（清理 SQL 不直接删除列，降低回滚成本）。
- [ ] 发布后复核 `/project/statistics`、项目列表筛选、工作台指标、项目概览。
- [x] 更新相关文档/接口说明（如 OpenAPI 字段说明、README 或设计文档）。

### 验收标志

- 发布后工作台无 `overdueTaskNum` 旧值残留；
- 项目级到期统计与项目列表筛选一致；
- 回滚脚本/备份路径明确可用；
- 相关文档已同步。

---

## 影响文件汇总

### 后端

- `ProjectStatisticsResVO.java`
- `ProjectController.java`
- `ProjectServiceImpl.java` / `ProjectService.java` / `ProjectDeadlinePolicy.java`
- 新增测试：`ProjectDeadlinePolicyTest.java`、`ProjectServiceDeadlineStatsTest.java`
- `ProjectReqVO.java`
- `ProjectMapper.xml`
- `ProjectTaskService.java` / `ProjectTaskServiceImpl.java`
- `TaskReqVO.java`
- `ProjectTaskMapper.xml`
- `TaskOverdueStatusJob.java`
- `TaskOverdueWeekNotifyJob.java`
- `TaskOverdueNotifyJob.java`
- `TaskNotifyJob.java`
- `ProjectMetricsMapper.java` / `ProjectMetricsMapper.xml`
- `ProjectBusinessMetrics.java`
- `ProjectMonitorMetricsService.java`

### 前端

- `pmhub-web/src/pages/Workbench.jsx`
- `pmhub-web/src/pages/Projects.jsx`
- `pmhub-web/src/pages/project/ProjectOverview.jsx`
- `pmhub-web/src/pages/project/ProjectReports.jsx`
- `pmhub-web/src/lib/constants.js`
- `pmhub-web/src/pages/project/workItemUi.jsx`
- `pmhub-web/src/pages/project/WorkItemTable.jsx`
- `pmhub-web/src/pages/project/WorkItemDrawer.jsx`
- `pmhub-web/src/pages/project/WorkItemModal.jsx`
- `pmhub-web/src/pages/WorkItems.jsx`
- `pmhub-web/src/pages/Notify.jsx`
- `pmhub-web/src/pages/monitor/monitorUtils.jsx`
- `pmhub-web/src/pages/monitor/instanceLabels.js`
- `pmhub-web/src/lib/backendAdapter.js`
- `pmhub-web/src/api/task.js`

### 数据库脚本

- 新增：`sql/2026-12-22-work-item-overdue-cleanup.sql`
- 本地备份：`docs/backups/2026-12-22-work-item-overdue-before.sql`
- 发布说明：`docs/work-item-overdue-release.md`
