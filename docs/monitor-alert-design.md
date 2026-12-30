# PMHub 监控告警与告警看板设计方案

* 日期：2026-12-25
* 适用范围：`pmhub-monitor`、`pmhub-web`、`pmhub-workflow`（仅清理旧告警链路）、`sql/`
* 状态：已实现，2026-12-25 完成阶段 1–6 联调与验收（详见 `docs/monitor-alert-tasklist.md`）
* 前端参考图：`docs/monitor-alert-board-reference.png`
* 约束：只做服务状态、业务线程池、JVM 内存三类共 4 条规则；不动审批业务；线上只执行数据库 SQL，代码改动不部署

---

## 1. 背景与目标

### 1.1 现状

1. 后端只有 `MonitorAlertService` 一个定时评估器，四类规则状态全部在内存：连续命中次数、拒绝增长基线、静默时间、最近 20 条事件，monitor 重启即丢失。
2. 告警邮件经 `WorkflowAlertFeign` 调 workflow 的 `/workflow/inner/monitor/alert-email`，进入审批通知发件箱，由 workflow 每 30 秒轮询的 `NotifyOutboxJob` 发送。审批服务本身也在被监控，审批服务挂了告警无法发出；且发件箱是审批通知语义，不满足告警实时诉求。
3. 只支持邮件，且 `recipients` 当前为空；没有企业微信告警通道。
4. 前端没有告警看板，也没有调用告警接口；告警没有活动态、恢复态、处理认领和历史记录，无法画出趋势、分布、热力、恢复时长和活动时间线。

### 1.2 目标

1. **实时双通道**：monitor 自己直接发送告警，不依赖 workflow；首期同时实现邮件和企业微信，发送层使用策略接口，后续新增渠道不改评估与调用代码。
2. **告警有生命周期**：一条告警从触发、持续、认领处理到自动恢复都有持久化记录，支持查询历史、统计 24 小时趋势和服务分布、7 天恢复时长。
3. **前端告警看板**：按参考图布局实现独立页面 `/monitor/alerts`，包含“告警总览 / 历史告警”两个页签、30 秒自动刷新、活动告警时间线、处理与详情查看。
4. **规则口径统一**：固定 4 条规则，阈值与静默期由 Nacos 配置；触发、去重、恢复、通知结果都可解释。

### 1.3 非目标

* 不做规则配置页面，4 条规则和阈值仍由 `pmhub.monitor.alert` 配置控制。
* 不做 Prometheus / 时序库 / MQ，不采集业务异常指标。
* 不做“恢复通知”和人工关闭告警，恢复由评估结果自动判定。
* 不做通用告警中心、短信、钉钉等其他渠道；本次只交付邮件、企业微信两个策略实现。
* 不支持多 monitor 实例并发评估的分布式锁（当前单实例部署假设）。

---

## 2. 总体架构

```
MonitorAlertScheduler（30 秒）
        │
        ▼
MonitorAlertService（4 条规则评估、连续次数、活动态判定）
        │  读写
        ▼
pmhub_monitor 库
  mon_alert_record          告警活动态与历史记录
  mon_alert_notify_record   每条告警每个通道最近一次发送状态
        │  新告警 / 持续提醒 / 失败重试
        ▼
AlertDispatcher（按配置 channels 遍历策略）
   ├── EmailAlertChannel  → JavaMailSender（直接 SMTP）
   └── WeComAlertChannel  → 企业微信群机器人 Webhook
        │
        ▼
MonitorAlertController（overview / history / detail / handle）
        │
        ▼
前端 /monitor/alerts 告警看板
```

### 2.1 关键架构决策

| 决策 | 结论 | 原因 |
|---|---|---|
| 告警发送归属 | monitor 自己发 | 告警不能依赖被监控的审批服务；审批发件箱 30 秒轮询不满足实时 |
| 渠道扩展方式 | monitor 内 `AlertChannel` 策略接口 | 加渠道只新增实现类和配置，不改评估与 Controller |
| 告警存储 | monitor 新增独立库 `pmhub_monitor`，两张表 | 历史、趋势、处理认领必须有持久化；放 workflow/project 库会造成服务边界混乱 |
| 数据源依赖 | monitor 引入 `pmhub-base-datasource` | 复用项目已有 MyBatis-Plus / Druid 配置，不自己造数据访问层 |
| 邮件依赖 | monitor 引入 `spring-boot-starter-mail` | 直接通过企业 QQ 邮箱 SMTP 发信，复用现有发件账号 |
| 企业微信发送 | JDK 自带 `HttpClient` | 不新增第三方 HTTP 依赖 |
| 前端图表 | 延续现有自绘 SVG / CSS，不引图表库 | 和监控中心现有页面风格一致，控制依赖 |
| 规则状态 | 告警记录落库；连续次数、拒绝基线保留内存 | 连续次数重启丢失只会延迟 1～2 轮重新触发，不值得为它加状态表 |

### 2.2 服务边界

* `pmhub-monitor`：唯一告警评估、存储、通道发送、看板接口提供方。
* `pmhub-web`：只调 monitor 告警接口，不直接拼统计。
* `pmhub-workflow`：监控告警链路全部移除；审批通知发件箱、企业微信通知和邮件通道保持原样，只服务审批业务。

---

## 3. 告警规则设计

### 3.1 固定四条规则

