# PmHub 智能项目管理平台

基于 Spring Cloud Alibaba 微服务 + React 18 的企业级项目管理平台，覆盖系统管理、项目 / 任务 / 台账管理、自研审批流、通知中心、测试管理与监控中心。

> PmHub 是一套面向企业内部的项目管理平台，围绕「申报立项 → 项目执行 → 任务协作 → 台账与预算 → 审批流转 → 测试管理 → 运维监控」的完整业务链路设计与实现。本文档按仓库当前实际代码梳理；尚未落地的规划项统一放在文末「后续规划」一节，不属于当前系统能力。

![Java](https://img.shields.io/badge/Java-17-orange)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-2.7.18-6DB33F)
![Spring Cloud Alibaba](https://img.shields.io/badge/Spring%20Cloud%20Alibaba-2021.0.5.0-6DB33F)
![React](https://img.shields.io/badge/React-18-61DAFB)
![Vite](https://img.shields.io/badge/Vite-5-646CFF)
![License](https://img.shields.io/badge/License-MIT-blue)

## 目录

- [功能概览](#功能概览)
- [技术栈](#技术栈)
- [服务与端口](#服务与端口)
- [工程结构](#工程结构)
- [数据库](#数据库)
- [本地启动](#本地启动)
- [核心设计](#核心设计)
- [测试与构建](#测试与构建)
- [界面预览](#界面预览)
- [已知遗留与注意事项](#已知遗留与注意事项)
- [后续规划](#后续规划)
- [开发规范](#开发规范)
- [许可证](#许可证)

## 功能概览

| 模块 | 能力 |
| --- | --- |
| 系统管理 | 用户、角色、部门、岗位、菜单、字典、参数、公告、操作日志、登录日志、个人中心 |
| 项目管理 | 项目、阶段、任务 / 工作项、成员、动态、文件版本、台账、预算、费用、评审、成果、变更、驾驶舱、任务提醒 |
| 审批流 | 项目申报、自研审批状态机、审批流配置、审批轨迹、变更生效、落地补偿任务 |
| 通知中心 | 基于 Outbox 的通知投递，支持邮件 / 企业微信 / 日志通道，失败重试与人工重发 |
| 测试管理 | 用例、测试计划、测试报告，独立顶层应用（路由 `/test/cases`、`/test/plans`、`/test/reports`） |
| 文件中心 | 项目文件与申报附件统一本地存储，权限隔离，异步任务导出与下载 |
| 监控中心 | Spring Boot Admin 实例纳管、实时日志、监控大屏，活动告警 / 历史告警 / 告警通知闭环 |

## 技术栈

### 后端

| 能力 | 选型 |
| --- | --- |
| 语言 / 运行时 | Java 17 |
| 基础框架 | Spring Boot 2.7.18、Spring Framework 5.3.33 |
| 微服务框架 | Spring Cloud 2021.0.8、Spring Cloud Alibaba 2021.0.5.0 |
| 网关 | Spring Cloud Gateway（WebFlux） |
| 注册 / 配置中心 | Nacos（服务发现 + 配置中心） |
| 服务间调用 | OpenFeign（均配 fallbackFactory） |
| 持久层 | MyBatis-Plus / MyBatis、PageHelper 分页、Druid 连接池 |
| 缓存 / 分布式锁 | Redis（Lettuce）、Redisson |
| 认证 | JWT（jjwt），会话信息存 Redis |
| 接口文档 | Springfox 3 + Knife4j 3.0.3 |
| 监控中心 | Spring Boot Admin 2.7.15 |
| 工具 / 其他 | Hutool、fastjson2、Apache POI、commons-io |

### 前端（`pmhub-web`）

| 能力 | 选型 |
| --- | --- |
| 框架 | React 18 + Vite 5 |
| 路由 | React Router 6 |
| 样式 | Tailwind CSS 3（自研组件库，不引 Ant Design / Element） |
| 交互原语 | Headless UI 2、lucide-react |
| 状态管理 | zustand |
| 日期 / 请求 | dayjs、axios |

### 中间件（本地开发必备）

| 中间件 | 本地地址 | 说明 |
| --- | --- | --- |
| MySQL 8 | `127.0.0.1:3306` | root / 123456，业务库见「数据库」一节 |
| Redis | `127.0.0.1:6379` | 无密码，database 0 |
| Nacos | `127.0.0.1:8848` | nacos / nacos，注册中心 + 配置中心 |

> 说明：当前代码**未使用** RocketMQ、Elasticsearch、MongoDB、Seata、Sentinel Dashboard、SkyWalking、MinIO。相关残留依赖、配置与目录见「已知遗留与注意事项」一节。

## 服务与端口

| 服务 | 模块 | 端口 | 职责 |
| --- | --- | --- | --- |
| pmhub-gateway | `pmhub-gateway` | 6880 | 统一入口：路由转发、JWT 鉴权过滤器、黑名单过滤、请求体缓存、请求大小限制、自研令牌桶限流、Swagger 聚合 |
| pmhub-auth | `pmhub-auth` | 6800 | 登录 / 登出 / 刷新 / 注册，登录多层限流与账号锁定，登录态写入 Redis |
| pmhub-system | `pmhub-modules/pmhub-system` | 6801 | 用户、角色、部门、岗位、菜单、字典、参数、公告、操作日志、登录日志、个人中心、文件上传下载 |
| pmhub-project | `pmhub-modules/pmhub-project` | 6806 | 项目、阶段、任务、成员、动态、文件版本、台账、预算、费用、评审、成果、变更、驾驶舱、任务提醒；测试管理（用例 / 计划 / 报告）；预警定时任务 |
| pmhub-workflow | `pmhub-modules/pmhub-workflow` | 6808 | 项目申报、自研审批状态机、审批流配置、审批轨迹、变更生效、通知 Outbox（邮件 / 企业微信 / 日志）、补偿定时任务 |
| pmhub-monitor | `pmhub-monitor` | 6888 | Spring Boot Admin 监控中心，纳管各服务 Actuator 实例与实时日志，监控大屏与告警 |

## 工程结构

```text
pmhub/
├── pmhub-gateway/          # 网关服务（JWT 鉴权、限流、路由）
├── pmhub-auth/             # 认证服务（登录 / 登出 / 刷新 / 注册）
├── pmhub-base/             # 公共基础模块
│   ├── pmhub-base-core     # 通用返回体、异常、常量、工具
│   ├── pmhub-base-datasource
│   ├── pmhub-base-security
│   ├── pmhub-base-sensitive
│   └── pmhub-base-swagger
├── pmhub-api/              # 跨服务 Feign 接口与 DTO
│   ├── pmhub-api-system    # 用户、日志 Feign
│   └── pmhub-api-workflow  # 审批、部署、通知、流程 Feign
├── pmhub-modules/
│   ├── pmhub-system/       # 系统管理服务
│   ├── pmhub-project/      # 项目管理服务（含测试管理）
│   └── pmhub-workflow/     # 审批流与通知服务
├── pmhub-monitor/          # 监控中心与告警
├── pmhub-web/              # React 前端
├── sql/                    # 建库建表脚本、Nacos 配置导出、演示数据与增量脚本
├── docker/                 # 历史 Docker 编排与运维脚本（本地开发可不使用）
├── docs/                   # 设计文档、任务清单、架构图与界面截图
└── AGENTS.md               # 仓库编码与交付规范
```

## 数据库

| 库 | 归属服务 | 主要表 |
| --- | --- | --- |
| `pmhub-system` | pmhub-system | sys_user、sys_role、sys_menu、sys_dept、sys_post、sys_dict_*、sys_config、sys_notice、sys_oper_log、sys_logininfor |
| `pmhub-project` | pmhub-project | pmhub_project / stage / task / member / file / log / collection / ledger / budget / expense / review / achievement / change，以及测试管理 `tc_*`、异步任务表 |
| `pmhub-workflow` | pmhub-workflow | 申报单、审批节点、审批流配置、通知 Outbox、落地补偿任务、变更记录，以及 workflow 侧异步任务表 |
| `nacos_config` | Nacos | Nacos 自身配置库，由 `sql/pmhub_nacos.sql` 初始化 |

## 本地启动

### 前置环境

- JDK 17、Maven 3.9+、Node 18+
- MySQL 8、Redis、Nacos 已在本机运行

### 1. 初始化数据库

按顺序导入 `sql/` 下脚本：

1. 主表脚本：`pmhub-system.sql`、`pmhub-project.sql`、`pmhub-workflow.sql`、`pmhub-approval.sql`、`pmhub-notify-outbox.sql`
2. 测试管理：`2026-11-27-test-module.sql`
3. 演示数据（可选）：`2026-11-26-demo-seed.sql`，配套修正 `2026-11-26-demo-fix.sql`
4. Nacos 配置：`pmhub_nacos.sql`
5. 文件中心与异步任务：
   - `2026-12-16-file-center.sql`（重建 `pmhub_project_file`、`pmhub_apply_file`）
   - `2026-12-16-async-task.sql`（创建 `pmhub_async_task`）
   - `2026-12-17-workflow-async-task.sql`（创建 workflow 侧 `pmhub_workflow_async_task`，用于申报列表异步导出）
6. 其余按日期前缀的 `2026-*.sql` 为后续增量脚本（权限、审批重构、告警、文件状态等），按需按日期顺序执行

> 注意：`2026-12-16-file-center.sql` 含 DROP 语句，会清空项目文件与申报附件表；历史物理文件需人工确认后删除，脚本仅清理数据库记录。

### 2. 启动后端

启动顺序：`pmhub-gateway` → `pmhub-auth` → `pmhub-system` → `pmhub-project` → `pmhub-workflow`（`pmhub-monitor` 可选）。

```bash
# 全量编译打包
mvn -DskipTests package

# 单模块编译（以 project 为例）
mvn -o -pl pmhub-modules/pmhub-project -am -DskipTests package
```

### 3. 启动前端

```bash
cd pmhub-web
npm install
npm run dev
```

访问 <http://localhost:8081> ，默认账号 `admin / 123456`（演示数据中的其他账号见 `sql/2026-11-26-demo-seed.sql`）。

- 前端请求统一走 `/dev-api` 前缀，由 Vite 代理到网关 `http://localhost:6880`；网关地址可用环境变量 `PMHUB_API` 覆盖。
- `.env.development` 中 `VITE_USE_MOCK=false`，默认连接真实后端；需要纯前端演示时改为 `true`。

### 4. 冒烟验证链路

```text
POST /auth/login
→ GET  /system/user/getInfo
→ POST /project/list
→ POST /project/task/list
→ GET  /workflow/apply/page
```

### 5. 文件中心说明

- 项目文件与申报附件统一使用 `FileStorage` 本地存储，默认根目录为 `pmhub.file.root`（未配置时复用 `pmhub.profile`，Windows 本地为 `C:/data/uploadPath`）；物理文件名使用 UUID，数据库保存原始文件名与 `storage_key`。
- 上传限制：单文件 50MB、单请求 100MB；允许扩展名由 `pmhub.file.allowed-extensions` 控制，默认与 `MimeTypeUtils.DEFAULT_ALLOWED_EXTENSION` 一致。
- 项目文件按 `pmhub_project_member` 严格校验可见性；申报附件按申报参与人 / 未绑定上传人隔离。
- 异步任务结果保留 24 小时，下载成功后立即逻辑删除结果记录并清理物理文件；`pmhub-project` 与 `pmhub-workflow` 各自有独立异步任务表，前端任务中心统一聚合展示。
- 系统管理导出保留同步导出，单次上限 5000 行，超出需缩小筛选范围；系统通用上传 / 下载同样走 `FileStorage`，不再返回 `127.0.0.1:6801` 直连地址。

## 核心设计

- **鉴权链路**：网关 `AuthFilter` 校验 JWT 签名，并检查 Redis 中 `login_tokens:*` 会话是否存在；白名单在 Nacos 的 `pmhub-gateway-dev.yml` 中配置。
- **内部调用**：业务服务间走 OpenFeign；内部接口通过 `@InnerAuth` + 请求头 `FROM_SOURCE=inner` 校验，防止外部绕过网关直连。
- **审批流**：自研状态机 `ApplyStateMachine`，覆盖草稿、待审、驳回、通过、撤回等状态迁移，不依赖 Flowable。
- **审批落地解耦**：申报审批与项目立项解耦，申报侧通过独立投递表可靠投递，项目侧用补偿任务表负责失败重试与人工兜底，均以 `apply_id` 唯一索引保证幂等。
- **通知投递**：Outbox 模式，`NotifyOutboxJob` 定时补偿投递；失败按最大重试次数重投，支持人工重发。邮件、企业微信通过 `AlertChannel` / 通知通道策略扩展。
- **网关限流**：自研令牌桶 `GatewayRateLimitFilter` + Redis Lua 原子扣减，阈值配置在 Nacos `security.rate-limit`，支持动态刷新。
- **监控告警**：`pmhub-monitor` 独立实时采样评估并发送告警（企业微信 / 邮箱），告警落库并支持活动告警、历史告警和通知闭环。
- **项目完成度**：项目列表、台账、概览统一按工作项完成率计算，无工作项时为 0%。
- **前端数据层**：页面只依赖 `src/api/*`，真实接口经 `src/lib/backendAdapter.js` 适配为页面契约；分页统一 `{ list, total }`。

## 测试与构建

```bash
# 后端单元测试（各业务模块含 Mockito 单测）
mvn test

# 后端打包
mvn -DskipTests package

# 前端构建
cd pmhub-web && npm run build

# 前端 UI 走查（可选）
cd pmhub-web && npm run audit:ui
```

## 界面预览

### 工作台

聚合在研项目、待办审批、到期 / 逾期提醒、待处理任务与最新申报，作为登录后的统一入口。

![工作台](docs/screenshots/workbench.png)

### 项目管理

按「全部 / 进行中 / 已结项 / 已终止」组织项目列表，展示负责人、所属部门、起止时间、项目进度、工作项数量与逾期标记，支持搜索、筛选、排序与导出。

![项目管理](docs/screenshots/projects.png)

### 申报审批

覆盖我的申报、待审批、审批类型管理、通知发件箱与投递任务，支持按类型、状态、关键词筛选和导出申报记录。

![申报审批](docs/screenshots/apply-records.png)

### 测试管理

独立顶层应用，提供用例库、功能模块分组、用例优先级 / 类型管理、导入导出与测试计划、测试报告。

![测试管理](docs/screenshots/test-cases.png)

### 文件管理中心

统一查看系统内落盘文件，按项目文件、申报附件、系统文件分类统计，支持按上传人、时间、状态筛选，查看详情、下载与跳转业务页面。

![文件管理中心](docs/screenshots/file-center.png)

### 运行与业务监控

实时展示服务在线状态、实例接入情况、JVM 堆内存、CPU、业务线程池状态与队列水位，支持 15 秒自动刷新，并可下钻到服务与实例详情。

![监控中心](docs/screenshots/monitor-center.png)

> 更多设计稿与历史截图见 `docs/`、`docs/screenshots/` 目录。

## 已知遗留与注意事项

- `pmhub-gen`（代码生成）、`pmhub-job`（定时任务）模块已从工程删除，但 Nacos 中 `/gen/**`、`/schedule/**` 失效路由及 `pmhub-gen`、`pmhub-job`、`pmhub-seata` 库与各库 `undo_log` 表仍为历史遗留。
- Sentinel starter 仍残留在部分模块 pom 中；网关限流已改为自研实现，Sentinel Dashboard 未纳入编排。
- `docker/` 下保留了历史镜像数据、Prometheus / Grafana / SkyWalking 相关配置与压测脚本，当前本地运行不依赖。
- workflow 库残留历史 Flowable / Activiti 表（`ACT_*`、`FLW_*`），代码已不再使用。
- 前端 `http.js` 仍保留 mock 分支，由 `VITE_USE_MOCK` 控制；构建前需确认已关闭。
- Nacos 配置中的数据库口令、Redis 口令等均为本地开发默认值，请勿直接用于生产环境。
- 前端开发模式接口统一经 Vite 代理到网关；生产部署需自行配置反向代理与 `.env.production`。

## 后续规划

- 规划新增 Agent 服务，其职责、接口边界与技术选型待定。
- 文件存储计划抽象 `FileStorage` 接口，默认本地实现，预留 MinIO / S3 可切换实现。
- 监控方案待定：不引入 Prometheus / Grafana，评估由自研前端页面直接读取各服务 Actuator 暴露的数据。

## 开发规范

编码与交付约定见仓库根目录 [AGENTS.md](AGENTS.md)（强制规范）。

## 许可证

本项目采用 MIT 许可证，详见 [LICENSE](LICENSE)。