# PMHub 监控服务重开发开发文档

> **已废弃（2026-12-24）**：业务七组监控已下线，新范围（服务状态 / 线程池 / JVM 内存）见 `docs/monitor-redesign-v2-design.md` 与 `docs/monitor-redesign-v2-tasklist.md`，本文仅作历史记录保留。

> 版本：2026-12-10
> 范围：
>
> `pmhub-monitor`
>
> （6888）后端重构 + 
>
> `pmhub-web`
>
>  新增监控页面
> 目标：废弃 SBA 面板与 Prometheus 告警链路；monitor 只暴露聚合接口，UI 由 pmhub-web 自建；运行态读 Actuator，业务态只看「积压 / 失败 / 卡住 / 安全风险」七组。

## 1. 背景与决策

### 1.1 旧实现（待废弃）



* **SBA 面板**：`@EnableAdminServer` 自带 Web 面板 + Nacos 实例纳管 + 表单登录。

* **alert 包**：PrometheusClient 调 PromQL，Evaluator 状态机评估，日志 / 邮件两个通知渠道。

* **业务埋点**：各服务 Micrometer Gauge/Counter，旧链路由 Prometheus 抓取。

### 1.2 三条已拍板结论



1. 业务态只做七组「积压 / 失败 / 安全风险」，不搬业务大盘。

2. HTTP 不做 P95/P99，只看请求量、错误率、平均耗时、慢接口 TOP。

3. 业务数据走内部接口（`@InnerAuth`），monitor 不跨库直连业务库。

### 1.3 架构目标

Prometheus、Grafana、SkyWalking Agent 及 monitor 内 Prometheus 评估代码全部删除；monitor 服务位保留，本地启动链路仍包含它。

## 2. 范围边界

### 2.1 第一期纳入

**运行态（Actuator，monitor 代理各实例）**：实例健康与组件明细、JVM / 线程 / GC / 类加载、CPU / 负载、连接池、HTTP 总量 / 错误率 / 慢接口；下钻含线程栈、日志级别、实时日志、定时任务。

**业务态（七组，全局口径）**



| 编号 | 分组   | 核心指标                                | 归属            |
| -- | ---- | ----------------------------------- | ------------- |
| B1 | 审批积压 | 待审节点数；最老停留时长                        | workflow      |
| B2 | 立项补偿 | 重试中数；耗尽待人工数；最老停留                    | workflow      |
| B3 | 通知积压 | 待发 / 失败待人工按渠道计数；最老停留                | workflow      |
| B4 | 变更生效 | 待生效数；生效失败数                          | workflow      |
| B5 | 登录安全 | 今日成功 / 失败；锁定数；近 7 天失败趋势；原因 TOP；在线会话 | system / auth |
| B6 | 操作异常 | 今日操作数；失败数；近 7 天趋势                   | system        |
| B7 | 任务逾期 | 全局逾期数；最老逾期天数                        | project       |

### 2.2 明确不做



* 不重复功能页已有的大盘：项目 / 申报 / 评审 / 经费 / 提醒的状态分布、趋势、排名、平均分、进度分布。

* 不做测试管理、成果、基础数据规模统计；不做 HTTP 分位数；不做历史时序曲线。

* 不做阈值规则、PromQL 评估、主动告警推送；异常只在页面标红。

* 不引入 Prometheus / Grafana / SkyWalking，不新增时序库。

## 3. 总体架构



```
pmhub-web（/monitor 路由，JWT 登录态）
   ▼
pmhub-gateway（6880，新增 /monitor/** 路由 → lb://pmhub-monitor）
   ▼
pmhub-monitor（6888，聚合层，不连业务库）
   ├─ ① DiscoveryClient 取实例 host/port
   ├─ ② 运行态：直连各实例 /actuator/** 代理读取
   └─ ③ 业务态：Feign 调内部接口（@InnerAuth，FROM_SOURCE=inner）
          workflow（B1-B4） / project（B7） / system（B5、B6）
```