评估周期默认 **30 秒**（`evaluation-interval-ms: 30000`），启动后 20 秒首轮。只检查白名单 6 个服务：`pmhub-gateway`、`pmhub-auth`、`pmhub-system`、`pmhub-project`、`pmhub-workflow`、`pmhub-monitor`。

| 规则编码 | 告警项 | 级别 | 告警 key（按实例/线程池隔离） | 触发条件 | 连续 / 持续要求 | 恢复条件 |
|---|---|---|---|---|---|---|
| `instance-offline` | 实例离线或健康检查失败 | `URGENT` 紧急 | `instance-offline:{serviceName}:{instanceKey}`；服务无任何实例时用 `instance-offline:{serviceName}:__service__` | 服务无实例，或该实例采集不到运行态 / 健康状态不是 `UP` | 连续 **2 轮**命中才创建告警；已有活动告警期间条件仍为真则保持，不重复创建 | 实例恢复 `UP` / 服务重新注册（同时连续计数清零，后续重新累计） |
| `heap-high` | 堆内存使用率过高 | `ATTENTION` 关注 | `heap:{serviceName}:{instanceKey}` | 实例健康 `UP`，且 `heapUsedBytes / heapMaxBytes ≥ 85%` | 连续 **2 轮**命中；已有活动告警条件仍为真则保持 | 使用率低于阈值，或实例不再健康 |
| `pool-queue-high` | 线程池队列水位过高 | 达到 **100%** 时 `URGENT` 紧急；`80% ~ 100%` 为 `ATTENTION` 关注 | `pool-queue:{serviceName}:{instanceKey}:{beanName}` | 实例健康 `UP`，线程池 `queueUsagePercent != null` 且 `≥ 80%`（仅统计有界队列） | **首轮达到即触发**；已有活动告警期间水位仍 `≥ 80%` 保持，水位从紧急降到关注时更新级别和当前值 | 水位低于 `80%`，或实例不再健康 |
| `pool-rejection-growth` | 线程池拒绝次数增长 | `ATTENTION` 关注 | `pool-rejection:{serviceName}:{instanceKey}:{beanName}` | 实例健康 `UP`，本轮 `rejectionCount >` 上一轮基线 | 首轮只建基线不告警；之后**一涨就触发**；已有活动告警期间再次增长刷新当前值和时间 | 最近一次增长后连续 **5 分钟**（`rejection-quiet-minutes`）没有新增拒绝，或实例不再健康 |

### 3.2 口径细节

1. **离线只报离线**：实例不健康时，不再评估该实例的堆内存、队列和拒绝规则；该实例已有活动状态的其他告警自动恢复，恢复原因写明“实例不可用，改由离线告警接管”。
2. **健康检查 / 线程池接口采集失败**：本轮跳过对应评估，**不自动恢复**已有活动告警，避免瞬时采集失败造成“恢复又触发”的假象；只有实例确认离线或正常快照中对象消失才恢复。
3. **多实例**：离线、堆内存、队列、拒绝全部按 `serviceName + instanceKey + beanName` 独立建告警，互不覆盖基线；`serviceLabel` 存服务中文名，`targetName` 存告警对象（实例标签或线程池业务名（beanName）），页面和通知中组合展示为“服务中文名 · 对象”。
4. **同一 key 只允许一条活动告警**：`mon_alert_record.active_key` 在活动态等于 `alert_key`，恢复时置 `NULL`；数据库唯一索引兜底。恢复后再次命中生成新的一条历史记录。
5. **级别变化**：队列水位从 80%～99% 涨到 100% 时，同一条活动告警当前级别 `level` 由关注升为紧急；回落到 80%～99% 再降回关注。首次触发级别记录在 `trigger_level`，看板 24 小时趋势、服务分布和热力按 `trigger_level` 统计，不因后续级别变化重写历史；活动告警和时间线按当前 `level` 展示。
6. **拒绝增长告警的“持续时长”**：以首次触发为开始，5 分钟无新增拒绝为恢复；期间再次增长保持同一条记录，不刷屏。
7. **前端不判定规则和级别**：级别、状态、持续时长、通知结果都由后端返回。

### 3.3 配置项（`pmhub.monitor.alert`）

| 配置项 | 默认值 | 说明 |
|---|---|---|
| `enabled` | `true` | 总开关；关闭后不评估、不发送 |
| `evaluation-interval-ms` | `30000` | 评估周期毫秒 |
| `initial-delay-ms` | `20000` | 启动后首轮延迟 |
| `channels` | `[EMAIL, WECOM]` | 启用的通知通道编码，按顺序发送 |
| `recipients` | `[]` | 邮件收件人列表；为空时邮件通道视为未配置 |
| `wecom.webhook` | 空 | 告警群机器人 Webhook；留空时企业微信通道视为未配置 |
| `wecom.min-interval-ms` | `3000` | 企微机器人最小发送间隔，避免 20 条/分钟限流 |
| `wecom.connect-timeout-ms` | `3000` | 企微 HTTP 连接超时 |
| `wecom.read-timeout-ms` | `5000` | 企微 HTTP 读取超时 |
| `silence-minutes` | `30` | 同一活动告警仍异常时的重复提醒间隔 |
| `heap-threshold` | `85` | 堆使用率阈值（%） |
| `heap-consecutive-times` | `2` | 堆使用率连续命中次数 |
| `queue-threshold` | `80` | 队列水位阈值（%） |
| `rejection-quiet-minutes` | `5` | 拒绝增长告警无新增后的自动恢复等待 |
| `history-retain-days` | `30` | 已恢复告警历史保留天数，超期定时清理 |
| `console-base-url` | `http://localhost:8081/monitor/alerts` | 通知正文中的处理入口 |
| `mail-from-name` | `PmHub监控` | 告警邮件发件人显示名，实际发件地址仍用 `spring.mail.username` |

