# Tasks

> 勾选状态为实际落地情况；未勾选项在行末注明原因。

## 1. 旧链路清理与 monitor 骨架

* [x] 1.1 删除 monitor 内 alert 整包（PrometheusClient、AlertEvaluator、AlertProperties、AlertRule、AlertDispatcher、AlertDedupCache、AlertMessage、AlertLevel、AlertState、AlertNotifier、LogAlertNotifier、MailAlertNotifier）

* [x] 1.2 启动类去掉 `@EnableAdminServer`；删除 WebSecurityConfigurer、AdminDiscoveryRefresher、PmHubStatusChangeNotifier

* [x] 1.3 monitor pom 移除 `spring-boot-admin-starter-server`、`micrometer-registry-prometheus`、`spring-boot-starter-mail`，保留 web、nacos-discovery、actuator

* [x] 1.4 各业务服务（auth/gateway/project/system/workflow）移除 `micrometer-registry-prometheus`，保留 actuator 与现有埋点

* [x] 1.5 按 instance / business / controller / config 包结构搭好 monitor 骨架与 `MonitorProperties` 配置类

* [x] 1.6 Nacos `pmhub-monitor-dev.yml` 旧 spring.security.user、spring.boot.admin.ui、pmhub.alert.\* 清理脚本已写入 `sql/2026-12-14-monitor-center-config.sql`（脚本交付，未在环境执行）

## 2. 运行态代理

* [x] 2.1 `MonitorInstanceService` 通过 DiscoveryClient 取固定六服务实例清单，monitor 自身入列

* [x] 2.2 `ActuatorProxyClient` 连接超时 1s、读取超时 2s；instanceKey 必须命中 Nacos 清单（`MonitorInstanceServiceTest` 覆盖 SSRF 拒绝）

* [x] 2.3 `/instances` 总览、`/{key}/health`、`/runtime`、`/threaddump`、`/loggers`(GET/PUT)、`/logfile`、`/scheduled-tasks` 全部落地

* [x] 2.4 指标按白名单（`MetricCatalog`）选取；threaddump 摘要；env、heapdump 不对前端开放

* [x] 2.5 日志级别调整走主站 JWT + `monitor:logger:edit`，级别白名单校验，`@Log` 留痕

## 3. 业务内部接口（各业务服务）

* [x] 3.1 workflow `/workflow/inner/monitor/approval`（pendingCount、oldestSeconds）

* [x] 3.2 workflow `/workflow/inner/monitor/project-sync`（pendingCount、failedCount、oldestSeconds）

* [x] 3.3 workflow `/workflow/inner/monitor/outbox`（channel×status 分组计数、oldestSeconds）

* [x] 3.4 workflow `/workflow/inner/monitor/change-effect`（pendingCount、failedCount）

* [x] 3.5 project `/project/inner/monitor/task-overdue`（overdueCount、oldestOverdueDays）

* [x] 3.6 system `/system/inner/monitor/login-stat`（今日成功/失败、lockedCount、last7Days、failureTop5）

* [x] 3.7 system `/system/inner/monitor/operlog-stat`（今日操作数、失败数、last7Days）

* [x] 3.8 system `/system/inner/monitor/online`（Redis `login_tokens:*` 计数）

* [x] 3.9 内部接口单独 Controller、方法级 `@InnerAuth`、不依赖登录态；SQL 口径在 XML 注释中固化

* [ ] 3.10 确认 `login_time`、`oper_time` 趋势字段索引 —— **未验证**，需在目标库执行 `SHOW INDEX` 后确认；缺失时应补索引脚本

## 4. monitor 业务聚合

* [x] 4.1 Feign 客户端 + FallbackFactory，fallback 记日志并返回 `R.fail(503, ...)`

* [x] 4.2 `MonitorOverviewService` 并行扇出七组，独立线程池 `monitorAggregatorExecutor`，整体兜底 3s，总览短缓存可配

* [ ] 4.3 `/backlog/{group}` 分页 `{ list, total }` —— **本期改为返回该组聚合卡片**；明细行由前端跳业务列表页查看，monitor 不重复拉取单据，避免与功能页数据打架

* [x] 4.4 `/security/login`、`/security/operlog` 明细接口

* [x] 4.5 边界：无积压 oldestSeconds/oldestDays 为 null；不可用分组标 `unavailable` 并带说明，不伪造 0

