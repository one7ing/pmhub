# 工作项逾期下线与项目级到期统计发布说明

> 配套任务清单：`docs/work-item-overdue-removal-tasklist.md`
>
> 改造日期：2026-12-22

## 1. 改造范围

- 工作项不再维护截止时间、结束时间与“已逾期”状态，只保留 `未开始 / 进行中 / 已完成`（`待认领`保留）。
- 到期与逾期口径统一迁移到项目维度：
  - 已逾期项目：`deleted = 0`、`close_end_time` 非空、`close_end_time < now()`，且 `run_stage` 不为 `3`（已结项）或 `9`（已终止）。
  - 近 3 天到期项目：`close_end_time` 在 `now()` 至 `now() + 3 day` 之间，且未结项、未终止。
- 工作台 KPI 改为项目级：`已逾期项目`、`近 3 天到期项目`，点击跳转 `/projects?deadline=overdue` / `/projects?deadline=dueSoon`。
- 项目列表支持 `deadlineStatus=overdue|dueSoon` 筛选，逾期项目展示红色「已逾期」标识与红色结束时间。
- 项目概览、项目报表、工作项列表 / 弹窗 / 抽屉移除工作项逾期能力。
- 历史 `TASK_NEAR / TASK_OVERDUE` 提醒保留只读展示，不再新增。
- 监控 B7 由工作项逾期切换为项目逾期指标。

## 2. 数据准备与清理

已执行本地数据清理，脚本：`sql/2026-12-22-work-item-overdue-cleanup.sql`（幂等，可重复执行）。

| 项目 | 结果 |
| --- | --- |
| 清理前工作项总数 | 9 |
| 清理前带 `close_time / end_time` 工作项 | 3 |
| 清理后工作项总数 | 9 |
| 清理后带 `close_time / end_time` 工作项 | 0 |
| 清理后 `status / execute_status = 3` 工作项 | 0 |
| 项目表 `close_end_time` 非空 | 10（未受影响） |
| 历史 `TASK_NEAR / TASK_OVERDUE` 提醒 | 保留只读，未删除 |

本地备份：`docs/backups/2026-12-22-work-item-overdue-before.sql`（含 `pmhub_project_task`、`pmhub_project_task_notify`）。

## 3. 发布顺序

1. 备份数据库（至少包含 `pmhub_project_task`、`pmhub_project_task_notify`、`pmhub_project`）。
2. 执行 `sql/2026-12-22-work-item-overdue-cleanup.sql`，并核对脚本内清理前后校验查询。
3. 发布后端 `pmhub-project` 服务。
4. 发布前端 `pmhub-web` 静态资源。
5. 如监控服务依赖 B7 指标，确认 `pmhub-monitor` 已启动并刷新监控中心。

> 线上只执行数据库层 SQL 脚本，不做代码层面的线上部署操作时，上面的第 3、4 步由发布流程按版本执行。

## 4. 接口与字段变更

### `GET /project/statistics`

新增：

- `overdueProjectNum`：当前用户数据范围内已逾期项目数。
- `dueSoonProjectNum`：当前用户数据范围内近 3 天到期项目数。

兼容：

- `overdueTaskNum` 标记 `@Deprecated`，固定返回 `0`。
- `taskStatisticsVOList` 仅返回 `待认领 / 进行中 / 已完成`。

### `POST /project/list`

新增请求字段：

- `deadlineStatus`：`overdue` / `dueSoon`；其他非法值返回空集合，不报错。

新增响应字段：

- `overdue`：布尔值，项目是否已逾期。

### `POST /project/detail`

新增响应字段：

- `overdue`：布尔值，项目是否已逾期。

### 内部监控接口

- `GET /project/inner/monitor/task-overdue` 路径保留，口径切换为项目级；返回 `overdueCount`、`oldestOverdueDays`。
- Prometheus 指标由 `pmhub.task.overdue` 改为 `pmhub.project.overdue`。

## 5. 验证记录

### 编译与测试

- 后端单模块打包成功：`mvn -o -pl pmhub-modules/pmhub-project -am -DskipTests package`
- 后端全仓编译成功：`mvn -o -DskipTests compile`
- 新增单元测试通过：
  - `ProjectDeadlinePolicyTest`：8 个用例
  - `ProjectServiceDeadlineStatsTest`：4 个用例
- 前端构建成功：`npm --prefix C:\pmhub\pmhub-web run build`

### 接口实测（admin）

- `GET /project/statistics`：`overdueProjectNum = 1`、`dueSoonProjectNum = 0`、`overdueTaskNum = 0`。
- `POST /project/list`（`deadlineStatus=overdue`）：总数 `1`，为「企业智能问答平台（一期）」，`overdue = true`。
- `POST /project/list`（`deadlineStatus=dueSoon`）：总数 `0`。
- `POST /project/task/list` / `detail`：详情不再返回 `endTime / closeTime`。
- `GET /project/inner/monitor/task-overdue`（内部头）：`overdueCount = "1"`、`oldestOverdueDays = "2"`。

### 浏览器真实点击（admin / 123456）

- 工作台：四张 KPI 正常，已逾期项目 `1`、近 3 天到期项目 `0`。
- 点击「已逾期项目」跳转 `/projects?deadline=overdue`，显示提示条、1 条项目、红色「已逾期」标记。
- 清除筛选恢复 11 条项目；点击「近 3 天到期项目」显示空态与清除按钮。
- 项目详情概览：无工作项「已逾期」卡片与分布项，项目类别展示正常。
- 项目详情报表：仅状态分布、完成趋势、成员负载三块，无逾期清单。
- 项目内工作项：状态筛选仅未开始 / 进行中 / 已完成；编辑弹窗进度输入 100 自动已完成，改 50 自动退回进行中，取消不落库。
- 全局工作项：`?tab=overdue` 不再进入逾期视图，正常回落全部工作项。
- 提醒中心：历史任务临期 / 逾期提醒可见，类型标注“（历史）”，操作改为「查看项目」。
- 前端控制台无 error。

## 6. 回滚方案

1. 回滚后端 `pmhub-project` 与前端 `pmhub-web` 到上一版本。
2. 如需要恢复工作项历史时间字段，使用备份文件 `docs/backups/2026-12-22-work-item-overdue-before.sql` 恢复对应表数据。
3. 清理脚本不删除列、不删除历史提醒记录，降低回滚成本。

## 7. 已知说明

- 当前本地 `pmhub-monitor` 服务未启动，因此监控中心页面会提示采集失败；`pmhub-project` 的监控内部接口已通过直接调用验证。启动监控服务后即可恢复页面指标展示。
- 全量单元测试如不带 `-am` 执行时可能触发历史测试类 `LocalFileStorageTest` 的类路径发现异常；本次新增测试已定向执行通过。