# PMHub 监控告警与告警看板 — 分阶段任务清单

> 配套设计：`docs/monitor-alert-design.md`
> 前端参考图：`docs/monitor-alert-board-reference.png`
> 约束：只做服务状态 / 线程池 / JVM 内存 4 条规则；不动审批业务；线上只执行数据库 SQL，代码不部署
> 任务状态：阶段 1–6 已完成联调与验收（2026-12-25）；2 项受约束/未做真实验证的事项保留未勾选，原因见文末验证记录

## 总览

| 阶段 | 内容 | 主要模块 |
|---|---|---|
| 阶段 1 | 数据层与基础配置：`pmhub_monitor` 库、两张表、依赖、实体与 Mapper | `sql/`、pmhub-monitor |
| 阶段 2 | 通知通道策略：`AlertChannel` 接口、邮件通道、企业微信通道、分发器 | pmhub-monitor |
| 阶段 3 | 告警生命周期与规则改造：4 条规则持久化、恢复、处理接口、清理旧链路 | pmhub-monitor、pmhub-workflow |
| 阶段 4 | 看板查询接口：总览统计、历史分页、详情、处理 | pmhub-monitor |
| 阶段 5 | 前端告警看板：总览、历史、详情抽屉、处理、自动刷新 | pmhub-web |
| 阶段 6 | 联调、真实通道验证、浏览器验收与任务清单回填 | 全部 |

---

## 阶段 1：数据层与基础配置

### 1.1 SQL 与数据模型
- [x] 新增 `sql/2026-12-25-monitor-alerts.sql`：创建 `pmhub_monitor` 库（utf8mb4）及 `mon_alert_record`、`mon_alert_notify_record` 两张表，字段、唯一索引、普通索引与设计文档 5.2 / 5.3 一致
- [x] `mon_alert_record` 建 `UNIQUE uk_active_key(active_key)`，活动态写入 `active_key=alert_key`，恢复时置 `NULL`，保证同一 key 只有一条活动告警
- [x] `mon_alert_notify_record` 建 `UNIQUE uk_alert_channel(alert_id, channel_code)`
- [x] 本地执行 SQL 脚本，核对两张表结构、索引、字符集；确认不影响 `pmhub-system` / `pmhub-project` / `pmhub-workflow` 已有库表

### 1.2 monitor 依赖与数据访问
- [x] `pmhub-monitor/pom.xml` 增加 `pmhub-base-datasource`、`spring-boot-starter-mail`
- [x] `PmHubMonitorApplication` 或数据源配置类增加 Mapper 扫描，启动后能加载 `pmhub_monitor` 数据源
- [x] 新增实体 `MonitorAlertRecord`、`MonitorAlertNotifyRecord` 与 MyBatis-Plus Mapper（放在 `alert` 包下，按持久化 / 服务分层）
- [x] 新增查询 Mapper 方法：按 `active_key` 查活动告警、按 `status` 查活动列表、按时间范围/过滤条件分页、按天统计恢复时长、24 小时按服务/级别/2 小时桶统计
- [x] 新增清理任务：每天 03:40 清理超过 `history-retain-days`（默认 30 天）的已恢复记录及关联通知记录；写单测验证只删过期已恢复记录，不删活动告警

### 1.3 配置项
- [x] `MonitorProperties.Alert` 增加：`channels`、`wecom`（`webhook` / `minIntervalMs` / `connectTimeoutMs` / `readTimeoutMs`）、`rejectionQuietMinutes`（默认 5）、`historyRetainDays`（默认 30）、`mailFromName`；`consoleBaseUrl` 默认改为 `http://localhost:8081/monitor/alerts`
- [x] 评估周期默认值从 `60000` 调整为 `30000`
- [x] 输出 monitor 侧 Nacos 配置模板到设计/任务文档或本地配置说明：`spring.datasource`（`pmhub_monitor`）、`spring.mail.*`、`pmhub.monitor.alert.recipients`、`pmhub.monitor.alert.wecom.webhook`、`channels: [EMAIL, WECOM]`；不把真实账号密码/Webhook key 写进仓库文档
- [ ] 清理 Nacos 中已废弃的 `pmhub.alert` 旧块（实施时按用户确认执行，不直接改运行中配置）