* [ ] 4.6 扇出目标服务、耗时、成败、降级次数结构化记录 —— **未做**；当前只有 warn 级失败日志，后续可加一条聚合耗时 INFO 日志

## 5. 前端监控中心

* [x] 5.1 `src/api/monitor.js` 封装实例、运行态、总览、明细、安全统计接口

* [x] 5.2 `MonitorCenter.jsx` 实例卡片网格 + 七组业务卡片网格，状态等级与颜色映射

* [x] 5.3 `InstanceDrawer.jsx` 六页签（运行概览 / 健康组件 / 日志级别 / 线程栈 / 定时任务 / 日志尾部），页签按需加载；JVM、线程、连接池、HTTP 指标合并进「运行概览」，避免空页签

* [x] 5.4 `BusinessDrawer.jsx` 次级分组列表、登录失败 TOP5、近 7 天趋势、跳转业务页入口

* [x] 5.5 `monitorUtils.jsx` 等级、颜色、时长/字节/百分比格式化纯函数（字节格式化复用 `lib/format`）

* [x] 5.6 注册 `/monitor` 懒加载路由、侧栏「监控中心」入口、`resolveRoute` 面包屑映射

* [x] 5.7 菜单 SQL：`monitor:view`（C）+ `monitor:logger:edit`（F），授权 admin/superadmin —— `sql/2026-12-14-monitor-center-menu.sql`（脚本交付，未在环境执行）

## 6. MDC 链路接入

* [x] 6.1 `base-security` 的 `TraceIdFilter`：读 `X-Trace-Id`，无则生成 UUID 入 MDC，响应头回写，finally `MDC.clear()`

* [x] 6.2 `FeignRequestInterceptor` 优先取 MDC 透传 `X-Trace-Id`；异步线程无请求上下文时也能带上

* [x] 6.3 `MdcTaskDecorator` 装配到基础线程池、立项池、通知发件箱池、监控聚合池

* [x] 6.4 六份 logback pattern 增加 `[%X{traceId:-}]`

* [ ] 6.5 网关 WebFlux 的 Reactor Context 适配 —— **改为等价方案**：网关 `TraceIdGlobalFilter` 生成/透传 `X-Trace-Id` 并写入 exchange 属性，访问日志直接取属性；不使用 ThreadLocal，避免事件循环线程串号。**未实测**，需起网关后验一次日志

* [x] 6.6 monitor 用 Feign 调内部接口时自动带上游 traceId（复用 6.2 的拦截器），监控探测可与业务请求区分

## 7. 配置、编译与验证

* [x] 7.1 网关 `/monitor/**` 路由（lb://pmhub-monitor，StripPrefix=0）—— 已写成 SQL 变更脚本 `sql/2026-12-14-monitor-center-config.sql`

* [x] 7.2 共享配置 exposure 去掉 prometheus、补 scheduledtasks；聚合超时/缓存/阈值/白名单外置 `pmhub.monitor.*` —— 同上脚本

* [x] 7.3 单测：`MonitorOverviewServiceTest`（正常/空结果/单路失败/抛异常/超阈值/缓存）、`MonitorInstanceServiceTest`（SSRF/空 key/无实例/健康不可达/总览降级）、`MdcTaskDecoratorTest`（继承与清理），16 条全绿

* [ ] 7.4 接口冒烟 —— **未执行**（需先重启网关与各服务；线上按约定只跑 DB 脚本，不在线上做代码部署）

* [x] 7.5 `npm run build` 通过（含 `MonitorCenter` chunk）；`npm run dev` 未起浏览器验证

* [ ] 7.6 自查 —— 见交付说明；`mvn -DskipTests package` 因本地网关等进程占用 jar 无法 repackage，已用 `mvn -DskipTests compile` 全量验证通过

## 8. UI 迭代补记（以使用者视角重做信息结构）