其他配置：

* `spring.mail.*`：复用现有 QQ 邮箱发件账号，必须配 `host`、`port`、`username`、`password` 及三个 SMTP 超时。
* `spring.datasource`：按 `pmhub-base-datasource` 现有格式新增 `pmhub_monitor` 数据源。
* Nacos 里遗留的旧 `pmhub.alert`（Prometheus 规则那套）不再被代码使用，实施时清理，避免配置误导。

### 3.4 monitor 侧 Nacos 配置模板（示例，占位符需替换）

```yaml
spring:
  datasource:
    druid:
      master:
        url: jdbc:mysql://127.0.0.1:3306/pmhub_monitor?useUnicode=true&characterEncoding=utf8&zeroDateTimeBehavior=convertToNull&useSSL=true&serverTimezone=GMT%2B8
        username: <db-user>
        password: <db-password>
      slave:
        enabled: false
  mail:
    host: smtp.qq.com
    port: 465
    username: <sender@qq.com>
    password: <smtp-auth-code>
    default-encoding: UTF-8
    properties:
      mail:
        smtp:
          auth: true
          ssl:
            enable: true
          timeout: 10000
          connectiontimeout: 10000
          writetimeout: 10000

pmhub:
  monitor:
    alert:
      enabled: true
      evaluation-interval-ms: 30000
      initial-delay-ms: 20000
      channels: [EMAIL, WECOM]
      recipients:
        - <recipient@example.com>
      wecom:
        webhook: <wecom-webhook-url>
        min-interval-ms: 3000
        connect-timeout-ms: 3000
        read-timeout-ms: 5000
```

注意：真实邮箱授权码和企微 Webhook key 只能配置在部署环境的 Nacos 或启动参数中，不写入仓库文档与脚本；启动进程时需保证 `SPRING_DATASOURCE_DRUID_VALIDATIONQUERY='SELECT 1 FROM DUAL'`（或写入配置）避免校验 SQL 被空格拆分。

---

## 4. 通知通道策略设计

### 4.1 策略接口

放在 `com.laigeoffer.pmhub.monitor.alert.channel` 包：

```java
public interface AlertChannel {
    /** 渠道编码：EMAIL / WECOM，后续新增渠道按大写下划线命名。 */
    String code();

    /** 渠道中文名，用于前端状态展示和通知记录。 */
    String displayName();

    /** 当前配置是否完整可用（有收件人 / 有 Webhook 等）。 */
    boolean isConfigured();

    /** 发送一条告警，返回结果对象；渠道内部不抛到调度线程。 */
    AlertSendResult send(AlertMessage message);
}
```

公共消息对象 `AlertMessage` 包含：`alertId`、`alertKey`、`level`、`levelLabel`、`serviceLabel`、`targetName`、`metricName`、`currentValue`、`thresholdValue`、`advice`、`occurredAt`、`consoleUrl`。各渠道自己决定如何排版，不再把纯文本正文硬塞给所有渠道。

`AlertSendResult` 包含：`status`（`SENT / FAILED / SKIPPED`）、`message`、`targetSummary`、`attemptedAt`。

### 4.2 邮件通道 `EmailAlertChannel`

* 依赖 `ObjectProvider<JavaMailSender>`；没配 `spring.mail.host` 时渠道仍注册但 `isConfigured=false`，monitor 正常启动。
* `isConfigured()`：`JavaMailSender` 可用、`spring.mail.username` 非空、`recipients` 有至少一个非空邮箱。
* 收件人：`pmhub.monitor.alert.recipients`，发送前全部做格式校验；多个收件人放在同一封邮件里发送，避免部分成功部分失败。
* 邮件主题：`【PmHub监控告警】{服务} - {告警项}`。
* 正文：继承现有告警文案字段并改成当前有效入口：级别、服务/对象、告警指标、当前情况、告警阈值、发生时间、处理建议、处理入口 `console-base-url`；不出现已删除的“实例详情”字样。
* 失败：捕获异常，返回 `FAILED` 和可读原因；不打日志泄露邮箱密码。

### 4.3 企业微信通道 `WeComAlertChannel`

* 复用现有企业微信群机器人方式：向 `pmhub.monitor.alert.wecom.webhook` POST markdown。
* 请求体 `{"msgtype":"markdown","markdown":{"content":"..."}}`。
* markdown 内容：标题、级别（紧急用 warning 红/橙、关注用 comment 灰）、服务与对象、当前值与阈值、发生时间、处理建议、处理入口链接，正文控制在 1000 字以内。
* 成功判定：HTTP 200 **且** 响应 JSON `errcode == 0`；HTTP 非 200、`errcode != 0`、超时都返回 `FAILED`，消息带上 HTTP 状态或 `errcode/errmsg`（截断 200 字）。
* 简单限速：同通道发送间隔不小于 `wecom.min-interval-ms`，复用 workflow 的锁内等待思路；日志不打印完整 webhook（key 等同密码）。
* `isConfigured()`：`webhook` 非空且以 `http` 开头；未配置时返回 `SKIPPED` 并写明“企业微信 Webhook 未配置”。

