# PMHub 监控中心重构（V2）设计方案

* 日期：2026-12-24
* 适用范围：`pmhub-base`（base-core / base-security）、`pmhub-monitor`、`pmhub-web`，以及 `pmhub-workflow` / `pmhub-project` / `pmhub-system` 中旧业务总览接口的清理
* 状态：方案定稿（页面原型：`docs/monitor-dashboard-prototype.html`、`docs/monitor-service-prototype.html`）
* 约束：不新增数据库表、不引入新依赖；不改各业务服务业务逻辑（仅在线程池定义处登记业务说明 + 删除旧业务监控接口）；线上只执行数据库层 SQL，本次无 SQL

---

## 1. 背景与目标

### 1.1 现状问题

1. **业务七组数据没有行动价值**：B1 审批积压 4 条为 2026-05 遗留、B3 通知失败 1 条为 2026-11 遗留，长期挂红无法处理；B4 变更生效的 workflow 内部接口不存在，页面永久“不可用”；其余多数为 0。
2. **运行态字段一半恒空**：`gcPauseSeconds` 用 `statistic=VALUE` 读 `jvm.gc.pause`（Timer 没有 VALUE 统计项）恒为 null；`gcCount / httpErrorRate / slowTop / httpCount` 从未赋值；`hikaricp.*` 指标在 Druid 下不存在；主页 CPU 列用 `process.cpu.usage`，详情页用 `system.cpu.usage`，口径不一致。
3. **服务掉线即消失**：`listRefs()` 只返回 Nacos 当前注册的实例，服务下线后整行消失，结论条可能仍显示“全部在线”。
4. **线程池只有裸参数**：前端 `POOL_META` 按 beanName 硬编码 6 个池的中文名，实际有 10 个池，其余只显示 beanName；且没有任何“负责什么业务、满了会怎样”的说明。
5. **前端信息结构落后**：旧主页是“业务卡片 + 抽屉”，视觉是深色驾驶舱稿未落地；没有服务维度的下钻。

### 1.2 目标

1. 页面只保留三块：**服务状态**、**线程池**、**JVM 内存**；业务七组、登录/操作日志统计全部下线。
2. 信息结构改为 **总览 → 服务详情** 两级下钻（旧实例详情页已于 2026-12-24 删除）。
3. 指标必须真实可解释：取不到显示“未上报”，不填 0；页面状态由后端阈值派生，前端不写死。
4. 线程池必须说清业务归属：业务名、负责什么、队列满后的影响、触发来源；元数据随线程池定义登记并由接口返回。
5. 清理旧业务总览代码、Feign、告警中的发件箱规则，缩小面。

### 1.3 非目标

* 不做服务端时序存储/趋势库：趋势图仍为浏览器端 15 秒采样，只保留当前页面打开期间最近 1 小时。
* 不做 HTTP 错误率、慢接口 TOP、QPS（无埋点，明确不展示）。
* 不做 GC 调优建议、不做告警配置页；不做多实例之外的扩展监控对象。
* 旧实例详情页及其能力（线程栈、健康、日志、日志级别、定时任务、日志检索）已于 2026-12-24 下线并清理，不再保留页面和对应后端接口。

---

## 2. 指标口径与数据来源

### 2.1 三条数据链路

| 编号 | 链路 | 说明 |
|---|---|---|
| A | monitor → 各实例 Actuator | monitor 按 Nacos 实例地址直连 `/actuator/health`、`/actuator/metrics/{指标名}`（经 `ActuatorProxyClient`） |
| B | monitor → 各实例 `/inner/monitor/thread-pools` | 各服务 `InnerThreadPoolController` 返回 `ThreadPoolMetricsRegistry.snapshot()`；`ThreadPoolMonitorBeanPostProcessor` 在 Bean 初始化时注册 JDK `ThreadPoolExecutor`；拒绝次数由 `CountingRejectedExecutionHandler` 包装原策略统计 |
| C | 浏览器端采样 | 前端每 15 秒把当前值写入内存数组，最多 240 点，页面隐藏暂停，不做持久化 |

### 2.2 服务状态指标

| 指标 | 口径 | 来源 | 现状 |
|---|---|---|---|
| 服务状态 | `UNREGISTERED` / `DOWN` / `UP`；`DEGRADED` 由聚合层按阈值派生 | Nacos `DiscoveryClient.getInstances(serviceName)` + Actuator health | 已有实例发现与 health；缺“未注册”占位 |
| 实例数 | Nacos 返回的实例条数 | 同上 | 已有 |
| 运行时长 | `process.uptime` | `RuntimeDTO.runningSeconds` | 已有 |
| 系统 CPU | `system.cpu.usage`，0~100% | `RuntimeDTO.systemCpuUsage` | 已有；主页改回用它，删掉进程 CPU 展示 |
| 活跃线程 | `jvm.threads.live`（另带 daemon、peak） | `RuntimeDTO.threadLive` 等 | 已有 |

