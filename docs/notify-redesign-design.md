# 通知功能重构设计方案

## 1. 背景与目标

当前通知功能写在 `pmhub-workflow` 中，审批和外部发件箱、站内信耦合在一起，且保留了部分旧业务类型（中期材料、结项材料、任务临期等）和审批专属文案。

本次重构目标：

1. 通知能力保留在 `pmhub-workflow` 本地，不抽到 `base-core`。
2. 通知作为独立功能，审批只负责在合适的时机调用，通知失败不能影响审批业务。
3. 保持两条链路：
   - 站内通知：同步写入 `pmhub_notify_message`，在提醒中心展示；
   - 外部通知：写入 `pmhub_notify_outbox`，由定时任务异步发送、重试、人工处理。
4. 外部渠道支持企业微信群机器人和 QQ 邮箱（系统 QQ 邮箱发件、用户邮箱收件）。
5. 审批产生的通知，无论是待办、驳回、通过，都同时发送站内通知和外部通知。
6. 简化补偿逻辑：不新增租约字段、不保留 `msg_key` 唯一键，使用现有 `next_time` 做发送前条件占用。
7. 监控告警不在本次改造范围内，保持现有行为不动。

## 2. 总体流程

```text
审批提交/通过/驳回
        │
        ▼ 事务提交成功后调用通知服务
通知服务
        ├─ 写站内通知 pmhub_notify_message
        └─ 按启用渠道写外部发件箱 pmhub_notify_outbox
                    │
                    ▼
           NotifyOutboxJob 定时扫描
                    │
                    ▼
           发送前条件占用 next_time
                    │
          ┌─────────┼──────────┐
          ▼         ▼          ▼
       发送成功   可重试失败   无邮箱/地址不可用
     status=1   status=0     status=3 已跳过
                 重试 < 8
                    │
                重试 = 8
                    ▼
              status=2 失败待处理
                    │
                 人工重发
                    ▼
             重置为 status=0
                    │
                    ▼
             等待下一轮 Job 发送
```

## 3. 后端设计

### 3.1 模块位置和包结构

全部位于 `pmhub-modules/pmhub-workflow` 的 `com.laigeoffer.pmhub.workflow.notify` 包下，不放入 `pmhub-base-core`。

建议职责划分：

| 位置 | 职责 |
| --- | --- |
| `workflow.notify.domain` | `NotifyMessage`、`NotifyOutbox`、通知请求对象 |
| `workflow.notify.service` | 通用通知服务、发件箱服务 |
| `workflow.notify.mapper` | `NotifyMessageMapper`、`NotifyOutboxMapper` 及 XML |
| `workflow.notify.channel` | `NotifyChannel`、`EmailNotifyChannel`、`WeComNotifyChannel` |
| `workflow.notify.job` | `NotifyOutboxJob`：扫描发送、清理 |
| `workflow.notify.controller` | 站内通知接口、发件箱管理接口 |
| `workflow.apply` | 审批通知触发逻辑、审批文案组装 |

原则：

- 通用通知层不认识 `ProjectApply`、审批节点、申报类型，只接收调用方传进来的业务类型、业务 id、接收人、标题和正文。
- 审批专属文案留在审批层，由审批层组装。
- 通知服务只依赖通知相关表、用户邮箱查询和渠道实现。

### 3.2 通用通知请求

通知服务对外提供统一的发送入口，参数包含：

| 字段 | 说明 |
| --- | --- |
| `bizType` | 业务类型，如 `APPLY_TODO`、`APPLY_REJECT`、`APPLY_PASS` |
| `bizId` | 业务 id，如申报单 id |
| `round` | 业务轮次 |
| `receiverId` | 接收人用户 id |
| `receiverName` | 接收人姓名，可为空，发送前可回填 |
| `title` | 通知标题 |
| `content` | 通知正文 |

调用后通知服务完成两件事：

1. 写一条站内通知；
2. 按启用的外部渠道逐条写发件箱记录。

通知服务内部捕获异常，不向审批业务抛出；失败只记日志。

### 3.3 审批通知触发规则

| 审批事件 | 接收人 | 站内通知 | 外部通知 |
| --- | --- | --- | --- |
| 提交申报 / 推进到下一节点 | 当前节点待处理审批人 | 发 | 发 |
| 依次审批激活下一位审批人 | 下一位审批人 | 发 | 发 |
| 驳回 | 发起人 | 发 | 发 |
| 终审通过 | 发起人 | 发 | 发 |

触发方式：

- 在审批业务事务提交成功后调用通知；
- 调用包在异常处理中，通知失败不影响审批结果；
- 审批层负责生成每个事件对应的标题和正文，通用通知层不做审批文案判断。

