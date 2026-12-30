# 通知功能重构数据模型

> 说明：本数据模型对应 “通知保留在 
>
> `pmhub-workflow`
>
>  内、站内信与外部发件箱两条链路、人工重发只针对失败待处理记录” 的简化方案。
> 发件箱表本身记录所有外部通知（待发送、已发送、失败待处理、已跳过），不是只记录失败记录；“失败待处理” 是其中 
>
> `status = 2`
>
>  的状态，也是唯一开放人工重发的状态。

## 1. 总体结构

通知功能继续使用 `pmhub-workflow` 库里的两张表，不新增表，不新增租约字段。



| 表                      | 用途      | 写入方式                |
| ---------------------- | ------- | ------------------- |
| `pmhub_notify_message` | 站内通知    | 业务提交后同步写入，用户立即看到    |
| `pmhub_notify_outbox`  | 外部通知发件箱 | 业务提交后写入，定时任务异步发送和补偿 |

一次通知的关系：



* 一条站内通知写一条 `pmhub_notify_message`；

* 一条外部通知按启用的渠道拆成多条 `pmhub_notify_outbox`，例如邮件一条、企业微信一条；

* 外部通知通过 `biz_type + biz_id + round + receiver_id + channel` 区分，不建外键。

## 2. 站内通知表 `pmhub_notify_message`

### 2.1 字段设计



| 字段             | 类型            | 可空 | 默认值                | 说明                                              |
| -------------- | ------------- | -- | ------------------ | ----------------------------------------------- |
| `id`           | varchar(64)   | 否  | 无                  | 主键，UUID                                         |
| `user_id`      | bigint        | 否  | 无                  | 接收人用户 id                                        |
| `title`        | varchar(200)  | 否  | 无                  | 通知标题                                            |
| `content`      | varchar(1000) | 是  | null               | 通知正文                                            |
| `biz_type`     | varchar(32)   | 否  | 无                  | 业务类型，如 `APPLY_TODO`、`APPLY_REJECT`、`APPLY_PASS` |
| `biz_id`       | varchar(64)   | 否  | 无                  | 业务 id，如申报单 id                                   |
| `read_flag`    | tinyint       | 否  | 0                  | 0 未读，1 已读                                       |
| `created_time` | datetime      | 否  | CURRENT\_TIMESTAMP | 创建时间                                            |
| `read_time`    | datetime      | 是  | null               | 已读时间                                            |

索引：



* 主键 `id`

* 普通索引 `idx_user(user_id, read_flag)`

### 2.2 与现有表的差异

站内通知只同步写库，不做发送重试，因此目标模型中移除现有表里的两个无效字段：



* 移除 `send_status`

* 移除 `retry_count`

* 移除索引 `idx_retry(send_status, retry_count)`

### 2.3 示例数据

业务场景：申报单 `a-2026-0501` 提交后，给审批人李四（user\_id=102）发一条待办站内通知。



| id             | user\_id | title           | content                                | biz\_type   | biz\_id     | read\_flag | created\_time       | read\_time          |
| -------------- | -------- | --------------- | -------------------------------------- | ----------- | ----------- | ---------- | ------------------- | ------------------- |
| n-20260501-001 | 102      | 【待办】有一份预算申报待您审核 | 申报单【2027 年度实验室改造预算申报】已流转到「部门审核」，请及时处理。 | APPLY\_TODO | a-2026-0501 | 0          | 2026-12-23 10:00:00 | null                |
| n-20260501-002 | 101      | 【通过】您的申报已审批通过   | 申报单【2027 年度实验室改造预算申报】已通过全部审批。          | APPLY\_PASS | a-2026-0501 | 1          | 2026-12-23 11:20:00 | 2026-12-23 11:25:00 |

### 2.4 目标建表 SQL