**边界约定**



* monitor 不读业务库表；业务数字由所属服务内部接口返回。

* 内部接口只做只读 count/min，不带数据范围校验；沿用 `InnerApplyController` 惯例：单独 Controller、方法级 `@InnerAuth`、不依赖登录态。

* Actuator 直连走内网，不走内部鉴权头，也不挂主站 JWT。

## 4. 后端设计

### 4.1 monitor 包结构



```
pmhub-monitor/src/main/java/com/laigeoffer/pmhub/monitor/
├── MonitorApplication.java          // 保留 Nacos 注册 / 配置
├── instance/                        // 实例发现 + Actuator 代理
│   ├── MonitorInstanceService.java
│   ├── ActuatorProxyClient.java
│   └── dto/
├── business/                        // 七组聚合
│   ├── MonitorOverviewService.java
│   ├── feign/                       // 各服务内部接口 Feign 客户端
│   └── dto/
├── controller/
│   ├── MonitorInstanceController.java
│   └── MonitorBusinessController.java
└── config/MonitorProperties.java    // 超时、缓存 TTL、阈值等外置配置
```

### 4.2 实例发现与 Actuator 代理

**怎么做**



* `DiscoveryClient.getInstances(serviceName)` 取实例；固定清单：gateway /auth/system /project/workflow /monitor（monitor 自身也入列）。

* 代理只取固定指标名清单（见 5.2），不透传任意指标名。

* 日志级别调整是写操作，走独立接口 + 主站 JWT + 按钮权限。

**注意事项**



* 单次连接超时 1s、读取超时 2s；单实例失败置 `UNKNOWN` 降级，其余实例不受影响。

* `instanceKey` 必须命中 Nacos 实例清单，禁止前端传任意 host:port（防 SSRF）。

* actuator 代理不自动重试，避免对故障实例放大压力。

### 4.3 业务聚合

**怎么做**



* 总览并行拉各服务内部接口，组装七张卡片；某服务不可达，该组返回 `UNAVAILABLE`，不影响其他组。

* 停留时长由所属服务算好秒数返回（`oldestSeconds`），前端只做格式化，monitor 不二次推算。

* 计数 SQL 复用现有 MetricsMapper 口径（删除标记、状态枚举、当日零点）。

**注意事项**



* 内部调用走 Feign + FallbackFactory（沿用 workflow 现有 `ProjectFeignService` 范式），fallback 记日志并返回 `UNAVAILABLE`，不抛异常。

* 无积压时 `oldestSeconds=null`；错误率分母为 0 返回 0；不允许出现 NaN 或缺字段。

### 4.4 内部接口清单（monitor → 业务服务，`@InnerAuth`）



| 归属       | 路径                                      | 返回口径                                                        | SQL 复用 / 新增                                                  |
| -------- | --------------------------------------- | ----------------------------------------------------------- | ------------------------------------------------------------ |
| workflow | `/workflow/inner/monitor/approval`      | pendingCount、oldestSeconds                                  | 复用 countPendingNodes、minPendingNodeCreatedTime               |
| workflow | `/workflow/inner/monitor/project-sync`  | pendingCount、failedCount、oldestSeconds                      | 复用两个 count；新增最老时间 min                                        |
| workflow | `/workflow/inner/monitor/outbox`        | groups（channel×status 计数）、oldestSeconds                     | 复用 countOutboxByChannelAndStatus、minOutboxPendingCreatedTime |
| workflow | `/workflow/inner/monitor/change-effect` | pendingCount、failedCount                                    | 新增 count（pmhub\_project\_change）                             |
| project  | `/project/inner/monitor/task-overdue`   | overdueCount、oldestOverdueDays                              | 复用 countOverdueTasks；新增最老逾期 min                              |
| system   | `/system/inner/monitor/login-stat`      | todaySuccess、todayFailure、lockedCount、last7Days、failureTop5 | 新增统计 SQL；锁定数走 Redis                                          |
| system   | `/system/inner/monitor/operlog-stat`    | todayCount、failureCount、last7Days                           | 新增统计 SQL                                                     |
| system   | `/system/inner/monitor/online`          | onlineSessions                                              | Redis 键扫描 login\_tokens:\*                                   |