### 3.4 站内通知链路

- 写入 `pmhub_notify_message`。
- 站内通知只做同步写库，不重试、不进发件箱。
- 写失败只记日志；审批业务已经成功，用户登录系统仍能看到业务状态和待办。
- 页面通过以下接口查看和处理：
  - `GET /workflow/notify/page`：当前用户的通知分页；
  - `GET /workflow/notify/unread-count`：当前用户未读数；
  - `POST /workflow/notify/{id}/read`：标记本人通知已读。

### 3.5 外部通知发件箱设计

#### 3.5.1 入队

- 按配置启用的渠道写入 `pmhub_notify_outbox`，每个渠道一条记录。
- 初始状态 `0 待发送`，`retry_count = 0`，`next_time = null`。
- 不设置唯一键，不做 `msg_key` 幂等键。
- 去重前提：审批链路本身保证同一业务事件只成功提交一次，通知只在事务提交后调用一次。

#### 3.5.2 定时扫描

- `NotifyOutboxJob` 定时执行，扫描条件：
  - `status = 0`
  - `retry_count < 8`
  - `next_time` 为空或已到期
- 按创建时间升序取固定数量，交给线程池发送。

#### 3.5.3 发送前占用

外部通知防重复发送依赖这一步条件更新：

```sql
update pmhub_notify_outbox
set next_time = 当前时间 + 5分钟
where id = ?
  and status = 0
  and (next_time is null or next_time <= now())
```

- 影响行数为 1：抢占成功，继续发送；
- 影响行数为 0：已被处理或未到时间，直接跳过；
- 不新增额外租约字段，继续复用 `next_time`。

#### 3.5.4 收件地址解析

- `EMAIL` 渠道：
  - 发送前按 `receiver_id` 查询 `sys_user.email`；
  - 查到后回填 `receiver_addr`；
  - 用户不存在或邮箱为空：标记 `3 已跳过`，`error_msg = 接收人未配置邮箱`，不再重试；
  - 邮箱格式不可用：标记 `3 已跳过`，记录格式原因，不再重试；
  - 查询用户服务失败：按可重试失败处理。
- `WECOM` 渠道：
  - 不依赖邮箱，不需要收件地址；
  - 直接使用配置的企业微信群机器人 Webhook 发送。

#### 3.5.5 发送结果更新

发送结果直接按记录 id 更新，不再附加额外状态条件：

- 成功：
  - `status = 1`
  - `sent_time = now()`
  - `next_time = null`
  - `error_msg = null`
- 可重试失败：
  - `retry_count = retry_count + 1`
  - 写入 `error_msg`
  - 未到 8 次：`status = 0`，`next_time = 当前时间 + 退避时间`
  - 达到 8 次：`status = 2`，`next_time = null`
- 跳过：
  - `status = 3`
  - `next_time = null`
  - `error_msg = 跳过原因`

退避时间：`1、2、4、8、16、30、30、30` 分钟，最多自动重试 8 次。

#### 3.5.6 人工重发

- 只有 `status = 2 失败待处理` 的记录允许重发。
- 页面只给状态 2 的记录显示重发按钮，后端接口也校验状态必须是 2。
- 重发不在 HTTP 请求里同步发送，只做重置：
  - `status = 0`
  - `retry_count = 0`
  - `next_time = null`
  - `error_msg = null`
- 重置后由下一轮定时任务发送。状态 2 不会被 Job 扫描，所以人工重发不会和 Job 冲突。

#### 3.5.7 清理

- 已发送（`status = 1`）保留 30 天后清理；
- 已跳过（`status = 3`）保留 30 天后清理；
- 待发送（`status = 0`）不清理；
- 失败待处理（`status = 2`）不自动清理，等待人工处理；
- 分批删除，每批限制数量，避免锁表。

### 3.6 数据模型摘要

继续使用 `pmhub-workflow` 库的两张表，不新增表：

1. **`pmhub_notify_message` 站内通知**
   - 保留：`id`、`user_id`、`title`、`content`、`biz_type`、`biz_id`、`read_flag`、`created_time`、`read_time`
   - 移除未使用字段：`send_status`、`retry_count` 及对应索引

2. **`pmhub_notify_outbox` 外部通知发件箱**
   - 保留：`id`、`biz_type`、`biz_id`、`round`、`channel`、`receiver_id`、`receiver_name`、`receiver_addr`、`title`、`content`、`status`、`retry_count`、`next_time`、`error_msg`、`sent_time`、`created_time`、`updated_time`
   - 去掉：`msg_key` 字段和 `uk_msg_key` 唯一索引
   - 保留普通索引：`idx_scan(status, next_time)`、`idx_biz(biz_id)`