### 2.3 线程池指标

单实例逐池返回，字段均来自 `ThreadPoolMetricVO`：

| 指标 | 口径 |
|---|---|
| 业务身份 | `businessName` 业务名、`responsibility` 负责什么、`impact` 满了会怎样、`trigger` 谁触发（本次新增） |
| 线程 | `coreSize`、`maxSize`、`poolSize`、`activeCount`、`largestPoolSize` |
| 队列 | `queueSize`、`queueCapacity`（无界为 null）、`queueRemainingCapacity`、`queueUsagePercent`（`queueCapacity` 为 null 时也为 null） |
| 吞吐 | `taskCount`、`completedTaskCount` |
| 拒绝 | `rejectionCount`、`rejectionPolicyType`（CALLER_RUNS / ABORT / DISCARD / DISCARD_OLDEST / CUSTOM）+ 中文描述 |
| 派生状态 | `state`：`WARN` / `IDLE` / `NORMAL`（规则见 2.5） |
| 派生标记 | `rejectionGrowing`：本轮 `rejectionCount` 大于上一轮评估值 |

网关（WebFlux）不注册线程池，服务对象返回 `threadPoolSupported=false`、`pools=[]`，页面显示“WebFlux 响应式网关，没有业务线程池”。

### 2.4 JVM 内存指标

| 指标 | 口径 | 来源 | 现状 |
|---|---|---|---|
| 堆已用 / 上限 | `jvm.memory.used`(area=heap) ÷ `jvm.memory.max`(area=heap) | `RuntimeDTO.heapUsedBytes / heapMaxBytes`，`heapUsagePercent` 已计算 | 已有 |
| 堆已提交 | `jvm.memory.committed`(area=heap) | 新增 `RuntimeDTO.heapCommittedBytes` | 需补白名单与字段 |
| 非堆已用 | `jvm.memory.used`(area=nonheap) | `RuntimeDTO.nonHeapUsedBytes` | 已有 |
| GC 次数 | `jvm.gc.pause` 的 `COUNT` | 新增 `RuntimeDTO.gcCount` | 指标在，解析要改 |
| GC 累计暂停 | `jvm.gc.pause` 的 `TOTAL_TIME`（秒） | `RuntimeDTO.gcPauseSeconds` | 解析要改（现读错统计项） |
| 单次最长暂停 | `jvm.gc.pause` 的 `MAX`（秒） | 新增 `RuntimeDTO.gcMaxPauseSeconds` | 需补 |
| GC 后老年代存活 / 最大 | `jvm.gc.live.data.size`、`jvm.gc.max.data.size` | 新增 `RuntimeDTO.gcLiveDataBytes / gcMaxDataBytes` | 指标在 Actuator，白名单未读 |

规则：指标 404 或读取超时统一置 `null`，前端显示“未上报”；不拿 0 冒充。`jvm.gc.pause` 在无 GC 记录时不存在，同样为 null。

### 2.5 状态派生与阈值

阈值统一取 `MonitorProperties.alert`（Nacos 可改）：

* `queueThreshold = 80`（队列水位 %）
* `heapThreshold = 85`（堆使用率 %）
* 新增 `dashboardCacheSeconds = 5`（总览缓存秒数）
* 删除 `outboxPendingThreshold / outboxFailedThreshold / outboxOldestSeconds`

派生规则：

1. **池状态 `state`**
   * `WARN`：`queueUsagePercent != null && queueUsagePercent >= queueThreshold`，或 `rejectionGrowing == true`
   * `IDLE`：`taskCount == 0 && activeCount == 0 && queueSize == 0`
   * 其余 `NORMAL`
2. **服务状态 `status`**
   * `UNREGISTERED`：白名单服务在 Nacos 查不到实例
   * `DOWN`：所有实例 health 非 UP，或 runtime 读取失败
   * `DEGRADED`：实例 UP，但存在 `WARN` 池或 `heapUsagePercent >= heapThreshold`
   * 其余 `UP`