### 阶段 1 验收标准
- [x] `pmhub_monitor` 库和两张表创建成功，`SHOW CREATE TABLE` 字段、索引符合设计 5.2 / 5.3
- [x] monitor 可正常启动并连接 `pmhub_monitor`；不配置邮件时启动不报错
- [x] 单测覆盖实体映射、活动 key 唯一约束逻辑、过期清理
- [x] `mvn -o -pl pmhub-monitor -am -DskipTests package` 通过

---

## 阶段 2：通知通道策略实现

### 2.1 策略抽象与分发
- [x] 新增 `AlertChannel` 策略接口：`code()`、`displayName()`、`isConfigured()`、`send(AlertMessage)`
- [x] 新增公共对象：`AlertMessage`（告警 ID/key、级别、服务、对象、指标、当前值、阈值、建议、发生时间、处理入口）、`AlertSendResult`（`SENT / FAILED / SKIPPED`、说明、目标摘要、尝试时间）
- [x] 新增 `AlertChannelRegistry`：注入 `List<AlertChannel>` 按 `code` 映射，并向 `overview.meta.channels` 提供全部渠道元信息
- [x] 新增 `AlertDispatcher`：按配置 `channels` 顺序调用启用渠道；每个渠道独立 try/catch，一个失败不影响其他渠道
- [x] 新增发送记录 upsert：每个 `(alert_id, channel_code)` 维护状态、说明、重试次数、最近尝试/成功时间、下次重试时间

### 2.2 邮件通道 `EmailAlertChannel`
- [x] 使用 `ObjectProvider<JavaMailSender>` 注入；无 `spring.mail.host` 时仍可启动，`isConfigured=false`
- [x] 校验 `spring.mail.username` 和 `recipients`（至少一个合法邮箱）；多个收件人合并在同一封邮件发送
- [x] 主题 `【PmHub监控告警】{服务} - {告警项}`；正文包含级别、服务/对象、指标、当前情况、阈值、发生时间、处理建议、处理入口；不出现旧“实例详情”文案
- [x] 发送异常捕获并返回 `FAILED`，不向调度线程抛出；日志不输出邮箱密码
- [x] 单测：mock `JavaMailSender` 验证收件人、主题、正文；无收件人返回 `SKIPPED`；无 mail sender / 发送抛异常返回 `FAILED`

### 2.3 企业微信通道 `WeComAlertChannel`
- [x] 配置 `pmhub.monitor.alert.wecom.webhook`、超时和最小发送间隔；未配置时 `isConfigured=false` 并返回 `SKIPPED`
- [x] 使用 JDK `HttpClient` POST `markdown` 消息，内容包含标题、级别颜色、服务/对象、当前值/阈值、建议、处理入口
- [x] 判定 HTTP 200 且响应 `errcode == 0` 为成功；HTTP 非 200 / `errcode != 0` / 超时返回 `FAILED` 并带原因
- [x] 简单限速，同一通道两次发送间隔不小于 `min-interval-ms`；日志不打印完整 Webhook
- [x] 单测：用本地 `HttpServer` 模拟成功、HTTP 500、`errcode != 0`、超时；未配置返回 `SKIPPED`；不同渠道互不影响

### 阶段 2 验收标准
- [x] 新增渠道只需新增 `AlertChannel` 实现并加入 `channels` 配置，不改评估服务、Controller；在单测中用第三个假渠道验证可被 `AlertChannelRegistry` 自动发现
- [x] 邮件和企微任意一个失败，另一个仍能发送成功并记录各自状态
- [x] 真实 QQ 邮箱 + 真实企微 Webhook 各发一条测试消息成功（联调阶段配置真实凭证，验证后不在仓库保留凭证）
- [x] `mvn -o -pl pmhub-monitor -am test` 通过