### 4.4 分发与可扩展性

* `AlertChannelRegistry`：构造注入 `List<AlertChannel>`，按 `code()` 转成 Map；同时提供全部渠道元信息给 `overview.meta.channels`。
* `AlertDispatcher`：
  * 读取配置 `channels`，只遍历启用编码；每个渠道独立 try/catch，一个渠道失败不影响另一个渠道。
  * 每次发送结果 upsert 到 `mon_alert_notify_record`，按 `(alert_id, channel_code)` 唯一。
  * 新告警立即发送；活动告警同一通道上次成功发送超过 `silence-minutes` 时再次发送提醒；失败通道按 5 分钟间隔重试，直到发送成功或告警恢复。
* 扩展新渠道（如钉钉、短信）：实现 `AlertChannel` 并加 `@Component` → 在 `channels` 配置里加编码 → `overview.meta.channels` 自动带出，前端顶部状态根据 `meta` 动态展示，不改评估、Controller 和页面结构。

### 4.5 通知记录与静默策略

| 场景 | 行为 |
|---|---|
| 新告警创建 | 立即向所有启用且已配置的渠道发送 |
| 活动告警仍异常 | 同一渠道距上次成功发送 ≥ `silence-minutes` 再发提醒（默认 30 分钟） |
| 渠道发送失败 | 写入 `FAILED`、`retry_count+1`、`next_retry_at = now + 5 分钟`；告警仍活动且到达时间则重试 |
| 渠道发送成功 | 写入 `SENT`、`sent_at=now`、清空 `next_retry_at` |
| 渠道未配置 | 写 `SKIPPED`，不计失败重试；配置补齐后下一轮评估立即发送 |
| 告警自动恢复 | 停止该告警所有后续提醒和重试，历史保留最后一次通知状态 |
| `enabled=false` | 不评估、不创建新告警、不发通知；已有活动告警保留原状，恢复后正常关闭 |

---

## 5. 数据模型

### 5.1 存储位置

新增数据库 `pmhub_monitor`（utf8mb4），只放监控告警两张表。monitor 引入 `pmhub-base-datasource`，使用项目统一的 MyBatis-Plus + Druid 配置。SQL 脚本：`sql/2026-12-25-monitor-alerts.sql`。

不把告警表放 `pmhub_workflow`：告警发送已经从 workflow 解耦，存储也不能反向依赖审批库。

### 5.2 `mon_alert_record` 告警记录

一条记录代表一次从触发到恢复的告警生命周期；活动告警和已恢复历史用同一张表。

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | bigint PK 自增 | 告警 ID |
| `alert_key` | varchar(191) | 规则 + 服务/实例/线程池唯一键 |
| `active_key` | varchar(191) NULL | 活动态去重键：活动时等于 `alert_key`，恢复时置 NULL；唯一索引 |
| `level` | varchar(16) | 当前级别：`URGENT` 紧急 / `ATTENTION` 关注（队列水位变化时可升降） |
| `trigger_level` | varchar(16) | 首次触发级别，用于 24 小时趋势/分布/热力统计，不随后续级别变化 |
| `source_type` | varchar(32) | `SERVICE` / `HEAP` / `THREAD_POOL` |
| `metric_code` | varchar(64) | 规则编码，如 `pool-queue-high` |
| `metric_name` | varchar(64) | 告警项中文名，如“队列水位过高” |
| `service_name` | varchar(64) | 服务名 |
| `service_label` | varchar(64) | 服务中文名 |
| `instance_key` | varchar(128) NULL | 实例定位键；服务级离线可为空 |
| `pool_bean_name` | varchar(128) NULL | 线程池 Bean 名 |
| `pool_business_name` | varchar(128) NULL | 线程池业务名 |
| `target_name` | varchar(191) | 告警对象：线程池业务名（beanName）/ 实例标签 / “服务未注册” |
| `current_value` | varchar(255) | 当前值文案，如“100%（50 / 50）” |
| `threshold_value` | varchar(255) | 阈值文案，如“80%” |
| `message` | varchar(500) | 告警说明 |
| `advice` | varchar(500) | 处理建议 |
| `status` | varchar(16) | `ACTIVE` 活动 / `RECOVERED` 已恢复 |
| `handle_status` | varchar(16) | `UNACKNOWLEDGED` 未确认 / `PROCESSING` 处理中 / `RECOVERED` 已恢复 |
| `handler_id` | bigint NULL | 处理人用户 ID |
| `handler_name` | varchar(64) NULL | 处理人姓名 |
| `handled_at` | datetime(3) NULL | 点击处理时间 |
| `triggered_at` | datetime(3) | 首次触发时间 |
| `last_seen_at` | datetime(3) | 最近一次条件命中时间（拒绝增长只在实际增长时更新） |
| `recovered_at` | datetime(3) NULL | 自动恢复时间 |
| `duration_seconds` | bigint NULL | 持续秒数：`recovered_at - triggered_at` |
| `created_at` / `updated_at` | datetime(3) | 创建 / 更新 |

索引：`UNIQUE uk_active_key(active_key)`、`idx_status_triggered(status, triggered_at)`、`idx_triggered_at(triggered_at)`、`idx_service_triggered(service_name, triggered_at)`、`idx_recovered_at(recovered_at)`。