3. **需关注项 `attention`**（后端生成，级别 `WARN` / `ERROR`）
   * `SERVICE_UNREGISTERED`（WARN）：服务未注册
   * `INSTANCE_DOWN`（ERROR）：实例 health 非 UP 或 runtime 不可用
   * `POOL_QUEUE`（WARN）：队列水位达到 `queueThreshold`
   * `POOL_REJECTION`（WARN）：`rejectionGrowing == true`
   * `HEAP_HIGH`（WARN）：堆使用率达到 `heapThreshold`
   * “新增拒绝”的基线：`MonitorDashboardService` 内存中保存每个 `instanceKey + beanName` 上一次评估的 `rejectionCount`，首次只建基线不告警；服务重启后基线重建，页面显示的是“较上次采样是否增长”。
4. **多实例汇总规则**：服务级字段取该服务所有实例中的最差值（堆已用/上限/使用率、系统 CPU、活跃线程、GC 计数与暂停取最大值，其中“最差堆使用率”按 `heapUsedBytes / heapMaxBytes` 计算）；实例级明细完整保留在 `instances[]`。

---

## 3. 后端设计

### 3.1 改动模块总览

| 模块 | 改动 |
|---|---|
| `pmhub-base-core` | 线程池业务元数据模型 + 注册方法；`ThreadPoolMetricVO` 加 4 个业务字段；`ThreadPoolConfig` 两个通用池登记业务说明 |
| `pmhub-workflow` / `pmhub-project` / `pmhub-system` / `pmhub-monitor` | 各自线程池配置在定义处登记业务说明（共 8 个业务池） |
| `pmhub-monitor` | `MetricCatalog`、`RuntimeDTO`、`MonitorInstanceService` 补 JVM 字段与 GC 解析；新增总览聚合 `DashboardService` 与两个接口；未注册占位；删除业务总览与相关 Feign；告警精简 |
| `pmhub-workflow` / `pmhub-project` / `pmhub-system` | 删除旧业务监控内部接口与统计 Service / Mapper；workflow 保留告警发信接口 |
| 数据库 | 无改动 |

### 3.2 线程池业务元数据（base-core）

现状：前端 `POOL_META` 按 beanName 硬编码，覆盖不全。改为**在池定义处登记，随指标透传**：

1. 新增 `com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolBusinessMeta`：`businessName`、`responsibility`、`impact`、`trigger`（可空）。
2. `ThreadPoolMetricsRegistry` 新增 `Map<String, ThreadPoolBusinessMeta> businessMetas` 与 `registerBusiness(String beanName, ThreadPoolBusinessMeta meta)`；`snapshot()` 把元数据填进 `ThreadPoolMetricVO`，未登记则 4 个字段为 null。
3. `ThreadPoolMetricVO` 新增 `businessName / responsibility / impact / trigger` 4 个字段。
4. 各线程池配置在 `executor.initialize()` 后调用一次 `registry.registerBusiness(BEAN_NAME, new ThreadPoolBusinessMeta(...))`；`@Bean` 方法直接注入 `ThreadPoolMetricsRegistry` 参数（该 Bean 无依赖，不会循环引用）。

登记清单（10 个池）：

| 服务 | Bean 名 | 业务名 | 负责什么 | 满了会怎样 |
|---|---|---|---|---|
| 通用 | `threadPoolTaskExecutor` | 操作日志记录 | 操作日志异步落库，避免拖慢接口响应 | 由提交线程执行（CallerRuns），请求变慢但不丢日志 |
| 通用 | `scheduledExecutorService` | 周期调度 | 通用定时/周期任务执行器（框架预留，当前无业务直接使用） | 由提交线程执行（CallerRuns） |
| 审批流程 | `notifyOutboxExecutor` | 通知发送 | 发件箱里的邮件、企业微信通知并发投递 | 丢弃本轮，记录仍在库，定时任务 30 秒后重投 |
| 审批流程 | `landingDispatchExecutor` | 落地任务投递 | 审批通过后的落地任务异步投递到项目服务 | 丢弃本次，投递记录留表，定时任务重试 |
| 审批流程 | `workflowIoExecutor` | 文件导入导出 | 审批域导出、导入文件的 IO 任务 | 由提交线程执行（CallerRuns），请求变慢但不丢 |
| 项目管理 | `pmhubIoExecutor` | 文件导入导出 | 项目域导出、导入文件的 IO 任务 | 由提交线程执行（CallerRuns），请求变慢但不丢 |
| 项目管理 | `projectLandingTaskExecutor` | 落地任务执行 | 落地任务接收后异步执行一次 | 抛异常（Abort），由定时任务重新拉取 |
| 系统管理 | `systemIoExecutor` | 文件导入导出 | 系统管理域异步任务内核的 IO 池 | 由提交线程执行（CallerRuns），请求变慢但不丢 |
| 系统管理 | `taskCenterExecutor` | 任务中心聚合 | 任务中心汇总远程调用，与业务 IO 池隔离 | 由提交线程执行（CallerRuns） |
| 监控服务 | `monitorAggregatorExecutor` | 监控数据聚合 | 并发拉取各实例健康、指标和线程池数据 | 由请求线程执行（CallerRuns），不丢弃监控任务 |