---

## 阶段 3：告警规则与生命周期改造

### 3.1 规则评估与持久化对账
- [x] 重写 `MonitorAlertService`：告警 key 改为按实例/线程池隔离——`instance-offline:{service}:{instanceKey}`（无实例时 `:__service__`）、`heap:{service}:{instanceKey}`、`pool-queue:{service}:{instanceKey}:{beanName}`、`pool-rejection:{service}:{instanceKey}:{beanName}`
- [x] 实现级别派生：离线 `URGENT`；堆 `ATTENTION`；队列 `>=100%` 为 `URGENT`、`80%~99.99%` 为 `ATTENTION`；拒绝增长 `ATTENTION`；首次触发写 `trigger_level`，活动态级别变化只更新 `level`
- [x] 离线连续 2 轮、堆连续 2 轮；队列首轮命中；拒绝首轮建基线、后续增长即触发，5 分钟无新增自动恢复
- [x] 实例不健康时只评估离线规则，并自动恢复该实例的堆/队列/拒绝活动告警；采集异常但无法确认离线时保持活动告警不误恢复
- [x] 实现活动记录对账：新触发插入 `ACTIVE`、已有活动刷新 `last_seen_at/current_value/level`、条件消失置 `RECOVERED` 并算 `duration_seconds`
- [x] 更新 `AlertDispatcher` 调用时机：新告警立即发送；活动告警达到 `silence-minutes` 再提醒；失败通道 5 分钟重试；发送结果写 `mon_alert_notify_record`
- [x] 删除内存 `recentEvents`、`lastSentAt` 等不再需要的告警状态；保留连续次数与拒绝基线内存 Map 并写注释说明重启行为
- [x] 评估周期默认 30 秒；`enabled=false` 时不评估、不建新告警、不发通知
- [x] 单测覆盖：四条规则触发/恢复、连续次数清零、拒绝基线首轮不告警、拒绝 5 分钟静默恢复、队列 80% 与 100% 级别、离线接管时关闭该实例其他告警、活动去重、重启后已有活动告警不重复创建、采集失败不误恢复

### 3.2 处理接口与查询基础
- [x] 新增 `POST /monitor/alerts/{id}/handle`：`UNACKNOWLEDGED → PROCESSING`，记录当前登录人；已 `PROCESSING` 返回他人处理中；已 `RECOVERED` 返回无需处理
- [x] 权限使用 `@RequiresPermissions("monitor:view")`，处理人取自登录态，不接收前端传入用户名
- [x] 单测覆盖：首次处理成功、重复处理失败、已恢复处理失败、ID 不存在失败

### 3.3 清理旧链路
- [x] 删除 monitor：`WorkflowAlertFeign`、`AlertEmailRequest`、旧 `AlertStatusVO`、`AlertEventDTO`、旧 `GET /monitor/alerts/status`、旧告警单测中的对应 mock
- [x] 全局检索确认 `WorkflowAlertFeign` / `enqueueMonitorAlert` / `alert-email` 无其他调用后，删除 workflow：`InnerMonitorController.alertEmail`、`MonitorAlertEmailRequest`、`INotifyOutboxService.enqueueMonitorAlert` 及对应测试
- [x] 确认 workflow 审批通知发件箱、`NotifyOutboxJob`、审批邮件/企微通道代码未改动、审批通知回归正常