说明：恢复时 `status=RECOVERED`、`handle_status=RECOVERED`、`active_key=NULL`、`recovered_at/updated_at` 写入；`handler_id/handler_name/handled_at` 保留已认领记录，便于历史查看。

### 5.3 `mon_alert_notify_record` 告警渠道发送记录

每条告警每个通道只保留一条最新状态，提醒和重试在原行更新，不无限增长。

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | bigint PK 自增 | 主键 |
| `alert_id` | bigint | 关联 `mon_alert_record.id` |
| `channel_code` | varchar(32) | `EMAIL` / `WECOM` |
| `channel_name` | varchar(64) | 渠道中文名 |
| `status` | varchar(16) | `SENT` / `FAILED` / `SKIPPED` |
| `target_summary` | varchar(255) | 目标摘要（收件人数或群机器人，不存密钥） |
| `message` | varchar(500) | 发送说明 / 失败原因 |
| `retry_count` | int | 连续失败次数 |
| `last_attempt_at` | datetime(3) | 最近一次尝试时间 |
| `sent_at` | datetime(3) NULL | 最近一次成功时间 |
| `next_retry_at` | datetime(3) NULL | 下次失败重试时间 |
| `created_at` / `updated_at` | datetime(3) | 创建 / 更新 |

索引：`UNIQUE uk_alert_channel(alert_id, channel_code)`、`idx_next_retry(next_retry_at)`。

### 5.4 示例场景（同一业务串起来）

场景：2026-12-25 10:42，系统管理服务的 `taskCenterExecutor`（任务中心聚合）有界队列 50/50 满，水位 100%，超过 80%；10:45 管理员点击处理；10:50 队列回落到 40/50，下一轮评估恢复。同时邮件、企业微信两条通道都开启。

`mon_alert_record` 示例：

| id | alert_key | active_key | level | trigger_level | metric_code | service_label | target_name | current_value | threshold_value | status | handle_status | handler_name | triggered_at | last_seen_at | recovered_at | duration_seconds |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 101 | `pool-queue:pmhub-system:pmhub-system-127.0.0.1:6801:taskCenterExecutor` | 同 alert_key | URGENT | URGENT | pool-queue-high | 系统管理 | 任务中心聚合（taskCenterExecutor） | 100%（50 / 50） | 80% | RECOVERED | RECOVERED | 管理员 | 10:42:10 | 10:49:50 | 10:50:10 | 480 |

`mon_alert_notify_record` 示例：

| alert_id | channel_code | status | target_summary | message | sent_at |
|---|---|---|---|---|---|
| 101 | EMAIL | SENT | 2 位收件人 | 告警邮件已发送 | 10:42:11 |
| 101 | WECOM | SENT | 告警群机器人 | 企业微信消息已发送 | 10:42:14 |

* 10:42 活动列表“紧急 1 条”，10:45 点击“处理”后变“处理中 · 管理员”，10:50 自动恢复后从活动时间线移除，进入历史告警；
* 24 小时趋势、各服务分布、服务热力按 `triggered_at=10:42` 计入；7 天恢复时长把 480 秒 = 8 分钟计入当天平均值；今日已恢复 +1。

---

## 6. 后端接口设计