详细字段和示例数据见《通知功能重构数据模型》。

### 3.7 配置

配置继续放在 workflow 的 Nacos 配置中，主要包括：

- 系统发件 QQ 邮箱 SMTP 配置：`spring.mail.*`
- 通知渠道配置：`pmhub.notify.outbox.channels: EMAIL,WECOM`
- 邮件渠道配置：主题前缀、发件人显示名、链接模板
- 企业微信群机器人 Webhook、最小发送间隔、超时时间

关键约束：

- SMTP 和 HTTP 超时必须配置，且远小于 5 分钟的发送占用时间；
- 当前按单实例部署设计，不实现多实例全局限速和分布式锁；
- 监控告警相关配置和接口不在本次改造范围内。

### 3.8 后端接口

| 接口 | 用途 | 权限 |
| --- | --- | --- |
| `GET /workflow/notify/page` | 当前用户站内通知分页 | `workflow:notify:list` |
| `GET /workflow/notify/unread-count` | 当前用户站内未读数 | `workflow:notify:list` |
| `POST /workflow/notify/{id}/read` | 标记本人站内通知已读 | `workflow:notify:read` |
| `GET /workflow/notify/outbox/page` | 发件箱分页，只按状态、渠道筛选 | `workflow:notify:outbox` |
| `POST /workflow/notify/outbox/{id}/resend` | 仅对状态 2 记录重置并重新入队 | `workflow:notify:outbox` |

### 3.9 需要清理的旧逻辑

- 删除或移除通用通知层的审批专属文案渲染；
- 删除发件箱页面和代码中的旧业务类型映射：`MATERIAL_MID`、`MATERIAL_FINISH`、`TASK_NEAR`、`TASK_OVERDUE`；
- 去掉发件箱的 `msg_key` 生成和唯一键冲突处理；
- 前端传入但后端不处理的无效筛选参数不再保留；
- 发件箱重发权限从“所有状态”收紧为“仅失败待处理”。

## 4. 前端设计

### 4.1 提醒中心站内通知

页面：`/notify` 提醒中心。

- 保留“工作流通知”页签，绑定 workflow 站内通知接口：
  - `GET /workflow/notify/page`
  - `GET /workflow/notify/unread-count`
  - `POST /workflow/notify/{id}/read`
- 展示字段：
  - 通知标题、正文
  - 业务类型标签
  - 创建时间
  - 已读/未读状态
  - 操作：未读时显示“标记已读”
- 审批产生的站内通知写入后，用户在这里查看，不影响项目侧原有的提醒列表。

### 4.2 通知发件箱页面

页面：`/apply/outbox` 通知发件箱。

**筛选区**

- 状态：待发送、已发送、失败待处理、已跳过；
- 渠道：邮件、企业微信；
- 去掉页面无效的业务类型筛选和关键字搜索，或者后端补齐对应查询后再保留；本次按简化方案只保留状态和渠道筛选。

**列表字段**

| 列 | 说明 |
| --- | --- |
| 收件人 | 姓名 + 邮箱地址（没有邮箱显示空） |
| 通知内容 | 业务类型标签 + 标题 |
| 渠道 | 邮件 / 企业微信 |
| 状态 | 待发送 / 已发送 / 失败待处理 / 已跳过 |
| 重试/下次 | 已重试次数，以及下次重试时间 |
| 发送时间 | 发送成功时间 |
| 失败原因 | `error_msg`，无则显示空 |
| 操作 | 查看详情；仅状态 2 显示重发按钮 |

**详情抽屉**

- 展示状态、渠道、业务类型、重试次数；
- 展示标题、正文、收件人、失败原因；
- 仅状态 2 时底部显示重发按钮。

**交互规则**

- 点击重发调用 `POST /workflow/notify/outbox/{id}/resend`；
- 成功提示“已重新入队，等待任务发送”，不提示“立即发送成功”；
- 调用后刷新当前列表，记录状态变为待发送；
- 状态 0、1、3 不显示重发入口。

**清理旧前端逻辑**

- 删除 `MATERIAL_MID`、`MATERIAL_FINISH`、`TASK_NEAR`、`TASK_OVERDUE` 等旧标签；
- 业务类型只保留当前实际使用的类型；
- 去掉过期“审批通知”描述，文案改为通用外部通知发件箱说明。

## 5. 边界与假设

- 通知失败不影响业务，业务成功后通知在事务提交后尽力执行；
- 不保证业务和通知强一致，也不保证外部渠道恰好只发送一次；
- 单实例部署，无额外分布式锁和租约字段；
- 邮件、企业微信超时必须配置，避免单次发送超过 5 分钟占用时间；
- 人工重发只处理失败待处理记录；
- 监控告警不在本次设计范围内。