### 阶段 3 验收标准
- [x] 停掉 `pmhub-system`：约 2 轮评估（≤60 秒）后 `mon_alert_record` 新增 1 条 `instance-offline` 活动告警，级别 `URGENT`，邮件与企微均收到；该实例原有的堆/队列/拒绝活动告警自动变为 `RECOVERED`
- [x] 重启该服务：下一轮评估后该离线告警自动变 `RECOVERED`，`recovered_at`、`duration_seconds` 有值，`active_key=NULL`
- [x] 模拟队列水位 85% 和 100%：分别创建 `ATTENTION` 和 `URGENT` 活动记录；恢复后自动关闭
- [x] 模拟拒绝次数增长：首轮只建基线，第二轮增长创建 `ATTENTION`，5 分钟无新增自动恢复；再次增长在恢复后生成新记录
- [x] 同一告警持续异常超过 30 分钟：只提醒一次（30 分钟后），不每轮重复发送
- [x] 单测、编译通过；`mvn -o -pl pmhub-monitor,pmhub-modules/pmhub-workflow -am test` 通过

---

## 阶段 4：看板查询接口

### 4.1 接口与 DTO
- [x] 新增 `GET /monitor/alerts/overview`，返回 `generatedAt / meta / active / trend24h / serviceDistribution / heatmap / recovery7d / timeline`，字段与设计 6.1 一致
- [x] 新增 `GET /monitor/alerts/history`，支持 `range` / `startTime` / `endTime` / `level` / `serviceName` / `handleStatus` / `pageNum` / `pageSize`，返回 `{ list, total }`，默认近 7 天、每页 20、上限 100
- [x] 新增 `GET /monitor/alerts/{id}` 返回详情与 `notifications[]`
- [x] `overview.meta.channels` 返回渠道 `enabled / configured / lastStatus / lastMessage / lastAttemptAt`；不返回邮箱密码、Webhook key
- [x] 统计实现：24 小时按 2 小时切 12 桶；服务分布按 `triggered_at` 统计近 24 小时新增并按总数倒序；热力按服务 × 12 桶；恢复 7 天按 `recovered_at` 自然日均分钟（无数据返回 `null` + 0）；活动时间线只取 `ACTIVE`，级别优先 + 触发时间倒序
- [x] 统一使用 `R<T>`，全部接口 `@RequiresPermissions("monitor:view")`；空筛选、非法 range、非法 level、非法 pageSize 做空值与边界校验
- [x] 查询 SQL 走索引：`idx_triggered_at` / `idx_service_triggered` / `idx_recovered_at` / `uk_alert_channel`

### 4.2 单测与接口验证
- [x] 单测：24 小时桶边界（含时间分界点）、跨天/时区、服务分布排序、热力统计、7 天无恢复数据返回 null、历史筛选与分页、详情不存在返回失败、渠道状态不泄露凭证
- [x] 接口冒烟：在 `pmhub_monitor` 插入示例数据后调 overview，校验 `active.total`、`trend24h`、`serviceDistribution`、`heatmap`、`recovery7d`、`timeline` 数值与示例一致
- [x] 清理示例数据（或保留在本地测试库并记录），确认接口不返回示例硬编码数据

### 阶段 4 验收标准
- [x] overview 响应结构与设计 6.1 一致，无活动告警时所有统计字段返回合法空数组/0，不报 500
- [x] history 默认 7 天、筛选各条件单独和组合生效、分页正确
- [x] 详情接口不返回邮箱凭据/Webhook key，仅返回渠道状态和说明
- [x] `mvn -o -pl pmhub-monitor -am test` 通过

---

## 阶段 5：前端告警看板

### 5.1 路由、导航与 API
- [x] 新增 `src/api/monitorAlert.js`：封装 overview、history、detail、handle 请求，统一走现有 `http`，不在组件内直接 fetch
- [x] 新增路由 `/monitor/alerts`（懒加载 `AlertBoardPage`）；`layout/nav.js` 的监控中心下新增“告警看板”子模块，`perm: 'monitor:view'`；`resolveRoute` 补充 `/monitor/alerts` 高亮
- [x] 现有 `/monitor` 与 `/monitor/services/:serviceName` 路由、导航保持正常