补充：auth 的 `pmhub.login.failure`、`pmhub.login.locked` 两个 Counter 不另开接口，monitor 从 auth `/actuator/metrics/<name>` 读累计值。

### 4.5 monitor 对外接口（前端 → monitor，主站 JWT）



| 路径                                         | 方法        | 用途                                          |
| ------------------------------------------ | --------- | ------------------------------------------- |
| `/monitor/instances`                       | GET       | 实例总览：状态、实例数、运行时长、堆占用、CPU、连接池、错误率            |
| `/monitor/instances/{key}/health`          | GET       | 单实例健康组件明细                                   |
| `/monitor/instances/{key}/runtime`         | GET       | JVM / GC / 线程 / 类加载、CPU、连接池、HTTP 汇总与慢接口 TOP |
| `/monitor/instances/{key}/threaddump`      | GET       | 线程栈摘要（按需加载）                                 |
| `/monitor/instances/{key}/loggers`         | GET / PUT | 日志级别清单 / 调整级别（写操作）                          |
| `/monitor/instances/{key}/logfile`         | GET       | 实时日志尾部                                      |
| `/monitor/instances/{key}/scheduled-tasks` | GET       | 定时任务清单                                      |
| `/monitor/overview`                        | GET       | 七组卡片：计数、停留时长、状态等级                           |
| `/monitor/backlog/{group}`                 | GET       | 分组明细，分页 `{ list, total }`                   |
| `/monitor/security/login`                  | GET       | 登录安全明细与趋势                                   |
| `/monitor/security/operlog`                | GET       | 操作日志异常明细与趋势                                 |

`instanceKey = 服务名-ip:port`；总览按服务聚合，下钻按实例定位。

### 4.6 配置变更

**网关路由**（Nacos `pmhub-gateway-dev.yml` routes 追加）



```
- id: pmhub-monitor
  uri: lb://pmhub-monitor
  predicates:
    - Path=/monitor/**
  filters:
    - StripPrefix=0
```

**Actuator 暴露端点**（共享配置，去掉 prometheus，补 scheduledtasks）



```
management:
  endpoints:
    web:
      exposure:
        include: 'health,info,metrics,loggers,logfile,threaddump,scheduledtasks'
```

### 4.7 旧代码清理清单

**删除 alert 整包**：PrometheusClient、AlertEvaluator、AlertProperties、AlertRule、AlertDispatcher、AlertDedupCache、AlertMessage、AlertLevel、AlertState、AlertNotifier、LogAlertNotifier、MailAlertNotifier。

**改造 / 删除类**



* 启动类去掉 `@EnableAdminServer`。

* `WebSecurityConfigurer`：删 SBA 表单登录，改走主站 JWT。

* `AdminDiscoveryRefresher`：删除（DiscoveryClient 按需拉取替代）。

* `PmHubStatusChangeNotifier`：删除（第一期不做主动告警）。

**依赖清理**



* monitor pom：移除 `spring-boot-admin-starter-server`、`micrometer-registry-prometheus`、`spring-boot-starter-mail`；保留 web、nacos-discovery、actuator。

* 各业务服务：移除 `micrometer-registry-prometheus`，保留 actuator 与现有埋点。

* Nacos：`pmhub-monitor-dev.yml` 删 `spring.security.user`、`spring.boot.admin.ui`、`pmhub.alert.*`；共享配置端点去掉 `prometheus`。

## 5. 数据口径

### 5.1 七组业务口径



