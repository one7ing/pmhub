# PMHub 监控中心重构（V2）— 分阶段任务清单

> 配套设计：`docs/monitor-redesign-v2-design.md`
> 页面原型：`docs/monitor-dashboard-prototype.html`、`docs/monitor-service-prototype.html`
> 约束：不新增表、不引入新依赖；代码改动本地编译 / 单测 / 前端构建 / 浏览器验证后再交付；线上只执行 DB SQL（本次无 SQL）

## 总览

| 阶段 | 内容 | 主要模块 |
|---|---|---|
| 阶段 1 | 数据补齐：线程池业务元数据、JVM 字段与 GC 解析 | base-core、各服务线程池配置、pmhub-monitor |
| 阶段 2 | 接口收口：未注册占位、dashboard 聚合接口、删除业务总览、告警精简 | pmhub-monitor、workflow / project / system |
| 阶段 3 | 前端总览页重写 | pmhub-web |
| 阶段 4 | 前端服务详情页 + 趋势采样 + 旧代码清理 | pmhub-web |
| 阶段 5 | 联调、浏览器验证与交付 | 全部 |

---

## 阶段 1：数据补齐

### 1.1 base-core 线程池业务元数据
- [x] 新增 `ThreadPoolBusinessMeta`（`businessName / responsibility / impact / trigger`）
- [x] `ThreadPoolMetricVO` 增加 4 个业务字段
- [x] `ThreadPoolMetricsRegistry` 增加 `registerBusiness(beanName, meta)`，`snapshot()` 填充业务字段（未登记为 null）
- [x] `ThreadPoolConfig` 的 `threadPoolTaskExecutor`（操作日志记录）、`scheduledExecutorService`（周期调度）各登记一行
- [x] 单测：登记后快照带业务字段；未登记字段为 null；重复注册不丢元数据

### 1.2 各业务服务线程池登记（8 个池）
- [x] workflow：`notifyOutboxExecutor`（通知发送）、`landingDispatchExecutor`（落地任务投递）、`workflowIoExecutor`（文件导入导出）
- [x] project：`pmhubIoExecutor`（文件导入导出）、`projectLandingTaskExecutor`（落地任务执行）
- [x] system：`systemIoExecutor`（文件导入导出）、`taskCenterExecutor`（任务中心聚合）
- [x] monitor：`monitorAggregatorExecutor`（监控数据聚合）

### 1.3 monitor：JVM 字段与 GC 解析
- [x] `MetricCatalog` 增加 `jvm.memory.committed`、`jvm.gc.live.data.size`、`jvm.gc.max.data.size`
- [x] `RuntimeDTO` 增加 `heapCommittedBytes / gcCount / gcMaxPauseSeconds / gcLiveDataBytes / gcMaxDataBytes`
- [x] `MonitorInstanceService.runtime()`：`jvm.gc.pause` 按 `COUNT / TOTAL_TIME / MAX` 取值；`committed` 带 `area=heap`；`live/max data size` 无标签读取
- [x] 缺失指标（404 / 超时 / 空 measurements）一律返回 null，不填 0
- [x] 单测：GC 三项解析正确、指标缺失返回 null、committed/live/max 解析正确

### 阶段 1 验收标准
- [x] `mvn -o -pl pmhub-modules/pmhub-project,pmhub-modules/pmhub-workflow,pmhub-modules/pmhub-system,pmhub-monitor -am -DskipTests package` 通过
- [x] 任取一个已启动实例调 `GET /monitor/instances/{key}/thread-pools`，每个池都带 `businessName / responsibility / impact`（monitor 自己的 `monitorAggregatorExecutor` 也带）
- [x] 调 `GET /monitor/instances/{key}/runtime`，`gcCount`、`gcPauseSeconds`、`gcMaxPauseSeconds`、`heapCommittedBytes`、`gcLiveDataBytes`、`gcMaxDataBytes` 非 null（或按实际缺失为 null）

---

## 阶段 2：接口收口与聚合

### 2.1 未注册占位
- [x] `MonitorInstanceService` 增加按服务取实例清单的方法（白名单内服务无实例时返回空列表，不跳过服务）
- [x] `resolve()` 继续拒绝白名单外的 instanceKey；服务名不在白名单返回 400