### 5.2 总览页签
- [x] 页面头部：面包屑、标题“告警看板”、副标题、自动刷新开关（默认开，每 30 秒）、更新于时间、刷新按钮、`告警总览` badge 与 `历史告警` 页签、动态通知通道状态行
- [x] 「近 24 小时告警态势」组件：双系列面积折线（紧急/关注），图例总数、当前活动标注、空态
- [x] 「当前活动告警」组件：环形图（活动总数、紧急/关注）+ 处理状态（未确认/处理中）横条
- [x] 「各服务告警分布」组件：按服务横向堆叠条、排序、底部总数与“按服务汇总”
- [x] 「服务告警热力」组件：服务 × 2 小时网格，图例 0/1/2/3+，空态
- [x] 「近 7 天恢复时长」组件：日均恢复分钟折线、今日已恢复数、无数据空态（不画假 0）
- [x] 「活动告警时间线」组件：自适应时间轴、每条告警持续横条、未确认/处理中状态和“处理→/查看→”，点击整行打开详情抽屉；无活动告警显示空态
- [x] 30 秒自动刷新：页面隐藏暂停、可见恢复立即刷新、上次请求未返回不重复请求、关闭开关停止轮询、切换页签不串请求
- [x] 加载骨架屏、刷新失败保留上次数据 + 错误条与重试；无 Console 报错

### 5.3 历史告警与详情抽屉
- [x] 历史筛选：时间范围（24h/7d/30d/自定义）、级别、服务、处理状态、重置；变更筛选自动查第一页；表格列与设计 7.2 一致；分页 20 条
- [x] 历史空态、加载、错误处理；操作列未确认且活动时显示“处理”，其他显示“查看”
- [x] 详情抽屉：基础信息、处理信息、各渠道通知记录、处理按钮（仅活动未确认）、进入服务详情链接；已恢复不显示处理
- [x] 点击“处理”：loading 防重复、成功 toast“已开始处理”并刷新总览和历史、详情更新；失败展示后端原因并刷新
- [x] 时间/时长格式化统一：`YYYY-MM-DD HH:mm:ss`、持续时长分钟/秒；不展示内部字段名、密钥、原始枚举英文

### 5.4 视觉与构建
- [x] 视觉按 `docs/monitor-alert-board-reference.png` 的信息布局与图表形态实现，使用项目现有 `pm-card` / CSS 变量 / 语义色，不照搬图中配色，不加侧边彩条、渐变装饰；与现有监控中心页面风格一致
- [x] 1440px 基准下三行布局对齐无错位；<1200px 合理折行/横向滚动，无卡片溢出错位
- [x] `cd pmhub-web && npm run build` 通过

### 阶段 5 验收标准
- [x] 页面 `/monitor/alerts` 可打开，两个页签可切换，导航高亮正确，旧监控页面不受影响
- [x] 总览 6 个图形/时间线模块均由接口真实数据渲染，无硬编码示例数据；空数据时布局完整不空白错乱
- [x] 自动刷新 30 秒可见更新；关闭开关后不再请求；刷新失败有错误提示且保留上次数据
- [x] 历史筛选、分页、详情抽屉、处理操作均真实调用后端接口并反映结果，失败有提示
- [x] `npm run build` 通过，浏览器控制台无错误

---

## 阶段 6：联调、真实通道验证与交付

### 6.1 真实通道与规则联调
- [x] 配置 monitor 的 `pmhub_monitor` 数据源、`spring.mail.*`、收件邮箱、企微 Webhook 与 `channels: [EMAIL, WECOM]`；确认邮件 + 企微通道 `meta.channels` 均为 `enabled=true`、`configured=true`
- [x] 停掉 `pmhub-system` 服务：等待 2 轮评估（≤60 秒），确认创建离线告警、活动总览 +1，邮箱和企微均收到通知；验证通知内容无实例/旧页面错误文案
- [x] 点击“处理”：确认 `unacknowledged` 变 `processing`，处理人显示当前登录人；另一账号（或重复点击）处理提示已被处理中
- [x] 重启 `pmhub-system`：下一轮评估后告警自动恢复，活动总览 -1、历史多为已恢复记录、7 天恢复时长与今日已恢复数增加
- [x] 用单元测试 / 临时测试数据验证：堆 ≥85% 连续 2 轮、队列 85% 关注 / 100% 紧急、拒绝增长 5 分钟自动恢复、30 分钟提醒、失败 5 分钟重试、单通道失败不影响另一通道
- [ ] 验证异常：禁用企微配置或临时填错 Webhook，确认邮件仍成功、企微状态为 FAILED 且消息明确；恢复配置后下一轮重试成功
- [x] 确认审批通知功能回归正常（审批流触发通知仍按原发件箱发送）