所有接口沿用 `R<T>`，经网关 `/monitor/alerts/**` 转发，权限统一 `@RequiresPermissions("monitor:view")`；处理人从当前登录态取，不接收前端传入的用户名。

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/monitor/alerts/overview` | 告警总览一次性返回顶部状态、活动摘要、24h 趋势、服务分布、服务热力、7 天恢复时长、活动时间线 |
| GET | `/monitor/alerts/history` | 历史告警分页列表 + 筛选 |
| GET | `/monitor/alerts/{id}` | 告警详情（含各通道最近通知记录），供详情抽屉使用 |
| POST | `/monitor/alerts/{id}/handle` | 认领处理：`UNACKNOWLEDGED → PROCESSING`，记录当前登录人 |

旧 `GET /monitor/alerts/status`、`AlertStatusVO`、`AlertEventDTO` 及内存 `recentEvents` 下线，由 `overview.meta` 替代。

### 6.1 `GET /monitor/alerts/overview`

```json
{
  "generatedAt": "2026-12-25 10:42:15",
  "meta": {
    "alertEnabled": true,
    "ruleCount": 4,
    "rules": [
      {"code": "instance-offline", "name": "实例离线或健康检查失败", "level": "URGENT", "threshold": "连续 2 轮"},
      {"code": "heap-high", "name": "堆内存使用率过高", "level": "ATTENTION", "threshold": "≥85% · 连续 2 轮"},
      {"code": "pool-queue-high", "name": "线程池队列水位过高", "level": "ATTENTION/URGENT", "threshold": "≥80% · 100% 升紧急"},
      {"code": "pool-rejection-growth", "name": "线程池拒绝次数增长", "level": "ATTENTION", "threshold": "较上轮增长即触发"}
    ],
    "channels": [
      {"code": "EMAIL", "name": "邮件通知", "enabled": true, "configured": true, "lastStatus": "SENT", "lastMessage": "告警邮件已发送", "lastAttemptAt": "2026-12-25 10:42:11"},
      {"code": "WECOM", "name": "企业微信通知", "enabled": true, "configured": true, "lastStatus": "SENT", "lastMessage": "企业微信消息已发送", "lastAttemptAt": "2026-12-25 10:42:14"}
    ]
  },
  "active": {"total": 3, "urgent": 1, "attention": 2, "unacknowledged": 2, "processing": 1},
  "trend24h": [
    {"bucketStart": "2026-12-24 12:00:00", "label": "12时", "urgent": 0, "attention": 1},
    {"bucketStart": "2026-12-24 14:00:00", "label": "14时", "urgent": 0, "attention": 1}
  ],
  "serviceDistribution": [
    {"serviceName": "pmhub-system", "serviceLabel": "系统管理", "urgent": 1, "attention": 7, "total": 8},
    {"serviceName": "pmhub-workflow", "serviceLabel": "审批流程", "urgent": 1, "attention": 3, "total": 4}
  ],
  "heatmap": [
    {"serviceName": "pmhub-system", "serviceLabel": "系统管理", "buckets": [0, 1, 0, 1, 1, 0, 2, 1, 0, 1, 1, 0], "total": 8}
  ],
  "recovery7d": {
    "todayRecovered": 5,
    "points": [
      {"date": "2026-12-19", "avgRecoveryMinutes": 14.0, "recoveredCount": 2},
      {"date": "2026-12-25", "avgRecoveryMinutes": 8.0, "recoveredCount": 5}
    ]
  },
  "timeline": [
    {
      "id": 101,
      "status": "ACTIVE",
      "level": "URGENT",
      "serviceName": "pmhub-system",
      "serviceLabel": "系统管理",
      "targetName": "任务中心聚合",
      "metricName": "队列水位过高",
      "currentValue": "100%（50 / 50）",
      "thresholdValue": "80%",
      "triggeredAt": "2026-12-25 10:38:00",
      "durationSeconds": 300,
      "handleStatus": "UNACKNOWLEDGED",
      "handlerName": null
    }
  ]
}
```

统计口径：

* `trend24h`：当前时间往前 24 小时，按整点 2 小时切 12 个桶，统计每桶内 `triggered_at` 落在区间的告警条数，按 `trigger_level` 分开计数；最后 1 个桶标签固定“现在”。
* `serviceDistribution`：同一 24 小时窗口内按 `service_label` 汇总新增告警（不是活动告警），只返回 `total > 0` 的服务，按 `total` 倒序。
* `heatmap`：同一 24 小时窗口按服务 × 12 个 2 小时桶统计新增告警数，返回有数据的服务行，前端最多展示 6 行。
* `recovery7d`：按 `recovered_at` 所在自然日（Asia/Shanghai）汇总已恢复告警的平均 `duration_seconds/60`；`todayRecovered` 是今天恢复的条数；某天无恢复记录返回 `avgRecoveryMinutes: null` 和 `recoveredCount: 0`，前端不画假 0。
* `timeline`：只返回 `status=ACTIVE` 的活动告警，按级别（紧急在前）+ `triggered_at` 倒序；前端首屏展示前 6 条，超出可滚动。

### 6.2 `GET /monitor/alerts/history`

查询参数：

| 参数 | 默认 | 说明 |
|---|---|---|
| `range` | `7d` | `24h` / `7d` / `30d`；与 `startTime/endTime` 二选一 |
| `startTime` / `endTime` | 空 | 自定义时间（精确到秒），优先于 `range` |
| `level` | 全部 | `URGENT` / `ATTENTION` |
| `serviceName` | 全部 | 服务名 |
| `handleStatus` | 全部 | `UNACKNOWLEDGED` / `PROCESSING` / `RECOVERED` |
| `pageNum` / `pageSize` | 1 / 20 | `pageSize` 上限 100 |

返回 `{ list, total }`，每条包含告警基础字段、`triggeredAt`、`recoveredAt`、`durationSeconds`、`handleStatus`、`handlerName`、`notifications[]`（渠道编码、名称、状态、说明、最近尝试时间）。历史列表包含活动告警和已恢复告警。

### 6.3 `GET /monitor/alerts/{id}` 与 `POST /monitor/alerts/{id}/handle`

* 详情：返回 `mon_alert_record` 全部展示字段 + `notifications[]`；ID 不存在返回失败提示。
* 处理：
  * 仅 `status=ACTIVE` 且 `handle_status=UNACKNOWLEDGED` 可处理 → 更新为 `PROCESSING`，写入当前登录人 `handler_id/handler_name/handled_at`；返回最新详情。
  * 已 `PROCESSING`：返回业务失败“该告警已由 XXX 处理中，无需重复处理”；前端刷新列表展示最新处理人。
  * 已 `RECOVERED`：返回业务失败“该告警已恢复，无需处理”。
* 详情抽屉打开不改变状态；只有点击“处理”才触发认领。

### 6.4 评估与持久化流程

每轮 `MonitorAlertService.evaluate()`：

1. 采集服务实例、运行态和线程池快照；按服务逐个容错，单个服务失败不影响其他服务。
2. 对每个可评估的服务/实例/线程池计算原始命中状态和当前值；对离线、堆内存用 `consecutiveHits` 做连续计数：未命中清零，命中累计；活动告警以原始命中为准保持/恢复。
3. 生成本轮 `evaluatedKeys` 和 `rawFiring` 集合：
   * 离线/堆/队列命中且连续次数满足（或已存在活动告警）→ 需要活动；
   * 拒绝增长：首轮写基线；本轮计数 > 上轮 → 刷新活动告警的 `last_seen_at`；无新增但距 `last_seen_at` 未满 5 分钟 → 保持活动，满 5 分钟 → 恢复；
   * 实例不健康：把该实例的堆/队列/拒绝活动告警标记恢复；实例恢复正常后清空其连续计数。
4. 对 `mon_alert_record` 执行对账：
   * 无活动记录且需要活动 → 插入新记录（`status=ACTIVE`、`handle_status=UNACKNOWLEDGED`、`active_key=alert_key`），立即调 `AlertDispatcher` 首次通知；
   * 有活动记录且本轮仍命中 → 更新 `level/current_value/threshold_value/last_seen_at`，按静默期/重试规则决定是否提醒；
   * 有活动记录但本轮不命中（或实例离线接管、对象消失）→ 更新为 `RECOVERED`、写 `recovered_at/duration_seconds`、`active_key=NULL`；
   * 本轮因采集异常没有评估到的对象，保持原活动状态不动。
5. 更新最近评估时间、最近评估结果摘要、最近投递摘要，写入内存供 overview 的 `meta`/排查使用；评估异常写日志不抛出定时线程。
6. 定时清理：每天 03:40 删除 `recovered_at` 早于 `history-retain-days` 的历史记录，并删除对应 `mon_alert_notify_record`。

---

## 7. 前端告警看板设计

### 7.1 路由与导航

* 路由：`/monitor/alerts`，新增 `pages/monitor/alerts/AlertBoardPage.jsx`（懒加载），放在现有 `AppRoutes.jsx` 的监控路由组。
* 侧栏：`layout/nav.js` 的“监控中心”下增加子模块“告警看板”，与“运行与业务监控”（`/monitor`）并列，`perm: 'monitor:view'`；`resolveRoute` 补充 `/monitor/alerts` 高亮映射。
* 服务详情页 `/monitor/services/:serviceName` 保持不动；告警详情抽屉提供“进入服务详情”链接。

### 7.2 页面视觉与布局（参考 `monitor-alert-board-reference.png`）

保留参考图的**信息结构和图表形态**，颜色和字体使用项目现有管理后台 token（`pm-card`、现有 CSS 变量、语义色红=紧急、橙=关注、品牌蓝=恢复趋势），不照搬图中的配色数值，不加侧边色条、渐变卡片、满屏彩色胶囊等装饰。

1. **页面头部**
   * 面包屑：管理中心 / 监控中心 / 告警看板。
   * 标题“告警看板”，副标题“图形化态势 · 服务分布 · 活动时间线”。
   * 右侧：自动刷新开关（默认开，“每 30 秒自动刷新”）、更新于 `HH:mm:ss`、刷新按钮。
   * 页签：`告警总览`（带活动告警数 badge）、`历史告警`。
   * 状态行：圆点 + “通知通道正常”；根据 `overview.meta` 动态显示：
     * 告警关闭 → “告警评估已关闭”；
     * 无启用且已配置通道 → “未配置通知通道”；
     * 某启用通道最近发送失败 → “通知通道部分异常 · …”；
     * 正常 → “通知通道正常”。
2. **告警总览页签（3 行布局）**
   * 第一行：左侧 2/3「近 24 小时告警态势」双系列面积折线（紧急红、关注橙），右上角图例“紧急 X 条 / 关注 Y 条”，图内标注“当前 X 条活动”；右侧 1/3「当前活动告警」环形图（中心总数、右侧紧急/关注条数）+ 底部“处理状态”横向堆叠条（未确认 X、处理中 Y）。
   * 第二行三列：「各服务告警分布」（按服务横向堆叠条，近 24 小时总数，底部“近 24 小时 · 共 X 条 / 按服务汇总”）、「服务告警热力」（服务 × 2 小时网格，图例 0 / 1 / 2 / 3+）、「近 7 天恢复时长」（每日恢复平均分钟折线，右上“今日已恢复 X 条”，y 轴单位分钟）。
   * 第三行通栏「活动告警时间线」：横轴从最早活动告警前取整到当前时间（按 5 分钟或自适应间隔），每条活动告警一行：级别圆点 + 级别 + 服务·对象 + 告警项 + 当前值/阈值；中间为从 `triggeredAt` 到现在的持续横条（紧急红、关注橙）；右侧显示“未确认 · 持续 X 分钟 / 处理→”或“处理中 · 姓名 · X 分钟 / 查看→”；点击整行或操作按钮打开详情抽屉。无活动告警时显示安静空态“当前没有活动告警”，不隐藏卡片。
   * 图表空态：整个 24 小时窗口没有告警时，趋势/分布/热力显示简洁空态“近 24 小时暂无告警记录”；恢复图没有恢复记录时显示“近 7 天暂无恢复记录”。
3. **历史告警页签**
   * 筛选条：时间范围（近 24 小时 / 近 7 天 / 近 30 天 / 自定义）、级别、服务、处理状态，重置按钮；变更条件自动查询第一页。
   * 表格列：级别、触发时间、服务、告警对象、告警项、触发值 / 阈值、持续时长、处理状态、通知、操作（查看；未确认且活动时显示处理）。
   * 分页使用项目现有分页组件，每页 20 条；空态“暂无符合条件的告警”。
   * 自动刷新只作用于告警总览；历史告警在筛选、翻页、处理操作和手动刷新时更新。
4. **告警详情抽屉**
   * 标题：级别 + 告警项 + 状态；
   * 基础信息：服务、对象（实例/线程池业务名 + beanName）、触发时间、恢复时间、持续时长、当前值、阈值、处理建议；
   * 处理信息：未确认 / 处理中（处理人、处理时间）/ 已恢复；
   * 通知记录：各启用渠道最近状态、说明、最近尝试/成功时间（不展示邮箱凭据和 Webhook key）；
   * 底部操作：活动未确认显示“处理”；活动处理中或已恢复不显示处理按钮；提供“进入服务详情”链接（`/monitor/services/:serviceName`）。

### 7.3 交互与状态

* 首次进入显示骨架屏；后续 30 秒静默刷新不闪屏；刷新失败保留上次数据并显示顶部错误条和“重试”。
* 自动刷新开关关闭后不再轮询；页面隐藏（`visibilitychange`）时暂停，重新可见且开关为开时立即刷新一次；上一次请求未返回时不重复发起。
* 点击“刷新”立即刷新当前页签并重置轮询计时。
* 点击“处理”：按钮 loading，成功后 toast“已开始处理”，关闭刷新详情、刷新总览/历史；失败展示后端原因（如“已被其他人处理中”），并刷新当前数据。
* 图表悬停交互：告警总览所有图表提供悬停提示与高亮，提示浮层固定跟随鼠标并自动避开视口边缘，样式沿用项目卡片 token，不引入图表库。趋势折线按时间桶吸附并显示竖向参考线、放大数据点和紧急/关注/合计条数；环形图悬停扇区或图例时突出对应弧段、中心数字切换为该级别并显示占比，悬停处理状态条或图例时突出对应状态段；服务分布条悬停显示该服务紧急/关注/合计及占比；热力图单元格悬停高亮描边并显示服务、时段与告警条数（0 条也提示无告警）；恢复时长折线按日期吸附，有数据日期显示平均恢复分钟与恢复条数，无数据日期提示“当日暂无恢复记录”；活动告警时间线悬停行时背景高亮、持续横条加粗、端点放大。
* 时间统一使用浏览器本地时区展示，格式 `YYYY-MM-DD HH:mm:ss`；时长显示为“X 分钟”/“X 秒”（不足 1 分钟按秒）。
* 响应式：设计基准桌面 1440px；宽度 < 1200px 时第一/二行改为两列或单列，卡片不横向溢出，时间线可横向滚动。

### 7.4 前端代码组织

```
pmhub-web/src/
  api/monitorAlert.js
  pages/monitor/
    components/
      ChartTooltip.jsx          图表悬停提示浮层（固定定位 + 视口避让，告警看板与运行监控共用）
  pages/monitor/alerts/
    AlertBoardPage.jsx          页面框架、页签、自动刷新、状态行
    AlertOverview.jsx           总览 3 行图表 + 时间线
    AlertHistory.jsx            历史筛选、表格、分页
    AlertDetailDrawer.jsx       详情与处理
    components/
      AlertTrendChart.jsx       24h 双系列面积折线
      AlertDonut.jsx            活动告警环形图 + 处理状态条
      AlertServiceBars.jsx      服务分布横向堆叠条
      AlertHeatmap.jsx          服务 × 2 小时热力网格
      RecoveryTrendChart.jsx    7 天恢复时长折线
      AlertTimeline.jsx         活动告警时间线
