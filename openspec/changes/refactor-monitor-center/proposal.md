# Proposal

## Why

现有 `pmhub-monitor`（6888）由三块构成：Spring Boot Admin 自带 Web 面板、依赖 Prometheus 的告警评估包（PromQL 拉取、状态机评估、日志 / 邮件渠道）、各服务 Micrometer 埋点。该链路以 Prometheus / Grafana / SkyWalking 为外部依赖，而本次架构目标已确定移除这些中间件，旧面板与告警代码随之失去基础。

同时，旧面板只暴露系统线程池、JVM 等运行态信息，缺少业务视角的积压、失败、卡住与安全风险观测；功能业务页虽有各类大盘，但监控视角需要一份全局、窄口径的健康度总览，且不应与业务列表页重复统计。因此需要把 monitor 重构为只出聚合接口的服务，由 `pmhub-web` 自建监控 UI。

## What Changes



1. **废弃旧监控链路**：删除 SBA 面板（`@EnableAdminServer`、`AdminDiscoveryRefresher`、`PmHubStatusChangeNotifier`、SBA 表单登录）、alert 整包（Prometheus 客户端、规则评估、去重、日志 / 邮件通知渠道）；移除 prometheus registry、mail、SBA starter 依赖；清理 Nacos 中旧的 SBA / 告警 / 登录配置。

2. **monitor 转为聚合层**：通过 Nacos DiscoveryClient 发现实例；运行态按实例直连 Actuator 代理读取；业务态通过 Feign + `@InnerAuth` 内部接口取数，monitor 不跨库直连业务库。

3. **运行态指标**：实例健康与组件明细、JVM / 线程 / GC / 类加载、CPU / 负载、HikariCP 连接池、HTTP 总量 / 错误率 / 平均耗时 / 慢接口 TOP；下钻含线程栈、日志级别查看与调整、实时日志尾部、定时任务清单。

4. **业务态七组全局口径**：审批积压、立项补偿、通知积压、变更生效缺口、登录与安全、操作日志异常、任务逾期；不搬功能页已有的业务大盘，不做 P95/P99 分位数。

5. **前端自建监控中心**：`/monitor` 路由下实例卡片网格 + 七组业务卡片网格，实例抽屉八页签下钻，业务抽屉明细分页；权限标识 `monitor:view`，日志级别调整权限 `monitor:logger:edit`。

6. **引入 MDC 轻量链路标识**：请求入口生成 / 回填 `X-Trace-Id`，Feign 透传，线程池 / 定时任务线程拷贝上下文，logback pattern 输出 traceId；不引入 APM 平台。

7. **第二期诊断增强**：实例下钻改为独立整页；基于 MDC 提供跨服务日志检索；展示业务线程池队列/拒绝次数/拒绝策略；采集定时任务执行历史；浏览器打开期间采样资源趋势；增加可配置阈值告警邮件。本期仍不引入时序库、SkyWalking 或自动处置引擎。

## Capabilities

### New Capabilities



* `monitor-center`：监控中心能力，覆盖服务实例运行态聚合与下钻、七组业务健康度总览与明细、权限分级与审计，以及基于 MDC 的请求日志链路标识。

### Modified Capabilities

无。`openspec/specs/` 当前为空，本 change 不修改既有已落地规格。

## Impact



* **后端模块**：`pmhub-monitor` 包结构重组（instance /business/controller/config）；`pmhub-workflow`、`pmhub-project`、`pmhub-system` 各新增只读内部监控接口与统计 SQL；`pmhub-auth` 沿用现有 Counter 埋点。

* **接口**：新增 monitor 对外聚合接口（主站 JWT）；新增各服务 `/inner/monitor/**` 内部接口（`FROM_SOURCE=inner` 头校验）。

* **依赖**：monitor 与各业务服务移除 `micrometer-registry-prometheus`；monitor 移除 `spring-boot-admin-starter-server`、`spring-boot-starter-mail`；保留 actuator、nacos-discovery、web。

* **配置**：网关 Nacos 配置追加 `/monitor/**` 路由；共享配置 exposure 去掉 prometheus、补充 scheduledtasks；monitor 旧安全 / UI / 告警配置清空；超时、缓存 TTL、阈值等外置到 Nacos。

* **前端**：新增 `src/api/monitor.js`、`src/pages/monitor/` 下主页与两个抽屉组件、工具函数；注册路由与侧边栏入口；字段映射走 `backendAdapter.js`。

* **数据库**：仅新增菜单 SQL（`monitor:view`、`monitor:logger:edit`）并授权管理员角色；不改动业务表结构。

* **日志**：各服务 Web 过滤器、Feign 拦截器、线程池装饰器、logback pattern 接入 MDC；网关 WebFlux 单独做 Reactor Context 适配验证。