未登记的新池：接口字段为 null，前端显示“未登记业务归属”，不再回退成 beanName。

### 3.3 monitor：JVM 字段补齐

* `MetricCatalog` 新增常量：
  * `JVM_MEMORY_COMMITTED = "jvm.memory.committed"`
  * `GC_LIVE_DATA_SIZE = "jvm.gc.live.data.size"`
  * `GC_MAX_DATA_SIZE = "jvm.gc.max.data.size"`
  * `GC_PAUSE = "jvm.gc.pause"` 已存在，仅改解析。
* `RuntimeDTO` 新增：`heapCommittedBytes`、`gcCount`、`gcMaxPauseSeconds`、`gcLiveDataBytes`、`gcMaxDataBytes`；其余字段不动。
* `MonitorInstanceService.runtime()`：
  * `jvm.gc.pause` 从 measurements 数组按 `statistic` 取值：`COUNT` → `gcCount`，`TOTAL_TIME` → `gcPauseSeconds`，`MAX` → `gcMaxPauseSeconds`；返回 null 时三项均置 null。
  * `jvm.memory.committed` 带 `area=heap` 读取。
  * `jvm.gc.live.data.size`、`jvm.gc.max.data.size` 不带标签读取。
  * 新增私有解析方法 `readStatistic(JsonNode metric, String statistic)`，避免在 `runtime()` 内堆分支。

### 3.4 monitor：未注册占位

* `MonitorInstanceService` 新增 `List<InstanceRef> refsByService(String serviceName)`：仅按 `serviceWhitelist` 内的服务返回；Nacos 查不到时返回空列表，而不是把服务漏掉。
* `listRefs()` 逻辑同步改为按白名单遍历，供 `resolve()` 与 `overview()` 复用。
* `serviceName` 不在白名单的请求返回 400（参数非法）。

### 3.5 monitor：聚合接口

#### 3.5.1 `GET /monitor/dashboard`

* 权限与现有监控接口一致（网关注入用户信息）；无需入参。
* 缓存：`pmhub.monitor.dashboardCacheSeconds`（默认 5 秒），缓存对象 `DashboardVO`；过期后重新并行扇出。
* 并行：复用 `monitorAggregatorExecutor`（4/8/32），对每个实例并行取 health、runtime、thread-pools；单实例失败只影响该实例，`message` 返回原因。
* 返回 `DashboardVO`：`generatedAt`、`kpi`、`poolSummary`、`attention[]`、`services[]`。

#### 3.5.2 `GET /monitor/services/{serviceName}`

* `serviceName` 必须命中白名单，否则 400；无实例时返回 `status=UNREGISTERED` 的 `ServiceMonitorVO`。
* 返回与 `dashboard.services[]` 元素同结构，缓存 5 秒。
* 服务详情页直接消费 `/monitor/services/{serviceName}` 与 `/monitor/dashboard` 聚合结果，不再依赖旧实例详情接口。

#### 3.5.3 返回结构（示例）