* [x] 8.1 `/monitor/overview` 由 `List<BusinessCardDTO>` 改为 `MonitorOverviewVO`（`generatedAt` / `fromCache` / `cards`），页头据此显示「更新于 14:50:12（15s 缓存）」
* [x] 8.2 卡片新增 `oldestAtMillis`，把「最老 210 天」翻成「最早 2026-05-18 · 已停留 210 天」
* [x] 8.3 主指标改 `nullableLong`，缺字段与 0 区分：缺失 → `unavailable` + 「指标未返回」，不再用 0 冒充正常
* [x] 8.4 判级按「用户要不要处理」重定：B4 待生效、B5 单次输错密码均为 normal；B5 今日失败 ≥5 或锁定账号才提示；B2/B3 排队不报警，只看久积与耗尽
* [x] 8.5 前端整页重写：结论条（x 项待处理 + 依据）→ 实例区（状态点、堆/CPU/运行，缺字段显示「未采集」）→ 业务区（异常优先展开、正常组折叠成 chips）
* [x] 8.6 每张问题卡给「建议：…」与「查看详情」，抽屉内补「下一步」、口径说明、无明细时的交代
* [x] 8.7 实例抽屉只渲染有值的指标，未暴露的（GC/负载/连接池/HTTP）合并成一行说明；删掉一排「—」占位
* [x] 8.8 登录失败 TOP5 收窄到近 7 天窗口，与趋势一致；趋势表补齐 7 天、0 值不再标红
* [x] 8.9 失败/空结果/加载三分状态：采集失败给「数据采集失败，点刷新重试」，不再一直显示「正在采集…」
* [x] 8.10 本地验证：monitor 重启 + 前端 build，浏览器逐页核对主页面、实例抽屉（运行概览/健康组件）、B1/B3/B5 业务抽屉，控制台无报错

## 9. 监控台改版（去掉卡片墙、去掉开发者口径、术语中文化）

* [x] 9.1 主页面由「卡片墙」改为控制台：顶部状态带（结论 + 依据）→ 服务实例表（服务/状态/堆内存/CPU/运行）→ 右侧待处理清单（数字 + 依据 + 建议）→ 底部七组业务表格（异常行淡红、关注行淡黄）
* [x] 9.2 页头只留「每 15 秒自动刷新」开关 + 更新时刻 + 刷新按钮；删掉页面底部与抽屉里的「口径：统计由业务服务的内部接口…」等开发者说明，改为 HelpHint 气泡
* [x] 9.3 新增 `instanceLabels.js`：健康组件（db/redis/diskSpace/ping/nacosConfig/nacosDiscovery/discoveryComposite/refreshScope/sentinel）中文名 + 作用说明、UP/DOWN 中文化、线程状态 RunNABLE/WAITING/BLOCKED 中文化并按业务/定时/中间件/JVM 分组、日志器分组与级别中文、定时任务四分桶摊平与 cron 转人话
* [x] 9.4 实例抽屉六个页签重写：运行概览只渲染有值指标并合并「未上报」说明；服务健康显示中文名 + 作用 + 状态；线程快照给统计条与分组折叠；日志调试给调级风险提示与中文级别；定时任务表格化（任务/做什么/什么时候跑/状态）；日志尾部显示行数、报错/警告统计
* [x] 9.5 修 `scheduled-tasks` 解析 bug（后端返回 cron/fixedDelay/fixedRate/custom 四分桶，原按数组判断导致恒「无任务」），审批流程服务 4 个任务已正确展示
* [x] 9.6 修「日志尾部」白屏：后端把日志正文放在 `msg`、`data` 为 null，统一响应体回传整个对象被当 React child；改为 `raw.data || raw.msg` 并加字符串兜底
* [x] 9.7 修暗色主题下的业务表格行：硬编码 `#FFF6F6` / `#FFFBF3` 改为 `bg-danger/[0.055]` / `bg-warning/[0.07]`，`#FAFBFC` 等改 `surface-header`，暗色下不再白底白字
* [x] 9.8 响应式：主内容区 <1024 时实例表与待处理上下堆叠；<640 收起数值列、组号列与时效列，表格包 `overflow-x-auto`，避免窄屏把表格挤成竖排
* [x] 9.9 去掉误导指标：`进程 CPU`（启动至今累计均值，常显 0.0%）不再展示，只留系统 CPU
* [x] 9.10 本地验证：暗色/浅色、1280 与窄屏、六个页签逐屏截图核对，控制台无报错

## 10. 第三轮验收修正（视觉层级、地址脱敏、去掉假指标）