### 6.2 浏览器真实用户路径验证
- [x] 使用桌面浏览器（1440×900 以上）登录，进入监控中心 → 告警看板，检查总览布局、图表数字可读、时间线、状态行、自动刷新
- [x] 切换历史告警，验证筛选（24h/7d/30d/自定义、级别、服务、处理状态）、分页、打开详情抽屉、点击处理、toast 和刷新
- [x] 观察活动告警实时变化：触发/处理后/恢复后总览与历史同步变化
- [x] 截图保存验收截图到 `docs/`（至少总览空态/活动态、历史列表、详情抽屉/处理各一张），检查页面是否有无意义技术信息、报错或布局空白
- [x] 验证过程中发现的问题先修复并重新验证

### 6.3 编译、测试与收尾
- [x] `mvn -o -pl pmhub-monitor,pmhub-modules/pmhub-workflow -am test` 通过
- [x] `mvn -o -pl pmhub-monitor,pmhub-modules/pmhub-workflow -am -DskipTests package` 通过
- [x] `cd pmhub-web && npm run build` 通过
- [x] 全局检索旧告警链路无残留引用：`WorkflowAlertFeign`、`AlertEmailRequest`、`MonitorAlertEmailRequest`、`enqueueMonitorAlert`、`/workflow/inner/monitor/alert-email`、`/monitor/alerts/status`
- [x] 核对 SQL 脚本可重复执行/幂等（`CREATE DATABASE IF NOT EXISTS`、`CREATE TABLE IF NOT EXISTS`），不修改其他库表
- [x] 更新本任务清单勾选状态与验证记录（含实际命令、测试数量、验证时间、遗留项）
- [x] 确认没有改动与本需求无关的文件，文档/脚本与实现一致

### 阶段 6 验收标准
- [x] 真实触发一次离线告警并恢复：邮箱、企微、看板总览、活动时间线、历史、7 天恢复时长全部一致
- [x] 一条处理中的告警显示处理人并可从总览和历史查看；已恢复告警不可再处理
- [x] 桌面浏览器无控制台错误、无接口失败导致空白；空态/错误态/加载态正常
- [x] 所有单测、打包、前端构建通过；旧 workflow 告警链路清理完成且审批通知不受影响
- [x] 任务清单全部勾选或对未完成项写明原因与后续计划

---

## 验证记录（2026-12-25）

### 命令与结果

- 后端测试：`mvn -o -pl pmhub-monitor,pmhub-modules/pmhub-workflow -am test` → `BUILD SUCCESS`，workflow 163 项、monitor 78 项，0 failures / 0 errors。monitor 告警相关用例：`MonitorAlertServiceTest` 12 项、`MonitorAlertQueryServiceTest` 10 项、`MonitorAlertCleanupServiceTest` 2 项、`AlertDispatcherTest` 5 项、`EmailAlertChannelTest` 5 项、`WeComAlertChannelTest` 5 项。
- 后端打包：`mvn -o -q -pl pmhub-monitor,pmhub-modules/pmhub-workflow -am -DskipTests package` → exit 0。
- 前端构建：`cd pmhub-web && npm run build` → 成功（产物 `AlertBoardPage-BlcyLxkI.js` 等）。
- SQL 幂等：`mysql -uroot ... -e "source C:/pmhub/sql/2026-12-25-monitor-alerts.sql"` 重复执行 exit 0；`pmhub_monitor` 两张表、`uk_active_key`、`uk_alert_channel` 索引正常，不影响其他业务库表。