```json
{
  "generatedAt": "2026-12-24 15:42:08",
  "kpi": {
    "serviceTotal": 6, "serviceOnline": 6,
    "instanceTotal": 6, "instanceOnline": 6,
    "poolTotal": 19, "poolWarn": 1, "poolIdle": 1,
    "totalRejections": 0,
    "maxHeapService": { "serviceName": "pmhub-project", "displayName": "项目管理", "heapUsagePercent": 42.1, "heapUsedBytes": 226492416, "heapMaxBytes": 536870912 }
  },
  "poolSummary": { "total": 19, "normal": 17, "warn": 1, "idle": 1 },
  "attention": [
    {
      "level": "WARN", "type": "POOL_QUEUE",
      "serviceName": "pmhub-system", "displayName": "系统管理",
      "poolBean": "systemIoExecutor", "poolBusinessName": "文件导入导出",
      "message": "队列水位 82%（82 / 100）",
      "detail": "任务积压速度超过处理速度，建议检查正在导出的文件任务"
    }
  ],
  "services": [
    {
      "serviceName": "pmhub-workflow", "displayName": "审批流程",
      "status": "UP", "instanceCount": 1, "threadPoolSupported": true,
      "runningSeconds": 183120, "systemCpuUsage": 8.2, "threadLive": 68,
      "threadDaemon": 58, "threadPeak": 84,
      "heapUsedBytes": 177209344, "heapMaxBytes": 536870912, "heapCommittedBytes": 268435456,
      "heapUsagePercent": 33.0,
      "nonHeapUsedBytes": 98566144,
      "gcCount": 21, "gcPauseSeconds": 0.74, "gcMaxPauseSeconds": 0.08,
      "gcLiveDataBytes": 74448896, "gcMaxDataBytes": 134217728,
      "poolCount": 5, "poolWarnCount": 0, "poolMaxQueueUsagePercent": 2.0,
      "pools": [
        {
          "instanceKey": "pmhub-workflow-192.168.1.8:6808",
          "beanName": "notifyOutboxExecutor", "poolType": "COMMON",
          "businessName": "通知发送",
          "responsibility": "发件箱里的邮件、企业微信通知并发投递",
          "impact": "丢弃本轮，记录仍在库，定时任务 30 秒后重投",
          "trigger": "通知发件箱定时任务 / 审批事件",
          "state": "NORMAL",
          "coreSize": 2, "maxSize": 4, "poolSize": 2, "activeCount": 0, "largestPoolSize": 4,
          "queueSize": 4, "queueCapacity": 200, "queueRemainingCapacity": 196, "queueUsagePercent": 2.0,
          "taskCount": 1284, "completedTaskCount": 1284,
          "rejectionCount": 0, "rejectionGrowing": false,
          "rejectionPolicyType": "CUSTOM", "rejectionPolicyDesc": "丢弃本次"
        }
      ],
      "instances": [
        {
          "instanceKey": "pmhub-workflow-192.168.1.8:6808",
          "host": "192.168.1.8", "port": 6808,
          "status": "UP", "message": null,
          "runningSeconds": 183120, "systemCpuUsage": 8.2, "threadLive": 68,
          "threadDaemon": 32, "threadPeak": 84,
          "heapUsedBytes": 177209344, "heapMaxBytes": 536870912, "heapCommittedBytes": 268435456,
          "heapUsagePercent": 33.0, "nonHeapUsedBytes": 98566144,
          "gcCount": 21, "gcPauseSeconds": 0.74, "gcMaxPauseSeconds": 0.08,
          "gcLiveDataBytes": 74448896, "gcMaxDataBytes": 134217728,
          "threadPools": []
        }
      ]
    }
  ]
}
```

字段约定：

* 服务级 `pools` 为该服务所有实例线程池的扁平合并，每个池多带 `instanceKey`；`instances[].threadPools` 放同一份每实例明细（前端详情页用服务级 `pools`，总览页只用服务级汇总）。
* 所有可能为空的数值字段为 `null`，前端显示“未上报”；`queueUsagePercent` 对无界队列为 `null`。
* `status` 枚举：服务 `UP / DEGRADED / DOWN / UNREGISTERED`；实例 `UP / DOWN / OUT_OF_SERVICE / UNKNOWN`；池 `NORMAL / WARN / IDLE`。
* `rejectionPolicyDesc` 中文名由后端给：CALLER_RUNS → “由提交线程执行”、ABORT → “抛异常”、DISCARD → “丢弃本次”、DISCARD_OLDEST → “丢弃最旧任务”、CUSTOM → “丢弃本次（自定义）”（按实际策略描述由各池登记更准确，如通知/立项/落地为“丢弃本次”）。
* `trigger` 字段已在 VO 中预留，首期部分池可为空，不展示空行。

#### 3.5.4 删除的接口与代码

* monitor 侧删除：`MonitorBusinessController`（`/monitor/overview`、`/monitor/backlog/{group}`、`/monitor/security/login`、`/monitor/security/operlog`）、`MonitorOverviewService`、`MonitorGroup`、`BusinessCardDTO`、`MonitorOverviewVO`、`business/feign/*` 三个 Feign 与 FallbackFactory（`WorkflowMonitorFeign` 保留告警邮件发送方法，或迁至 `alert` 包）；旧 `GET /monitor/instances` 总览列表接口删除（前端不再调用，实例清单由 dashboard 的 `instances[]` 提供）。
* 业务模块删除（仅旧业务监控，不影响线程池/定时任务监控）：
  * workflow：`monitor/controller/InnerMonitorController` 的 `approval`、`landing-dispatch`、`outbox` 三个查询接口与 `WorkflowMonitorMetricsService`、对应 Mapper；**保留 `alertEmail` 方法**（告警发信继续用）。
  * project：`project/monitor` 包（`task-overdue` 接口 + `ProjectMonitorMetricsService` + Mapper）。
  * system：`system/monitor` 包（`login-stat`、`operlog-stat`、`online` 接口 + `SystemMonitorMetricsService` + Mapper）。