* [x] 10.1 表格表头加强：加 `surface-header` 底色条、`font-medium text-ink-3`，与 13px 常规数据行拉开层级（实例表与业务分组表统一）
* [x] 10.2 服务名改为 14px semibold，行高由 py-2.5 加到 py-3；删除名称下方 `pmhub-xxx-127.0.0.1:port` 实例标识行，内部地址/端口不再对业务用户展示（`instanceKey` 仅保留作 React key 与接口参数）
* [x] 10.3 实例抽屉副标题同步去掉 `host:port`，只保留中文服务名与在线状态
* [x] 10.4 删除未真正采集的指标项（GC 暂停、1 分钟负载、连接池、HTTP 请求数、平均耗时）及「只有部分服务支持」的误导说明；运行概览只保留后端实际返回的 8 项 JVM/系统指标，未接入的能力（Druid 连接池、HTTP 耗时、GC、Windows 负载）不再以占位或话术冒充
* [x] 10.5 业务分组表同步：表头底色/字重与实例表统一，业务名 14px semibold 且不折行，行高 py-3；删除用户视角无意义的 B1–B7 组号列与“七组固定口径”提示，右上角改为“点一行查看明细与处理记录”

## 11. 实例诊断由抽屉改为独立整页

* [x] 11.1 新增路由 `/monitor/instances/:instanceKey` 与 `InstanceDetailPage.jsx`，监控中心点击服务行改为路由跳转，支持浏览器前进/后退与刷新保留
* [x] 11.2 原抽屉六个页签迁移到整页：页头保留返回监控中心、中文服务名、状态与刷新；运行概览改为响应式指标块，健康/线程/日志器在宽屏双列铺开，日志区使用视口高度
* [x] 11.3 窄屏页签横向滚动不折行；定时任务表设置最小宽度与横向滚动，长类名单行截断并提供 title
* [x] 11.4 删除不再使用的 `InstanceDrawer.jsx`；`npm run build` 通过，浏览器验证项目/审批流程实例可直接进入整页并加载真实数据

## 12. 第二期诊断增强（traceId 检索 / 线程池 / 任务历史 / 采样曲线 / 告警邮件）

> 交互前提：服务实例详情使用独立整页 `/monitor/instances/:instanceKey`，不再回到右侧窄抽屉；业务明细抽屉本轮不强制页面化。所有阈值、开关、收件人、静默期走配置，不把开发者口径直接展示给业务用户。

### 12.1 跨服务日志检索（MDC 的第一个闭环）

* [x] 12.1.1 在公共模块提供有界内存日志缓冲 Appender（默认每实例保留最近 2000 条，超出淘汰最旧），记录时间、服务、级别、logger、线程、traceId、消息；不记录堆栈以外的请求体/密码等敏感信息
* [x] 12.1.2 各业务服务暴露只读内部检索能力（公共 Controller 兼容 `/{servicePrefix}/inner/monitor/logs/search`），支持 `traceId`、关键字、最低级别、返回条数；traceId 精确匹配 MDC，关键字匹配消息/logger/traceId
* [x] 12.1.3 monitor 新增 `GET /monitor/logs/search`：可按当前实例或全部在线实例并行检索，单实例失败局部降级，参数校验（关键字长度、limit 上限、实例 key 白名单），不允许任意 host:port
* [x] 12.1.4 前端实例详情将「日志尾部」升级为「日志查询」：保留尾部模式，新增搜索模式；范围支持「当前服务 / 全部服务」，结果按时间倒序并展示服务、时间、级别、traceId、内容；traceId 可复制/再次精确搜索；支持 `?traceId=` 自动检索
* [ ] 12.1.5 业务明细中的失败记录如带 traceId，可跳转实例详情日志查询并自动填入 traceId（无 traceId 时不展示假入口；待业务 DTO 补充 traceId 字段后接入）
* [x] 12.1.6 单测：缓冲淘汰、traceId/关键字/级别过滤、limit 边界、未接入服务的 404/包装 404 识别；monitor 28 个测试全部通过，前端 build 通过；本地重启 monitor/auth/system/project/workflow，浏览器已验证当前服务与全部服务搜索（网关未接入时静默跳过，不展示失败提示）

### 12.2 业务线程池积压与拒绝观测