```
CREATE TABLE `pmhub_notify_message` (
  `id` varchar(64) NOT NULL COMMENT '主键 UUID',
  `user_id` bigint NOT NULL COMMENT '接收人用户 id',
  `title` varchar(200) NOT NULL COMMENT '通知标题',
  `content` varchar(1000) DEFAULT NULL COMMENT '通知正文',
  `biz_type` varchar(32) NOT NULL COMMENT '业务类型，由调用方传入',
  `biz_id` varchar(64) NOT NULL COMMENT '业务 id',
  `read_flag` tinyint NOT NULL DEFAULT '0' COMMENT '0 未读，1 已读',
  `created_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `read_time` datetime DEFAULT NULL COMMENT '已读时间',
  PRIMARY KEY (`id`),
  KEY `idx_user` (`user_id`, `read_flag`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='站内通知';
```

## 3. 外部通知发件箱表 `pmhub_notify_outbox`

### 3.1 字段设计



| 字段              | 类型            | 可空 | 默认值                | 说明                                              |
| --------------- | ------------- | -- | ------------------ | ----------------------------------------------- |
| `id`            | bigint        | 否  | 自增                 | 主键                                              |
| `biz_type`      | varchar(32)   | 否  | 无                  | 业务类型，如 `APPLY_TODO`、`APPLY_REJECT`、`APPLY_PASS` |
| `biz_id`        | varchar(64)   | 是  | null               | 业务 id，如申报单 id                                   |
| `round`         | int           | 否  | 1                  | 业务轮次，驳回重提后递增                                    |
| `channel`       | varchar(16)   | 否  | 无                  | 渠道：`EMAIL`、`WECOM`                              |
| `receiver_id`   | bigint        | 否  | 无                  | 接收人用户 id                                        |
| `receiver_name` | varchar(64)   | 是  | null               | 接收人姓名快照                                         |
| `receiver_addr` | varchar(128)  | 是  | null               | 收件地址，邮件发送前回填；企业微信可为空                            |
| `title`         | varchar(200)  | 否  | 无                  | 通知标题                                            |
| `content`       | varchar(2000) | 否  | 无                  | 通知正文                                            |
| `status`        | tinyint       | 否  | 0                  | 0 待发送，1 已发送，2 失败待处理，3 已跳过                       |
| `retry_count`   | int           | 否  | 0                  | 已重试次数，最大 8                                      |
| `next_time`     | datetime      | 是  | null               | 下次可处理时间；发送前临时后推 5 分钟用于防止重复发送，失败后退避也写这里          |
| `error_msg`     | varchar(500)  | 是  | null               | 最近一次失败或跳过原因                                     |
| `sent_time`     | datetime      | 是  | null               | 发送成功时间                                          |
| `created_time`  | datetime      | 否  | CURRENT\_TIMESTAMP | 入队时间                                            |
| `updated_time`  | datetime      | 否  | CURRENT\_TIMESTAMP | 更新时间                                            |

索引：



* 主键 `id`

* 普通索引 `idx_scan(status, next_time)`，供定时任务扫描待发送记录

* 普通索引 `idx_biz(biz_id)`，按业务单据查通知记录

### 3.2 状态含义



| status | 名称    | 是否自动扫描 | 是否允许人工重发 | 说明              |
| ------ | ----- | ------ | -------- | --------------- |
| 0      | 待发送   | 是      | 否        | 等待定时任务发送或等待重试   |
| 1      | 已发送   | 否      | 否        | 发送成功终态          |
| 2      | 失败待处理 | 否      | 是        | 重试 8 次耗尽，等待人工处理 |
| 3      | 已跳过   | 否      | 否        | 无邮箱或邮箱格式不可用，不重试 |

### 3.3 关键字段规则



* `next_time`：


  * 空：立即可发送；

  * 发送前：临时设置为当前时间 + 5 分钟，防止下一轮定时任务重复捞取；

  * 发送失败：设置为当前时间 + 退避分钟数；

  * 状态变为 1、2、3 时清空。

* `retry_count`：每次可重试失败 +1；达到 8 次转 `status = 2`。

* `error_msg`：发送失败、无邮箱跳过、邮箱格式不可用时记录原因；成功时清空。

* `receiver_addr`：入队时不查远程用户服务，发送前按 `receiver_id` 查询 `sys_user.email` 后回填；无邮箱直接跳过不再重试。

### 3.4 示例数据

业务场景：



* 申报单 `a-2026-0501` 第 1 轮，给审批人李四 `user_id=102` 发待办；

* 启用了 `EMAIL` 和 `WECOM` 两个渠道；

* 李四的邮箱是 `lisi@qq.com`，邮件发送成功；

* 企业微信渠道连续失败 8 次后进入失败待处理；

* 另一位审批人王五 `user_id=103` 没有配置邮箱，邮件渠道直接跳过，企业微信正常入队。



| id  | biz\_type   | biz\_id     | round | channel | receiver\_id | receiver\_name | receiver\_addr | status | retry\_count | next\_time | error\_msg   | sent\_time          |
| --- | ----------- | ----------- | ----- | ------- | ------------ | -------------- | -------------- | ------ | ------------ | ---------- | ------------ | ------------------- |
| 101 | APPLY\_TODO | a-2026-0501 | 1     | EMAIL   | 102          | 李四             | lisi@qq.com    | 1      | 0            | null       | null         | 2026-12-23 10:00:05 |
| 102 | APPLY\_TODO | a-2026-0501 | 1     | WECOM   | 102          | 李四             | null           | 2      | 8            | null       | Webhook 请求超时 | null                |
| 103 | APPLY\_TODO | a-2026-0501 | 1     | EMAIL   | 103          | 王五             | null           | 3      | 0            | null       | 接收人未配置邮箱     | null                |
| 104 | APPLY\_TODO | a-2026-0501 | 1     | WECOM   | 103          | 王五             | null           | 0      | 0            | null       | null         | null                |

对应 `title`、`content` 示例：



* `title`：`【待办】有一份预算申报待您审核`

* `content`：`申报单【2027年度实验室改造预算申报】已流转到「部门审核」，请及时处理。`

### 3.5 状态流转



```
入队
  │
  ▼
0 待发送 ──发送成功──────────────▶ 1 已发送
  │
  ├─临时失败，retry_count < 8──▶ 0 待发送（next_time = 退避时间）
  │
  ├─临时失败，retry_count = 8──▶ 2 失败待处理 ──人工重发──▶ 0 待发送（重试次数清零）
  │
  └─无邮箱 / 邮箱格式不可用────▶ 3 已跳过
```

### 3.6 目标建表 SQL



```
CREATE TABLE `pmhub_notify_outbox` (
  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
  `biz_type` varchar(32) NOT NULL COMMENT '业务类型，由调用方传入',
  `biz_id` varchar(64) DEFAULT NULL COMMENT '业务 id',
  `round` int NOT NULL DEFAULT '1' COMMENT '业务轮次',
  `channel` varchar(16) NOT NULL COMMENT '渠道：EMAIL / WECOM',
  `receiver_id` bigint NOT NULL COMMENT '接收人用户 id',
  `receiver_name` varchar(64) DEFAULT NULL COMMENT '接收人姓名快照',
  `receiver_addr` varchar(128) DEFAULT NULL COMMENT '收件地址快照，发送前回填',
  `title` varchar(200) NOT NULL COMMENT '通知标题',
  `content` varchar(2000) NOT NULL COMMENT '通知正文',
  `status` tinyint NOT NULL DEFAULT '0' COMMENT '0 待发送，1 已发送，2 失败待处理，3 已跳过',
  `retry_count` int NOT NULL DEFAULT '0' COMMENT '已重试次数，最大 8',
  `next_time` datetime DEFAULT NULL COMMENT '下次可处理时间，兼作发送前临时占用时间',
  `error_msg` varchar(500) DEFAULT NULL COMMENT '最近一次失败或跳过原因',
  `sent_time` datetime DEFAULT NULL COMMENT '发送成功时间',
  `created_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '入队时间',
  `updated_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_scan` (`status`, `next_time`),
  KEY `idx_biz` (`biz_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='外部通知发件箱';
```

## 4. 人工重发规则



* 页面仅对 `status = 2` 的记录展示 “重发” 按钮。

* 后端 `resend` 也校验必须是 `status = 2`，其他状态直接拒绝。

* 重发只做重置，不在 HTTP 请求线程里同步发送：


  * `status = 0`

  * `retry_count = 0`

  * `next_time = null`

  * `error_msg = null`

* 重置后由下一轮定时任务扫描发送。状态 2 本来就不会被 Job 扫描，因此人工处理和 Job 不会冲突。

## 5. 变更前后对比



| 项目      | 变更前                           | 变更后                   |
| ------- | ----------------------------- | --------------------- |
| 表数量     | 2 张                           | 2 张，不新增               |
| 外部发件箱字段 | 已有完整字段                        | 不新增字段，继续用 `next_time` |
| 站内信字段   | 含 `send_status`、`retry_count` | 移除两个未使用字段             |
| 人工重发范围  | 所有状态                          | 仅 `status = 2`        |
| 发送结果更新  | 带状态条件更新                       | 简化为按 id 更新，防重复只靠发送前占用 |
| 旧业务类型   | 页面保留中期材料等旧映射                  | 移除旧类型，业务类型由调用方传入      |