* 对应单元测试一并删除或迁移。
* 保留：`base-security` 的 `InnerThreadPoolController`（线程池指标采集），以及 monitor 的 `MonitorDashboardController`、`MonitorAlertController`、`MonitorInstanceService`（内部 runtime/health 采集）、`MonitorThreadPoolService`、`ActuatorProxyClient`（仅 health/metrics）。
* 2026-12-24 清理（随旧实例详情页下线）：删除 monitor 的 `MonitorInstanceController`、`MonitorLogController`、`logs/*`、`jobexecutions/*`、`LoggerLevelDTO`、`ActuatorProxyClient` 旧诊断方法（threaddump/loggers/logfile/scheduledtasks/putLoggers）及 `RuntimeDTO` 旧字段（类加载、进程 CPU、负载、连接池、HTTP）；删除 `base-security` 的日志环形缓冲（`monitor/log/*`）与定时任务执行历史采集（`monitor/job/*`）及 `spring.factories` 注册；删除 project/workflow `bootstrap.yml` 中 `pmhub.monitor.job-history` 配置；清理告警邮件中指向已删除日志/线程栈的文案。

### 3.6 告警精简

* `MonitorAlertService` 只保留四条规则：实例离线/DOWN、堆使用率 ≥ `heapThreshold`（连续 `heapConsecutiveTimes` 次）、线程池队列水位 ≥ `queueThreshold`、线程池拒绝增长。
* 删除通知发件箱规则及对 workflow / system / project 业务统计的 Feign 调用；告警邮件仍走 workflow `alertEmail`。
* `MonitorProperties.Alert` 删除 `outboxPendingThreshold / outboxFailedThreshold / outboxOldestSeconds`；新增 `dashboardCacheSeconds = 5`。
* `GET /monitor/alerts/status` 保留（运维排查用），总览页不调用、不展示告警配置提示。

### 3.7 并发、缓存与容错

* `DashboardService` 使用 `AtomicReference<CachedDashboard>` 存 `(expireAt, DashboardVO)`；并发请求过期时允许重复计算（单次耗时受 `aggregateTimeoutMs=3000` 限制），不做单飞。
* 所有 Actuator 读取走现有 `ActuatorProxyClient` 超时配置（connect 1s / read 2s）；单实例超时只降级该实例。
* 无新增线程池；聚合任务提交到现有 `monitorAggregatorExecutor`。

---

## 4. 前端设计

### 4.1 路由与页面

| 路由 | 页面 | 说明 |
|---|---|---|
| `/monitor` | `pages/monitor/MonitorCenter.jsx`（重写） | 总览大屏 |
| `/monitor/services/:serviceName` | `pages/monitor/ServiceDetailPage.jsx`（新增） | 服务详情下钻（下钻终点） |

`AppRoutes.jsx` 增加 `monitor/services/:serviceName` 路由；`nav.js` 菜单不变（监控中心 → `/monitor`）。旧实例详情路由 `/monitor/instances/:instanceKey` 与旧页面已于 2026-12-24 删除，监控中心不再提供实例级线程栈 / 日志查询 / 定时任务页面。

### 4.2 总览页结构（对照 `docs/monitor-dashboard-overview.png`）

1. **页头**：标题“监控中心”+ 副标题（服务运行状态 · JVM 内存 · 业务线程池）；右侧“每 15 秒自动刷新”开关、更新时间、刷新按钮。
2. **KPI 条**（5 张卡）：服务在线 `x / 6`、实例在线 `x / x`、需关注线程池 `x / 共 x 个`、最高堆使用率（服务名 + 已用/上限）、线程池累计拒绝。
3. **主网格三列**（三列底边对齐，页面总高约 800px @1440，不再出现大块空白）：
   * 左列（360px）：`服务列表`（合并原“在线服务”列表与底部服务卡片墙，整列一张卡）：每服务一行，含状态点、中文名、包名、状态标签；指标区标签与数值紧邻展示（如“实例 1”），含堆内存使用率与进度条、系统 CPU 与线程数、实例数与运行时长、线程池数量与最高水位；点击进入服务详情。
   * 中列：`核心资源趋势`（面积图 + 页签：堆使用率 / 系统 CPU / 队列水位；顶部当前值、最高、最低；图表按容器实际宽度绘制，坐标文字按真实像素渲染，坐标数值 13px 深色、时间刻度 12px）；下方两卡并排：`线程池状态分布`（环形图居中、图例在下方三列等宽展示）、`队列水位 TOP 5`（两行式横向条形列表，不挤压标签）。
   * 右列（290px）：`需关注`（来自 `attention[]`；无异常时显示“暂无异常”）；`堆使用率 TOP 5`（按服务最差实例，两行式条形列表，卡片撑满列高）。