* [x] 12.2.1 包装现有 `notifyOutboxExecutor`、`projectSyncExecutor`、通用 `threadPoolTaskExecutor`、监控聚合池的拒绝策略，统一累计拒绝次数；保留原 CallerRuns/自定义降级行为，不改变业务拒绝语义；auth 未使用公共包扫描，已在启动类显式导入监控组件
* [x] 12.2.2 暴露线程池指标：bean 名称、中文用途、核心/最大线程、活跃线程、队列积压/容量、已完成任务、拒绝次数、拒绝策略中文名；指标来自 ThreadPoolExecutor 真实值，不伪造；超大线程上限在页面展示为“不设上限”
* [x] 12.2.3 monitor 新增线程池聚合接口（按实例），前端实例详情新增「业务线程池」页签；队列水位 ≥80% 或拒绝次数较上次增长时给出中文风险提示，未接入服务与无注册池分别展示空态说明
* [x] 12.2.4 单测覆盖拒绝计数不改变原策略、指标空值/队列无容量、聚合降级；monitor 34 个测试通过、前端 build 通过；已重启 auth/system/project/workflow/monitor，并浏览器验证审批流程、认证服务和网关降级页

### 12.3 定时任务执行历史

* [x] 12.3.1 project/workflow 新增任务执行记录表（仅数据库 SQL 脚本）：服务、任务类/方法、触发方式、开始/结束时间、耗时、成功/失败、异常摘要、traceId；按开始时间建索引
* [x] 12.3.2 用统一切面/任务包装采集 `@Scheduled` 任务执行结果；采集失败只记录日志，不影响原任务执行。workflow 三个补偿/发送任务保留原错误日志并继续抛出异常，避免顶层 catch 把失败轮次误记为成功
* [x] 12.3.3 各服务提供内部查询接口，monitor 聚合为 `GET /monitor/instances/{key}/job-executions`；前端定时任务表增加「上次执行/耗时/结果」，点行展开最近执行记录，失败记录可带时间或 traceId 跳日志查询
* [x] 12.3.4 历史只保留可配置天数（默认 30 天），提供清理任务或清理 SQL；单测覆盖成功/异常/耗时/traceId 落库与查询参数边界

  验证：SQL 已在本地 `pmhub-project`、`pmhub-workflow` 执行；workflow 重启后真实写入执行记录，内部接口与 monitor 聚合接口均返回 200；monitor 41 个测试通过，前端 build 通过；浏览器已验证 workflow 展开历史、traceId 跳转日志查询、project 无记录空态和周任务 Cron 中文化。当前失败状态覆盖逃出任务方法的异常；服务内部按单条数据自行捕获且不重抛的部分失败，仍需后续显式上报才能标记为部分失败。

### 12.4 浏览器采样趋势（不做服务端时序库）

* [x] 12.4.1 实例详情打开期间每 15 秒采样一次当前 runtime（堆使用率、系统 CPU、活跃线程）与线程池队列水位，仅保存在浏览器内存，最多保留最近 1 小时
* [x] 12.4.2 用轻量 SVG 绘制迷你折线，不引入重型图表依赖；明确提示「仅保留本次打开页面期间，不作为长期历史」
* [x] 12.4.3 阈值段高亮（默认堆 ≥85%、队列水位 ≥80%），鼠标悬停显示时间和数值；页面隐藏时暂停采样，卸载时清理定时器

  验证：monitor 42 个测试通过（含 CPU 0–1 到 0–100 换算），前端 build 通过，`resourceTrend` 纯函数断言通过；本地重启 monitor 后 workflow 系统 CPU 接口按百分比返回。浏览器已验证 workflow 堆/CPU/线程/队列曲线、hover 时间数值与最高队列线程池名称、gateway 无有界队列空态、暗色展示和刷新后无 console error。本地真实指标未达到 85%/80%，阈值红色段由阈值常量、坐标计算和代码审查覆盖；页面隐藏暂停与卸载清理由 `visibilitychange` 和 effect cleanup 实现，自动化浏览器未能模拟真实页签隐藏计时。

### 12.5 阈值告警邮件（只做告警，不做自动处置）