* **B1 审批积压**：`pmhub_approval_node` `status=0` 全局计数；最老取 `min(created_time)`。明细：申报单号、项目名、节点名、审批人、到达时间、停留时长。

* **B2 立项补偿**：`pmhub_apply` 未删除、`status='APPROVED'`、`project_id is null`；`sync_status=0` 重试中、`=2` 耗尽待人工。明细：单号、项目名、部门、负责人、重试次数、失败原因、通过时间。

* **B3 通知积压**：channel（EMAIL/WECOM/LOG）× status（0 待发 / 2 失败待人工）；1 已发、3 已跳过不计。明细：渠道、业务类型、收件人、标题、状态、重试次数、下次尝试、失败原因。

* **B4 变更生效**：`pmhub_project_change` 生效状态 0 待生效、2 生效失败。明细：变更单号、项目名、类型、审批状态、生效状态、失败原因。

* **B5 登录安全**：`sys_logininfor` 今日零点起按 status 统计；锁定数取 `account_lock:*`，在线数取 `login_tokens:*`；近 7 天按天聚合失败；原因 TOP5 按 `msg` 分组。

* **B6 操作异常**：`sys_oper_log` 今日总数、`status=1` 失败数；近 7 天按天聚合总数与失败数。

* **B7 任务逾期**：`pmhub_project_task` 未删除、`close_time is not null`、`< now()`、`status<>2`；最老逾期天数按最早截止时间算。明细：任务名、项目名、负责人、截止时间、逾期天数、优先级。

### 5.2 运行态指标选取



| 类别   | 指标 / 端点                                                         | 页面展示                              |
| ---- | --------------------------------------------------------------- | --------------------------------- |
| 健康   | `/actuator/health`                                              | 整体状态 + db/redis/diskSpace/ping 组件 |
| 堆内存  | `jvm.memory.used/max/committed`（heap）                           | 已用 / 最大 / 占用率                     |
| 非堆   | `jvm.memory.used`（nonheap）                                      | 已用                                |
| GC   | `jvm.gc.pause`、GC 次数                                            | 次数、累计暂停耗时                         |
| 线程   | `jvm.threads.live/daemon/peak/started`                          | 活跃 / 守护 / 峰值                      |
| 类加载  | `jvm.classes.loaded/unloaded`                                   | 已加载 / 已卸载                         |
| CPU  | `process.cpu.usage`、`system.cpu.usage`、`system.load.average.1m` | 进程 / 系统 CPU、负载                    |
| 连接池  | `hikaricp.connections.active/idle/pending/max/timeout`          | 活跃 / 空闲 / 等待 / 最大 / 超时            |
| HTTP | `http.server.requests`（count/mean，uri、status 标签）                | 总量、平均耗时、错误率、慢接口 TOP               |
| 诊断   | threaddump / loggers / logfile / scheduledtasks                 | 按需加载                              |

## 6. 工程化设计

### 6.1 容错与降级

**怎么做**：总览并行调用，独立线程池舱壁隔离；设整体兜底超时（建议 3s），超时未完成的分组标 `UNAVAILABLE`；Feign 配 FallbackFactory；实例错误分类为连接拒绝 / 超时 / 5xx，分别映射 DOWN / UNKNOWN。

**注意事项**：一个实例挂掉不能让总览接口 500；降级只返回状态和提示，不抛异常；慢服务不能占满 monitor 线程。

### 6.2 聚合缓存

**怎么做**：总览结果本地缓存 10\~15s，同窗口轮询复用；实例详情、线程栈、实时日志不缓存。

**注意事项**：缓存只作性能优化，monitor 多副本间允许短暂不一致；缓存 key 按服务分组，避免一组失效全量重拉。

### 6.3 安全与审计

**怎么做**：权限分两级 —— 查看 `monitor:view`，日志调整 `monitor:logger:edit`；日志级别调整用 `@Log` 切面留痕（操作人、实例、logger、旧级别→新级别）；`env`、`heapdump` 第一期不对前端开放；内部接口不经过网关对外。