4. 已删除“监控口径说明”卡片、“服务卡片墙”重复区块、以及所有浏览器端采样说明文案。

### 4.3 服务详情页结构（对照 `docs/monitor-dashboard-service.png`）

1. 面包屑“监控中心 / {服务名}”；标题 + 服务名 + 状态标签 + 实例数；右侧仅保留自动刷新开关、更新时间与刷新按钮（旧“进入实例详情”按钮已删除）。
2. 5 个指标卡：运行时长（含启动时间）、系统 CPU、活跃线程（守护/峰值）、堆使用率（已用/上限）、GC 累计暂停（次数 + 单次最长）。
3. `JVM 内存` 面板：堆已用/上限（条）、堆已提交、非堆已用、GC 次数、GC 累计暂停、单次最长暂停、GC 后老年代存活/最大（条）。
4. 两列：`该服务资源趋势`（页签：堆内存 / 系统 CPU / 活跃线程 / 队列水位，不再显示采样说明）；`线程池概览`（每池一行：业务名 + beanName、队列水位条、水位值或“无界”、状态）。
5. `业务线程池` 卡片区（两列）：每池卡片含业务名 + 池类型标签（业务池/通用池/框架池）+ 状态标签、beanName、灰底说明块（负责 / 满了）、四项指标（活跃/当前/最大 + 条、排队/容量 + 条、已完成、累计拒绝 · 策略 + 状态点）。
6. 底部仅保留“返回监控中心”链接（原实例详情链接已删除）。

### 4.4 交互、状态与采样

* **轮询**：总览页调 `dashboardApi`，服务详情页调 `serviceDetailApi(serviceName)`，间隔 15 秒；`document.hidden` 时暂停，回到前台立即刷新一次；手动刷新立即可用；页头显示“更新于 HH:mm:ss”。
* **失败与空值**：请求失败不覆盖上一次数据，顶部/面板显示“获取失败，点击重试”；字段为 `null` 显示“未上报”；队列容量为 null 显示“无界”；网关 `threadPoolSupported=false` 显示固定说明，不显示线程池卡片。
* **状态色**：只用项目语义色——正常绿、关注橙、危险红、空闲/未注册灰；阈值一律来自后端 `state`/`status`/`attention`，前端不写死 80/85。
* **趋势采样**（`resourceTrend.js`）：
  * 总览页采样 3 组：`avgHeap`（在线服务 `heapUsagePercent` 平均，忽略 null）、`avgSysCpu`（在线服务 `systemCpuUsage` 平均）、`maxQueue`（所有有界池最大 `queueUsagePercent`）。
  * 服务详情页采样 4 组：`heap`、`sysCpu`、`threads`（`threadLive`）、`maxQueue`（该服务有界池最大水位）。
  * 上限 240 点（15 秒 × 1 小时）；页面隐藏时不新增点；切换页签只切换显示字段，不重新采样。
* **下钻**：点击服务列表行、“查看服务 →”、“需关注”链接 → `/monitor/services/{serviceName}`；服务详情页即下钻终点，不再进入实例详情页。
* **图表悬停**：总览页与服务详情页的趋势图、线程池状态环形图、队列水位/堆使用率 TOP 5 均支持鼠标悬停，复用 `components/ChartTooltip.jsx` 固定提示浮层（自动避开视口边缘，样式沿用项目卡片 token）。趋势图按最近采样点吸附，显示竖向参考线、放大数据点及采样时间与数值；环形图悬停扇区或图例时突出弧段、其余变淡、中心切换为该状态数量并显示占比；TOP 5 条悬停时条目高亮描边并显示完整名称、指标值与状态。

### 4.5 前端文件改动清单