### 2.2 聚合接口
- [x] 新增 DTO：`DashboardVO`、`ServiceMonitorVO`、`InstanceMonitorVO`、`PoolMonitorVO`（或复用 `ThreadPoolMetricVO` 组合）、`AttentionItemVO`、`PoolSummaryVO`、`DashboardKpiVO`
- [x] `DashboardService`：5 秒缓存（`dashboardCacheSeconds`）+ `monitorAggregatorExecutor` 并行扇出 + 单实例失败降级
- [x] 状态派生：池 `NORMAL / WARN / IDLE`（阈值 80% 水位或拒绝增长）；服务 `UP / DEGRADED / DOWN / UNREGISTERED`；需关注项 5 类
- [x] 拒绝增长基线：内存保存 `instanceKey + beanName → rejectionCount`，首轮只建基线
- [x] 多实例汇总规则：服务级取最差值
- [x] `GET /monitor/dashboard` 返回 `generatedAt / kpi / poolSummary / attention / services[]`
- [x] `GET /monitor/services/{serviceName}` 返回单个服务对象；未知服务名 400
- [x] 单测：未注册占位、WARN 判定、服务 DEGRADED、attention 生成、缓存命中/过期、拒绝增长首轮不告警

### 2.3 删除旧业务总览
- [x] 删除 monitor：`MonitorBusinessController`、`MonitorOverviewService`、`MonitorGroup`、`BusinessCardDTO`、`MonitorOverviewVO`、业务 Feign 及其 FallbackFactory，删除旧 `GET /monitor/instances` 总览列表接口
- [x] 保留告警邮件发送链路（workflow `alertEmail` + 对应 Feign 方法）
- [x] 删除 workflow：`approval / landing-dispatch / outbox` 三个内部查询接口、`WorkflowMonitorMetricsService`、相关 Mapper 与测试；保留 `alertEmail`
- [x] 删除 project：`project/monitor` 包（`task-overdue` + Service + Mapper + 测试）
- [x] 删除 system：`system/monitor` 包（`login-stat / operlog-stat / online` + Service + Mapper + 测试）
- [x] 删除后全局检索确认无残留引用

### 2.4 告警精简与配置
- [x] `MonitorAlertService` 只保留：实例离线/DOWN、堆阈值、队列水位、拒绝增长四条规则
- [x] `MonitorProperties`：新增 `dashboardCacheSeconds = 5`；删除 `outboxPendingThreshold / outboxFailedThreshold / outboxOldestSeconds`
- [x] 告警单测更新并通过

### 阶段 2 验收标准
- [x] 后端编译通过、单测通过
- [x] 调 `GET /monitor/dashboard`：返回 6 个服务（含未注册占位）、kpi、poolSummary、attention，字段与设计 3.5.3 一致（补充 ServiceMonitorVO 的 heapCommittedBytes/threadDaemon/threadPeak 后与页面字段对齐）
- [x] 停掉任一业务服务（或让其 Nacos 实例过期）后：该服务仍在 `services[]` 中且 `status=UNREGISTERED`；`attention` 出现 `SERVICE_UNREGISTERED`
- [x] `GET /monitor/services/pmhub-workflow` 返回审批流程服务块；`/monitor/services/not-exist` 返回 400
- [x] 已删除接口（`/monitor/overview`、`/monitor/backlog/*`、`/monitor/security/*`、业务服务 `*/inner/monitor/approval` 等）返回 404
- [x] 告警发信代码仍能编译、发送入口存在

---

## 阶段 3：前端总览页

### 3.1 API 层
- [x] `src/api/monitor.js`：新增 `dashboardApi`、`serviceDetailApi`；删除业务总览/backlog/security/旧实例列表 API
- [x] `src/router/AppRoutes.jsx`：注册 `monitor/services/:serviceName`

### 3.2 组件与页面
- [x] 新增 `AreaTrendChart.jsx`、`DonutChart.jsx`、`HBarList.jsx`（手写 SVG / div，不引新依赖）
- [x] 重写 `MonitorCenter.jsx`：页头、5 个 KPI、三列面板（服务在线状态 / 线程池状态分布 / 核心资源趋势 / 队列水位 TOP / 需关注 / 堆使用率 TOP）、6 张服务卡片
- [x] 15 秒轮询 + 页面隐藏暂停 + 手动刷新 + 更新时间
- [x] 失败/空值状态：请求失败提示重试；“未上报”、无界队列、无业务线程池文案
- [x] 点击服务行/卡片/查看服务跳转 `/monitor/services/:serviceName`
- [x] 趋势采样按设计 4.4 接入（堆使用率 / 系统 CPU / 队列水位三个页签）

### 阶段 3 验收标准
- [x] `npm run build` 通过
- [x] 打开 `http://localhost:8081/monitor`：页面布局与原型一致，无控制台错误
- [x] KPI、服务行、环形图、趋势图、TOP、需关注都显示真实数据；无 0 冒充、无长期空列
- [x] 刷新间隔为 15 秒，切到别的标签页再回来不累积假数据点
- [x] 点击任意服务能进入服务详情路由（阶段 4 前可先为占位页）