**注意事项**：内部头 `FROM_SOURCE=inner` 依赖内网信任，monitor 不把内部接口挂到网关路由；日志内容、错误原因、接口名渲染要转义，禁用 `dangerouslySetInnerHTML`。

### 6.4 健壮性边界

**怎么做**：状态枚举后端固化（审批节点、同步状态、Outbox、变更生效），计数 SQL 注释口径，不写魔法值；明细分页统一 `{ list, total }`，默认按停留时长倒序，排序字段走白名单；近 7 天趋势 SQL 确认 `login_time`、`oper_time` 有索引。

**注意事项**：无数据时停留时长返回 null；除零返回 0；明细查询只允许白名单排序字段，不接任意参数。

### 6.5 monitor 自身可观测

**怎么做**：记录每次扇出的目标服务、耗时、成败、降级次数，从自身 actuator 暴露；调用日志带目标服务与结果。

**注意事项**：监控页慢了要能定位是哪个业务服务拖的；自身指标也要能在实例列表下钻到。

### 6.6 配置外置与无状态

**怎么做**：代理超时、缓存 TTL、刷新间隔、四档阈值、实例白名单、内部接口前缀全部进 Nacos；monitor 不存本地会话 / 文件，支持多副本。

**注意事项**：代码里不写死阈值和地址；monitor 注册 Nacos 但不被业务负载均衡选中。

### 6.7 前端工程化

**怎么做**：页面隐藏时暂停轮询；处理请求竞态（以最后一次响应为准）；七组卡片独立加载、独立降级；抽屉页签进入时才请求；接口字段映射统一走 `backendAdapter.js`。

**注意事项**：某组失败只降级该卡，不整页白屏；刷新失败保留上次数据并提示；骨架屏先行。

### 6.8 测试要求

**怎么做**：聚合服务 mock 三个 Feign 客户端，覆盖正常 / 超时 / 降级 / 空结果 / 部分失败；内部接口 count SQL 测试；除零、空停留边界用例；状态等级、时长格式化纯函数单测。

**注意事项**：遵循 AGENTS.md：入参校验、空值边界、不吞异常、不绕过权限。

## 7. 链路追踪：MDC

### 7.1 有什么用



* 同一条请求在网关 → 各服务日志里带同一个 traceId，按 ID 跨服务 grep 还原调用链。

* 报错快速归属到服务、线程、时间点；可按 applyNo /projectId/userId 等业务单号检索日志。

* 定时任务 / 异步线程在 MDC 放 jobName、批次号，区分调度批次；监控探测调用可与真实业务请求区分。

### 7.2 与 SkyWalking 的区别



| 维度   | MDC               | SkyWalking                   |
| ---- | ----------------- | ---------------------------- |
| 本质   | 日志框架的线程上下文工具，嵌入应用 | 独立 APM：Agent + OAP + 存储 + UI |
| 数据形态 | 日志文本里的标识，靠检索      | 结构化 Span 落库，UI 看瀑布图 / 拓扑     |
| 埋点   | 代码手动塞值、过滤器回填      | Agent 字节码增强，自动埋点透传           |
| 能力   | 日志串联、按标识检索        | 调用链、拓扑、慢调用、性能指标、告警           |
| 成本   | 几乎为零，无新中间件        | 需部署 OAP 与存储，服务挂 Agent        |

两者不互斥：SkyWalking 也会把 traceId 放进 MDC。本项目已移除 SkyWalking，用 MDC 做轻量链路；MDC 不提供拓扑图、慢调用排行、链路耗时分解这些 APM 能力。

### 7.3 怎么做



1. **入口生成 / 回填**：Web 服务加请求过滤器，优先读请求头 `X-Trace-Id`，没有就生成 UUID 放入 MDC，响应头回写；请求结束 `MDC.clear()`。