### 真实链路与浏览器验收

- 真实离线告警：12:10 手动停止 `pmhub-system`，连续 2 轮评估后生成 `mon_alert_record id=1`（`instance-offline:pmhub-system:__service__`、`URGENT`、`ACTIVE`）；12:10:38 邮件与企业微信均真实发送成功（`mon_alert_notify_record` 两条 `SENT`）。
- 认领处理：通过浏览器时间线“处理 →”打开详情抽屉，点击抽屉底部“处理”，toast“已开始处理”，状态变为处理中、处理人周滔并真实落库；再次调用 handle 接口返回“该告警已由 周滔 处理中，无需重复处理”。
- 自动恢复：12:22:29 服务重新注册后自动恢复：`status=RECOVERED`、`handle_status=RECOVERED`、`active_key=NULL`、`recovered_at=2026-12-25 12:22:29`、`duration_seconds=712`，处理人周滔保留；overview `active=0`、`timeline=0`、`recovery7d.todayRecovered=1`；历史行显示已恢复且只可“查看”，详情抽屉不再出现处理按钮。
- 浏览器（Edge CDP，1440×1100，真实登录 `admin`）验证通过：空态/活动态/处理中/已恢复总览、历史筛选（24h/7d/自定义日期校验/级别/服务/处理状态/重置）、分页、详情抽屉、行内处理、抽屉内处理、自动刷新 30 秒开启更新时间变化、关闭后 32 秒不变、强制刷新失败保留旧数据并展示错误条且不弹全局网络 toast、重试恢复。正常路径控制台无 error，无接口失败。
- 验收截图：`docs/monitor-alert-board-empty.png`、`docs/monitor-alert-history-empty.png`、`docs/monitor-alert-board-active.png`、`docs/monitor-alert-detail.png`、`docs/monitor-alert-processed.png`、`docs/monitor-alert-history-active.png`、`docs/monitor-alert-board-processing.png`、`docs/monitor-alert-board-recovered.png`、`docs/monitor-alert-history-recovered.png`、`docs/monitor-alert-detail-recovered.png`。
- 联调中修复并复测的问题：① overview 时间线缺少 `status` 导致未确认告警无法显示“处理 →”；② 恢复用 `updateById` 忽略 null，`active_key` 未真正置空，会导致下次同 key 告警无法插入，已改为专用 `markRecovered` SQL 并补单测；③ 热力图“现在”列头换行、短时间跨度时间轴刻度重复、历史表格列宽导致通知列被 sticky 操作列遮挡、已恢复详情标签重复、`http` 静默请求仍弹网络 toast。以上均已修复并重新构建/浏览器复测。
- 本地测试数据：`pmhub_monitor.mon_alert_record id=1` 为本次联调产生的已恢复记录，保留在本地测试库；真实外发仅本次告警触发的一封邮件与一条企微消息。
- 约束说明：按要求未执行任何线上部署，也未直接修改运行中的 Nacos 配置。

### 未勾选项说明

1. **清理 Nacos 中已废弃的 `pmhub.alert` 旧块**：项目规则禁止直接修改运行中 Nacos 配置；代码已不读取该旧块，交由部署流程在发布窗口清理。上线前建议按设计文档 §3.4 将 `pmhub.monitor.alert` 与 `pmhub_monitor` 数据源配置写入 Nacos，再删除旧 `pmhub.alert`。
2. **禁用/填错企微 Webhook 的真实失败验证**：未在共享测试邮箱和企微群上注入无效 Webhook，避免产生真实失败重试噪音；单通道隔离与 5 分钟重试已由 `AlertDispatcherTest`（“一个渠道抛异常不影响其他渠道，失败记录写入 5 分钟后重试”“失败记录到达重试时间才重发”）和 `WeComAlertChannelTest`（HTTP 非 200 / errcode 非 0 返回失败）覆盖，建议预发环境上线前用无效 Webhook 实测一次。