---

## 阶段 4：前端服务详情页 + 清理

### 4.1 服务详情页
- [x] 新增 `PoolCard.jsx`：业务名、池类型、状态标签、beanName、负责/满了说明块、四项指标
- [x] 新增 `ServiceDetailPage.jsx`：面包屑、标题标签、5 个指标卡、JVM 内存面板、资源趋势 + 线程池概览、业务线程池卡片区、返回与进入实例详情
- [x] 本轮询（15 秒）、隐藏暂停、手动刷新；未注册服务空态
- [x] “进入实例详情”跳转现有 `/monitor/instances/:instanceKey`
- [x] 服务详情趋势采样：堆内存 / 系统 CPU / 活跃线程 / 队列水位

### 4.2 旧代码清理
- [x] 删除 `BusinessDrawer.jsx` 与 `monitorUtils.jsx` 中业务分组常量（保留通用格式化工具）
- [x] 确认 `InstanceDetailPage.jsx` 等实例详情相关文件移除对已删 API 的引用
- [x] `useResourceSamples.js`、`resourceTrend.js` 改完并移除旧采样口径（实例详情仍用 useResourceSamples，旧口径保留供实例详情，不与总览混用）

### 阶段 4 验收标准
- [x] `npm run build` 通过
- [x] `/monitor/services/pmhub-workflow` 展示 5 个线程池卡片（3 个业务池 + 2 个通用池；原“6 个”为早期统计误差），业务名/负责/满了正确，指标真实
- [x] 网关服务详情显示“无业务线程池”空态
- [x] 未注册服务详情显示空态与提示，不白屏
- [x] 点“进入实例详情”进入现有实例页且各页签正常

---

## 阶段 5：联调、浏览器验证与交付

- [x] 启动依赖（MySQL / Nacos / Redis + gateway / auth / system / project / workflow / monitor + pmhub-web）
- [x] `mvn -DskipTests package` 通过（变更模块 project/workflow/system/monitor 完整打包；全模块 `mvn -o -DskipTests compile` 通过）
- [x] `cd pmhub-web && npm run build` 通过
- [x] 冒烟：`POST /auth/login` → `GET /system/user/getInfo` → `GET /monitor/dashboard` → `GET /monitor/services/pmhub-workflow`
- [x] 浏览器真实路径验证：`/monitor` → 点击“审批流程” → 服务详情 → 进入实例详情 → 返回总览；检查无控制台报错、文案易懂、无无意义技术信息
- [x] 异常态验证：停掉 project 服务，确认总览该服务显示未注册/离线而非消失；进服务详情显示空态；恢复后自动回正常
- [x] 对照交付前检查：未改无关文件；接口有入参校验；页面动作不涉及写操作；文档同步
- [x] 交付记录填写到下方“验证记录”

---

## 阶段 0：待确认事项（如有变更先拍板）

- [x] 关注阈值是否沿用 80%（队列）/ 85%（堆），还是需要调整
- [x] 线程池 `trigger`（触发来源）字段首期是否必须填写（设计里暂预留、可空）
- [x] 删除业务总览接口前确认无其他模块/脚本调用

## 决策记录（执行中填写）

| 日期 | 事项 | 决定 |
|---|---|---|
| 2026-12-24 | 阶段3/4前端实现 | 总览页、服务详情页、PoolCard、手写 SVG 图表组件完成；实例详情实例清单改由 serviceDetailApi 反查；实例详情资源趋势继续使用独立采样接口，不与总览混用 |
| 2026-12-24 | 阶段0事项 | 阈值沿用队列 80% / 堆 85%；线程池 trigger 首期可空；删除旧业务总览前全局检索无其余调用 |
| 2026-12-24 | 服务详情接口补齐 | ServiceMonitorVO 新增 heapCommittedBytes / threadDaemon / threadPeak，多实例取最大值（堆已提交随最差堆实例），避免页面出现“未上报”空列 |
| 2026-12-24 | 审批流程线程池数量 | 实际为 5 个（landingDispatchExecutor / notifyOutboxExecutor / scheduledExecutorService / threadPoolTaskExecutor / workflowIoExecutor），验收项“6 个”为早期统计误差，已修正 |

## 验证记录（执行中填写）