2. **跨服务透传**：扩展现有 `FeignRequestInterceptor`，把 MDC 的 traceId 放进 Feign 请求头；下游过滤器读头回填 MDC。

3. **异步线程池**：提交任务时拷贝父线程 MDC（TaskDecorator / 线程池装饰器），执行前 set、执行后清；定时任务线程同样设置。

4. **日志格式**：各服务 logback pattern 加 `%X{traceId:-}`（可加 `%X{userId:-}`）。

5. **monitor 调用**：monitor 调内部接口带上自己的 traceId，下游日志可追溯到监控探测。

### 7.4 注意事项



* **网关是 WebFlux**：MDC 基于 ThreadLocal，Reactor 线程会切换，不能照搬 Web 过滤器；需用 Reactor Context 传递，或在过滤器把 traceId 放入响应上下文，单独验证。

* 线程池 / 定时任务不拷贝 MDC 会丢 traceId；线程复用不清 MDC 会串号。

* 第一期只做日志串联，不做链路存储和可视化页面。

## 8. 前端页面设计

### 8.1 路由与菜单



* 路由 `/monitor`，懒加载 `src/pages/monitor/MonitorCenter.jsx`；菜单「监控中心」，权限 `monitor:view`。

* 页面只调 `src/api/monitor.js`，不直接 fetch；字段映射走 `backendAdapter.js`。

### 8.2 整体布局

单页上下两块：上方「服务实例」卡片网格，下方「业务健康度」七张卡片；点卡片开右侧抽屉下钻，无独立二级页。



```
┌────────────────────────────────────────────────────────────────┐
│ 监控中心                              [自动刷新 30s] [刷新] 12:03 │
├────────────────────────────────────────────────────────────────┤
│ 一、服务实例                                                      │
│  ┌─────────┐ ┌─────────┐ ┌─────────┐ ┌─────────┐ ┌─────────┐ │
│  │● gateway│ │● auth   │ │● system │ │● project│ │● workflow│…│
│  │ 运行时长  │ │ 堆/CPU  │ │ 连接池   │ │ 错误率   │ │         │ │
│  └─────────┘ └─────────┘ └─────────┘ └─────────┘ └─────────┘ │
├────────────────────────────────────────────────────────────────┤
│ 二、业务健康度（4 + 3 卡片）                                      │
│  审批积压 │ 立项补偿 │ 通知积压 │ 变更生效                          │
│  登录安全 │ 操作异常 │ 任务逾期                                    │
└────────────────────────────────────────────────────────────────┘
```

### 8.3 实例卡片

状态点（绿 UP / 红 DOWN / 灰 UNKNOWN / 黄 OFFLINE）+ 服务名 + 实例数；运行时长、堆占用条、CPU；底部连接池 `活跃/最大`、错误率。整卡点开下钻抽屉；不可达置灰，其余信息降级 `—`。

### 8.4 业务卡片

标题 + 主数字（单位）+ 次级信息 + 最老停留；右上角等级标签。



| 等级  | 颜色 | 触发                             |
| --- | -- | ------------------------------ |
| 正常  | 绿  | 计数为 0 或低于警告阈值                  |
| 警告  | 黄  | 计数 > 0 未达异常阈值；或最老停留超 1 天       |
| 异常  | 红  | 存在耗尽 / 失败待人工 / 生效失败；或最老停留超 3 天 |
| 不可用 | 灰  | 服务不可达，返回 UNAVAILABLE           |

阈值第一期写 monitor 配置，不做页面配置。

### 8.5 实例下钻抽屉（宽约 720px）

页签：概览（健康组件 / 运行时长 / 启动时间 / 版本）、JVM 与线程、连接池、HTTP 接口（总量 / 平均耗时 / 错误率 / 慢接口 TOP）、线程栈、日志级别（行内下拉调整）、实时日志（尾部 + 暂停 / 刷新）、定时任务。页签进入时才加载，首开只加载概览。

### 8.6 业务明细抽屉