* [x] 12.5.1 告警规则配置化：实例离线、堆使用率 ≥85% 持续 N 次、业务线程池队列水位 ≥80% 或拒绝次数增长、通知发件箱失败积压；阈值、收件人、静默期（默认同类 30 分钟）走配置
* [x] 12.5.2 monitor 定时评估并记录最近告警状态/去重 key；邮件通道复用 workflow 现有通知发件箱与邮件渠道，不硬编码收件人
* [x] 12.5.3 告警邮件使用中文标题和可执行信息：服务、指标、当前值、阈值、时间、建议入口；不暴露内部 host:port 给非技术收件人
* [x] 12.5.4 前端不新增告警规则配置页，仅在监控主页展示告警通道可用/最近评估状态；单测覆盖阈值触发、恢复/静默去重、未配置收件人跳过、通知失败不影响监控聚合

验证：monitor 47 个测试通过（含连续命中、恢复计数重置、拒绝增长、未配置收件人不调用 Feign、发信异常隔离），workflow 编译通过，前端 `npm run build` 通过。本地已重启 workflow 6808 与 monitor 6888；`GET /monitor/alerts/status` 可返回通道、收件人数、静默期、最近评估和最近事件；workflow 内部告警接口对非法邮箱返回失败且不写入 `pmhub_notify_outbox`。当前默认未配置真实收件人/SMTP 授权，因此未验证真实邮件送达；配置 `pmhub.monitor.alert.recipients` 后告警会进入 workflow 既有发件箱，由邮件 Job 发送和重试。workflow 模块当前没有测试 starter，按项目约束未擅自新增测试依赖，入队参数校验通过接口与数据库计数验证。

### 12.6 联调与交付

* [x] 12.6.1 后端相关模块编译、monitor 与受影响服务单测通过；前端 `npm run build` 通过
* [x] 12.6.2 本地重启受影响服务，浏览器逐页验证：跨服务 traceId 搜索、线程池、任务历史、采样曲线、告警状态；截图自检中文/暗色/窄屏/空态/失败态
* [x] 12.6.3 更新 design/spec 与数据库脚本说明；列出风险、假设、配置项和本地验证步骤；不执行线上代码部署

  联调记录：monitor 全量 47 个测试通过，workflow 主代码编译通过，前端生产构建通过，OpenSpec strict 校验通过。workflow 6808、monitor 6888 已使用 `-Dfile.encoding=UTF-8` 重启，网关 6880 登录与 `/monitor/alerts/status` 正常。浏览器已复验监控主页告警状态、6 个实例在线、workflow 实例详情四个诊断页签、线程池中文指标、任务历史展开，以及“查看相关日志”携带 `?traceId=` 自动检索；当前任务无日志输出时展示明确空态，浏览器 console 无 error。暗色、窄屏和采样曲线交互在 12.4 及前期 UI 改造中已验证；本轮未重复调整这些样式。

  交付前复验修正：监控实例“日志查询”页签默认改为 MDC/关键字搜索，不再默认展示原始文件尾部；文件尾部模式仅截取展示末尾 200 行并自动滚动到底部，统计口径限定为当前展示片段，避免打开后停在当天最早启动日志。服务健康中磁盘使用率 ≥85%/≥90% 时分别显示“关注/严重”，不再只依据 Actuator UP 显示绿色“正常”。前端重新构建通过，浏览器复验默认搜索、尾部切换、磁盘状态和 console error 均符合预期。

  数据库与配置：12.3 执行脚本为 `sql/2026-12-15-job-execution-history.sql`；12.5 复用 `pmhub_notify_outbox`，不新增表、不新增 SQL。告警配置项为 `pmhub.monitor.alert.enabled/recipients/silence-minutes/heap-threshold/heap-consecutive-times/queue-threshold/outbox-pending-threshold/outbox-failed-threshold/outbox-oldest-seconds/evaluation-interval-ms/initial-delay-ms/console-base-url`，默认收件人为空。真实邮件送达仍需配置有效收件人，并确认 workflow 既有邮件 SMTP 配置可用；未做线上部署。

  未达到“可直接正式交付”的事项：真实告警邮件未完成端到端送达验证；业务失败明细 traceId 跳转（12.1.5）仍等待业务 DTO 补字段；演示库存在 2026-05 月遗留审批积压等旧数据，正式验收前需清理或与业务确认；文件尾部仍基于 Actuator 读取当天追加日志文件，后续宜改为内存缓冲 tail 或按进程启动时间/Range 读取，当前前端截取仅缓解首屏定位问题。