```

图表继续使用项目现有纯 SVG / CSS 实现方式，不新增图表库；优先复用 `pages/monitor/components` 里的 SVG 绘制和格式化思路，但不改动现有监控中心组件行为。

---

## 8. 清理与兼容

1. 删除 monitor 侧：`WorkflowAlertFeign`、`AlertEmailRequest`、旧 `AlertStatusVO`、`AlertEventDTO`、`/monitor/alerts/status` 接口及内存 `recentEvents`。
2. 删除 workflow 侧：`InnerMonitorController.alertEmail`、`MonitorAlertEmailRequest`、`INotifyOutboxService.enqueueMonitorAlert` 及对应测试（删除前全局检索无其他调用方）。
3. workflow 审批通知发件箱、`NotifyOutboxJob`、审批邮件/企微通道保持现有行为，不修改。
4. 现有监控中心总览页、服务详情页、`monitor:view` 权限不变；不新增数据库菜单 SQL。
5. 旧告警看板原型 HTML 保留在 `docs/`，仅作设计历史，不参与运行。

---

## 9. 风险、假设与边界

1. **单 monitor 假设**：评估调度没有分布式锁，重复部署两个 monitor 会重复评估；数据库唯一键能防重复记录，但通知可能重复。当前部署单实例，可接受；多实例时再引入条件抢占。
2. **monitor 自身离线**：monitor 进程挂了无法自己发告警；这是自监控边界，本期不解决。
3. **重启期间状态**：连续次数和拒绝基线在内存中会清零，重启后首轮拒绝基线只建立不报增长，离线/堆需要重新连续 2 轮命中；已持久化的活动告警仍按本轮采集结果对账，不会因为重启重复建记录或丢失历史。
4. **数据库/邮件/企微凭证**：Nacos 中需配置 `pmhub_monitor` 数据源、`spring.mail.*`、收件人和企微 Webhook；文档不写入真实密码/Webhook key。线上只执行建库建表 SQL，代码与配置由部署流程处理。
5. **恢复通知**：本期不发“已恢复”邮件/企微消息，只在看板自动移除活动并计入恢复时长；如后续需要再加事件类型即可复用策略通道。
6. **时间口径**：所有日/小时桶按服务器本地时区（Asia/Shanghai）计算；前端展示不转换时区。