* 积压 / 补偿 / 通知 / 变更 / 逾期：明细分页表格，字段见 5.1。

* 登录安全：成功 / 失败 / 锁定 / 在线四数字 + 7 天趋势条 + 原因 TOP。

* 操作异常：今日操作 / 失败两数字 + 7 天趋势。

* 明细行带「跳转业务页」入口，只带路由参数，不在监控页做编辑操作。

### 8.7 前端文件清单



| 文件                                     | 说明                    |
| -------------------------------------- | --------------------- |
| `src/api/monitor.js`                   | 实例、运行态、总览、明细、安全统计接口封装 |
| `src/pages/monitor/MonitorCenter.jsx`  | 主页（实例网格 + 业务卡片网格）     |
| `src/pages/monitor/InstanceDrawer.jsx` | 实例下钻抽屉与页签             |
| `src/pages/monitor/BusinessDrawer.jsx` | 业务分组明细抽屉              |
| `src/pages/monitor/monitorUtils.jsx`   | 等级、颜色、时长格式化纯函数        |
| `src/router/AppRoutes.jsx`             | 注册 `/monitor` 懒加载路由   |
| `src/layout/nav.js`                    | 侧边栏入口与路由解析            |
| `src/lib/backendAdapter.js`            | 接口字段与页面字段映射           |

## 9. 权限与菜单



* 菜单「监控中心」：path `monitor`，类型 C，权限 `monitor:view`；按钮权限 `monitor:logger:edit`。

* 菜单脚本放 `sql/` 目录，插入后同步授权管理员角色，第一期仅管理员可见。

* 网关侧 `/monitor/**` 走主站 JWT；内部接口只接受 `FROM_SOURCE=inner`，不对外暴露。

## 10. 实施步骤与验证

### 10.1 实施顺序



1. monitor 骨架：清理旧依赖与 alert 包，启动类、配置、网关路由就位，打通 `/monitor/instances`。

2. 运行态代理：ActuatorProxyClient + 概览 / 健康 / 运行态接口，逐个补齐抽屉页签。

3. 业务内部接口：workflow /project/system 开只读接口与新增统计 SQL。

4. 业务聚合：OverviewService 汇总七组 + 明细接口。

5. 前端：api 封装 → 主页网格 → 实例抽屉 → 业务抽屉 → 路由菜单。

6. 收尾：移除 prometheus registry 与旧 Nacos 配置。

### 10.2 本地验证



1. 中间件 MySQL / Nacos / Redis 本机启动；按 AGENTS.md 起六个服务。

2. 编译：根目录 `mvn -DskipTests package`；单模块 `mvn -o -pl pmhub-modules/pmhub-project -am -DskipTests package`。

3. 接口冒烟：

* `GET /monitor/instances` 返回六实例与健康状态；停掉某服务，对应实例 UNKNOWN，其余正常。

* `/health`、`/runtime` 非空；`/monitor/overview` 七组齐全，未就绪组标 UNAVAILABLE 不报错。

* 内部接口不带 `FROM_SOURCE=inner` 被拒绝。

1. 前端：`npm run dev` → 8081，admin / 123456 登录；卡片加载、抽屉下钻、分页、级别调整、跳转均正常；`npm run build` 通过。

2. 自查：无跨库直连；页面只调 monitor 接口；无 Prometheus / SBA /mail 残留；未改无关业务代码。

## 11. 遗留与扩展预留



* **第一期遗留**：历史趋势曲线、阈值告警与通知渠道、HTTP 分位数、测试 / 成果 / 基础数据统计、多实例横向对比。

* **结构预留**：七组卡片可注册扩展，后续加组不改主流程；DTO 保留实例维度字段；聚合结果保留「等级 + 触发原因」事件结构，后续接通知渠道不用改模型；接口不写死「无历史」，为后续时序留口。

* **线上约束**：线上只执行数据库层 SQL 脚本，代码改动不部署，本地验证通过后交付。