| 日期 | 验证项 | 结果 |
|---|---|---|
| 2026-12-24 | 阶段3/4前端构建 | `npm run build` 通过（MonitorCenter / ServiceDetailPage 产物生成） |
| 2026-12-24 | 监控模块单测 | `mvn -o -pl pmhub-monitor -am test -Dsurefire.failIfNoSpecifiedTests=false` 通过 |
| 2026-12-24 | 接口冒烟 | 登录 / getInfo / dashboard / services/pmhub-workflow 均 200；`services/not-exist` HTTP 400；6 个已删除旧接口均 404 |
| 2026-12-24 | 异常态与恢复 | 停 project 后 dashboard 保留 6 个服务，project 为 UNREGISTERED 且 attention 出现 WARN/SERVICE_UNREGISTERED；详情空态正常；重启后恢复 UP、6/6 在线、attention=0 |
| 2026-12-24 | 浏览器真实路径 | `/monitor` 总览真实数据与 3 列网格（1440 宽度下服务墙 3 列、无横向溢出）→ 点击审批流程 → 服务详情 5 个线程池卡片 → 进入实例详情 → 业务线程池页签正常；控制台无 error |
| 2026-12-24 | 环境配置备注 | 本地 Nacos 使用 `ry-config` 库且网关配置缺少 `/monitor/**` 路由，验证前已按现有 `sql/2026-12-14-monitor-center-config.sql` 的路由片段发布到本地 Nacos 网关配置；monitor 本地启动需提供 `spring.redis.host/port` 参数（Nacos 的 pmhub-monitor-dev.yml 未含 redis 配置） |

---

## 阶段 6：V2 收尾优化（2026-12-24 用户反馈）

### 6.1 前端布局与清理
- [x] 删除“监控口径说明”卡片
- [x] 删除总览与“服务详情”页的浏览器端采样说明文案（含趋势空态“采样”文案）
- [x] 合并“在线服务”列表与底部服务卡片墙为一张“服务列表”卡，放回原左侧位置；卡片含状态、包名、堆内存、CPU、线程、实例/运行时长、线程池数量与水位
- [x] 中间列保留图表：核心资源趋势 + 线程池状态分布 + 队列水位 TOP 5；右列：需关注 + 堆使用率 TOP 5
- [x] 修复环形图卡片：图居中、图例改为下方三列等宽，窄卡片不再隐藏“正常/关注/空闲”标签
- [x] `HBarList` 改为两行式布局，修复窄卡片标签挤压；堆 TOP 卡片撑满右列，三列底边对齐、无大块空白
- [x] 删除旧实例详情页、路由、服务详情两个“进入实例详情”入口及专用组件/API 引用

### 6.2 后端清理
- [x] 删除 `MonitorInstanceController`、`MonitorLogController`、`logs/*`、`jobexecutions/*`、`LoggerLevelDTO`
- [x] 删除 `ActuatorProxyClient` 旧诊断方法，`RuntimeDTO`/`MetricCatalog`/`MonitorInstanceService` 仅保留 dashboard 与告警所需指标
- [x] 删除 `base-security` 日志环形缓冲与定时任务执行历史采集及自动装配注册
- [x] 删除 project/workflow `bootstrap.yml` 中 `pmhub.monitor.job-history` 配置，清理告警邮件中的已下线功能文案

### 6.3 验收记录
- [x] 后端全模块 `mvn -o -DskipTests compile` 通过；`pmhub-monitor -am test` 44 个单测通过
- [x] 前端 `npm run build` 通过
- [x] 重打包并重启 monitor：dashboard/detail 正常，旧 `/monitor/instances/**`、`/monitor/logs/search` 返回 404
- [x] 浏览器 1440 宽度验证：三列底边均对齐在 872px，页面总高约 804px，无横向滚动；服务列表 6 行无溢出；环形图三列图例完整显示
- [x] 浏览器 590 宽度验证：单列布局无横向滚动，环形图图例仍完整显示
- [x] 服务详情验证：无采样说明、无“进入实例详情”按钮，5 个线程池正常展示

### 6.4 可读性优化（2026-12-24 用户反馈）
- [x] 趋势图改为按容器实际宽度绘制（ResizeObserver + 动态 viewBox），坐标数值 13px 深色、时间刻度 12px、当前值 13px，不再因 `preserveAspectRatio="none"` 被横向压小压淡
- [x] 总览与服务详情趋势卡标题/当前/最高/最低/页签字号提升并加深颜色
- [x] 服务列表指标区去掉 `justify-between`，标签与数值紧邻（如“实例 1”“堆内存 30.7%”），数值 13px 深色、辅助文字 11px 提升对比度
- [x] 环形图中心数字与图例、条形 TOP 列表字号和颜色同步加深
- [x] 浏览器验证：1440 宽度下趋势图 SVG 宽度与 viewBox 一致（470/657），坐标文字实际高度 13px；590 宽度无横向滚动