| 文件 | 动作 | 说明 |
|---|---|---|
| `src/api/monitor.js` | 改 | 仅保留 `dashboardApi()`、`serviceDetailApi(serviceName)`；旧业务总览、实例列表与旧实例详情/日志接口全部删除 |
| `src/router/AppRoutes.jsx` | 改 | 增加 `monitor/services/:serviceName` 路由；删除旧 `monitor/instances/:instanceKey` 路由 |
| `src/pages/monitor/MonitorCenter.jsx` | 重写 | 总览大屏（2026-12-24 调整为合并服务列表 + 中间图表 + 右侧需关注/堆排行） |
| `src/pages/monitor/ServiceDetailPage.jsx` | 新增 | 服务详情 |
| `src/pages/monitor/components/AreaTrendChart.jsx` | 新增 | 手写 SVG 面积趋势图（不引图表库），支持悬停吸附与提示 |
| `src/pages/monitor/components/ChartTooltip.jsx` | 新增 | 监控图表公共悬停提示浮层（告警看板与运行监控共用） |
| `src/pages/monitor/components/DonutChart.jsx` | 新增 | 线程池状态环形图（图居中 + 底部三列图例） |
| `src/pages/monitor/components/HBarList.jsx` | 新增 | 两行式条形 TOP 列表（队列水位 / 堆使用率），支持撑满列高 |
| `src/pages/monitor/components/PoolCard.jsx` | 新增 | 服务详情线程池卡片 |
| `src/pages/monitor/resourceTrend.js` | 改 | 仅保留总览与服务详情采样口径 |
| `src/pages/monitor/BusinessDrawer.jsx`、`monitorUtils.jsx` 中业务分组常量 | 删/改 | 业务七组下掉；保留格式化工具可迁到 `monitorUtils.js` |
| `InstanceDetailPage.jsx`、`LogSearchPanel.jsx`、`ThreadPoolPanel.jsx`、`JobHistoryPanel.jsx`、`ResourceTrendPanel.jsx`、`useResourceSamples.js`、`instanceLabels.js` | 删 | 旧实例详情页已下线，相关前端文件全部删除 |

### 4.6 视觉规范

* 沿用 `tailwind.config.js` 与 `styles/index.css` 令牌：页底 `surface-page (#f2f3f5)`、卡片 `surface-card (#fff)`、边框 `card-border`、文字 `ink-1..4`、主色 `brand-500 (#1f6fff)`、语义色 `success / warning / danger / info`。
* 数字统一 `font-num`（Bahnschrift / DIN Alternate），卡片圆角 8px、阴影 `shadow-card`，面板标题前 3px 品牌色竖条 + 灰色英文小字。
* 图表全部手写轻量 SVG（面积图、环形图、条形由 div 实现），不引入 echarts 等新依赖。
* 原型文件可直接浏览器打开对照：`docs/monitor-dashboard-prototype.html`、`docs/monitor-service-prototype.html`。

---

## 5. 风险与注意点

1. **GC 指标缺失**：应用启动后尚未发生 GC 时 `jvm.gc.pause` 可能 404，此时三项 GC 值为 null，页面显示“未上报”，不能当成 0。
2. **Dashboard 扇出量**：6 个服务 ×（1 次 health + 约 14 次 metrics）的 Actuator 请求，5 秒缓存可挡住轮询；若后续服务/实例变多，可改为一次 `/actuator/metrics` 批量或延长缓存，不在本期做。
3. **拒绝增长基线**：内存基线在 monitor 重启后清零，首轮只建基线不报增长；该标记只作“关注”提示，不能替代告警历史。
4. **服务未注册**：`UNREGISTERED` 时没有实例，服务详情页只显示空态与“等待实例注册”，不再提供实例详情入口。
5. **删除内部接口的连带引用**：删除 workflow `InnerMonitorController` 的 `approval / landing-dispatch / outbox` 时保留 `alertEmail`；删除前先全局检索 Feign、测试、线程池任务引用，避免误删编译失败。
6. **旧告警配置**：Nacos 上历史 `pmhub.monitor.alert.outbox*` 配置项删除后无影响（代码不再读取），保留在 Nacos 也不报错。
7. **前端旧入口**：旧主页跳转 URL（带概览参数）不再使用，统一进入 `/monitor`；`InstanceDetailPage` 内部回跳 `/monitor` 正常。

---

## 6. 验收口径（摘要，详见任务清单）

* 后端：`mvn -DskipTests package` 通过；新增/修改类有单测（GC 解析、状态派生、未注册占位、dashboard 缓存、线程池元数据透传）；接口 JSON 字段与 3.5.3 一致。
* 前端：`npm run build` 通过；真实用户路径 `/monitor` → 点击服务 → 服务详情 → 返回监控中心，全程无控制台报错。
* 页面：总览 5 个 KPI、6 个服务行、分布/趋势/TOP/需关注都有真实数据；停掉某个服务后对应行显示“未注册/离线”而不是消失；停掉服务后点进服务详情显示空态；字段缺失显示“未上报”而不是 0。
