# PMHub 文件上传 / 导入导出 / 异步任务统一重构设计方案



* 日期：2026-12-21

* 适用范围：`pmhub-base`、`pmhub-api`、`pmhub-system`、`pmhub-project`、`pmhub-workflow`、`pmhub-web`

* 状态：方案评审稿（未开始改代码）

* 约束：线上只执行数据库层 SQL 脚本；代码改动本地完成编译、单测、前端构建与浏览器验证后再交付



***

## 1. 背景与目标

### 1.1 现状问题



1. **两套上传存储链路并存**：*新链路走&#x20;*`FileStorage`*（*`LocalFileStorage`，key 形如 `bizDir/yyyyMM/uuid.ext`），旧工具类 `FileUploadUtils` 仍被申报附件校验引用；旧头像上传（`SysProfileController.avatar` → `PmhubConfig.getAvatarPath()`）前端已无调用，是死代码。

2. **三个服务存储根目录不一致**：`pmhub-project` 配的是 `${user.dir}/upload`，`pmhub-workflow` 是 `${pmhub.profile:/data/uploadPath}`，`pmhub-system` 走 Nacos 默认值。文件中心在 system 侧按 `storageKey` 读盘，跨服务文件的物理位置对不上。

3. **两套异步任务框架重复**：project 有完整状态机 / 去重 / 过期清理 / 启动恢复；workflow 另起一套表、Service、Controller，字段缺 `project_id / param_hash / error_file_id / create_by / update_by`，`task_no` 无唯一键，没有去重。

4. **任务中心前端硬拼**：`AsyncTaskDrawer.jsx` 并行调 `/project/async-task/page` 和 `/workflow/async-task/page` 各 `pageSize=1000`，内存合并后本地分页，2 秒轮询。

5. **同步导出遗留**：system 8 个列表导出（用户 / 角色 / 参数配置 / 字典类型 / 字典数据 / 岗位 / 操作日志 / 登录日志）仍是同步 `ExcelUtil.exportExcel(response, ...)` + `ExportLimitUtils` 5000 行硬限制；`ProjectLedgerController.export` 同步接口已无前端使用。

6. **死代码与旧工具类**：`ExcelUtils`（Hutool 版）、`ZipDownloadUtil`、`ProjectTaskServiceImpl.downloadTaskTemplate`、`FileUploadUtils`、`PmhubConfig.getAvatarPath()`、`updateUserAvatar` 链路。

7. **缺少进度反馈**：导出 / 导入任务只有 PENDING/RUNNING/SUCCESS 状态，看不到百分比；下载用 fetch + blob 拿不到进度。

8. **文件注册是同步旁路**：上传后通过 Feign 调 `FileCenterFeignService.register` 登记 `sys_file_record`，失败只能吞掉或让上传失败。

9. **异步线程链路信息不完整**：`SecurityContextHolder` 靠手工快照传递，但两个线程池都没有 `TaskDecorator`，`MDC` 的 `traceId` 实际没有传到异步线程（与 `FeignRequestInterceptor` 注释描述不一致）。

### 1.2 重构目标



1. 统一文件存储根目录、上传校验、下载响应契约；清理所有死代码（含头像上传）。

2. 抽出一套公共异步任务内核（状态机、去重、结果文件、过期销毁、启动恢复、进度），三服务共用实现、各用各库表。

3. system 接入异步任务框架；8 类系统导出迁移为异步；下线同步导出口；删除 `ExportLimitUtils`。

4. 任务中心由 system 通过 Feign 内部聚合一期（project 补 `pmhub-api-project` 模块，workflow 在 `pmhub-api-workflow` 新增任务查询 Feign），前端只调一个接口；**任务中心改为系统管理下的独立页面**（按业务分类展示 + 汇总统计 + 删除按钮），删除 Topbar / Apply 的旧入口与 `AsyncTaskDrawer` 抽屉。

5. 上传登记改为旁路最终一致：上传一定成功，登记失败可重试并在前端展示状态。

6. 导入、导出、上传、下载均提供进度条（导入 / 导出用 Redis Bitmap 记真实进度；上传 / 下载用 XHR 流式进度）。

### 1.3 非目标



* 不做下载防重（下载是幂等读，仅保留 "下载即销毁" 的原子条件更新）。

* 不做上传任务去重（上传仅前端按钮防抖）。

* 不引入 MQ、Seata、ES。

* 不迁移历史 `C:\pmhub\upload` 以外的历史数据；不修改已上线的旧同步导出 URL 路径（URL 保留，语义改为创建任务）。

* 一期只做本地存储 + `FileStorage` 抽象，MinIO/OSS 留接口。



***

## 2. 现状勘察结论（事实基线）

### 2.1 服务与端口



| 服务             | 端口   | 数据库            | 说明                                                                 |
| -------------- | ---- | -------------- | ------------------------------------------------------------------ |
| pmhub-gateway  | 6880 | -              | 统一入口，`RequestSizeLimitFilter`：multipart 100MB / JSON 2MB / URL 8KB |
| pmhub-auth     | 6800 | -              | 登录认证                                                               |
| pmhub-system   | 6801 | pmhub-system   | `sys_file_record`、`sys_async_task`（新建）                             |
| pmhub-project  | 6806 | pmhub-project  | `pmhub_project_file`、`pmhub_async_task`                            |
| pmhub-workflow | 6808 | pmhub-workflow | `pmhub_apply_file`、`pmhub_workflow_async_task`                     |

### 2.2 文件功能使用范围与实现位置



| 功能                             | 入口                                                                                                              | 实现                                                                        | 表                      |
| ------------------------------ | --------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------- | ---------------------- |
| 项目文件（上传 / 版本 / 改名 / 批量 zip 下载） | `ProjectFileController` `/project/file/*`                                                                       | `ProjectFileServiceImpl`、`ProjectFileAccessGuard`                         | `pmhub_project_file`   |
| 申报附件（先传后绑）                     | `ApplyFileController` `/workflow/apply/file/*`                                                                  | `ApplyFileService`                                                        | `pmhub_apply_file`     |
| 系统通用文件                         | `FileController` `/system/file/upload\|uploads\|download\|download/resource`                                    | `SysFileRecordService`                                                    | `sys_file_record`      |
| 文件管理中心                         | `FileCenterController` `/system/file-center/page\|uploaders\|download/{id}\|inner/register\|inner/remove`       | `SysFileRecordService`                                                    | `sys_file_record`      |
| 旧头像上传（死代码）                     | `SysProfileController.avatar` `/system/user/profile/avatar`                                                     | `FileUploadUtils.upload` → `PmhubConfig.getAvatarPath()`                  | `sys_user.avatar`（保留列） |
| 模板下载                           | `/project/task/downloadTaskTemplate`、`/project/task/file/downloadTemplate`、`/project/test/case/import/template` | `ProjectTaskController` / `ProjectTaskServiceImpl` / `TestCaseController` | -                      |
| 异步导出 / 导入                      | `/project/async-task/*`、`/workflow/async-task/*`                                                                | 各服务异步任务实现                                                                 | 见 2.3                  |
| 同步导出（待迁移）                      | system 8 个 `POST .../export`、`ProjectLedgerController.export`                                                   | `ExportLimitUtils` + `ExcelUtil`                                          | -                      |

### 2.3 现有异步任务实现

**project**



* 表：`pmhub_async_task`（`id`、`task_no` 唯一、`user_id`、`project_id`、`biz_type`、`task_name`、`status`、`total_count`、`success_count`、`fail_count`、`query_params`、`param_hash`、`result_file_id`、`error_file_id`、`error_message`、`result_expire_time`、`download_time`、`destroy_time`、`destroyed`、`start_time`、`finish_time`、`deleted`、`create_by`、`create_time`、`update_by`、`update_time`）

* 实现：`async/AsyncTaskServiceImpl`（状态机 PENDING/RUNNING/SUCCESS/PARTIAL/FAILED，同用户 + bizType + paramHash 用普通索引查重；`pmhubIoExecutor` core2/max4/queue100；`@Scheduled(cron="0 17 * * * ?")` 清理过期结果；`ApplicationReadyEvent` 把残留 RUNNING 标 FAILED）

* 业务类型：`PROJECT_EXPORT`、`TASK_EXPORT_ALL`、`TASK_EXPORT_SELECTED`、`TASK_IMPORT`、`LEDGER_EXPORT`、`TEST_CASE_EXPORT`、`TEST_CASE_IMPORT`、`TEST_PLAN_CASE_EXPORT`、`TEST_REPORT_EXPORT`

* 执行器：`ProjectExportAsyncExecutor`、`TaskExportAsyncExecutor`、`TaskImportAsyncExecutor`、`LedgerExportAsyncExecutor`、`TestCaseExportAsyncExecutor`、`TestCaseImportAsyncExecutor`、`PlanCaseExportAsyncExecutor`、`ReportExportAsyncExecutor`；结果文件为 `ProjectFile(type=async_result)`；下载 `/project/async-task/result/{taskId}` 成功后立即删物理文件 + 逻辑删文件表 + 任务 `destroyed=1`

**workflow**



* 表：`pmhub_workflow_async_task`（缺 `project_id / param_hash / error_file_id / create_by / update_by`，`task_no` 无唯一键）

* 实现：`async/WorkflowAsyncTaskService`、`WorkflowAsyncExecutorConfig`（`workflowIoExecutor` core1/max2/queue50）、`WorkflowAsyncTaskController` `/workflow/async-task/apply/export|page|result/{taskId}`，仅 `APPLY_EXPORT`；无去重、无详情接口；`@Scheduled(cron="0 23 * * * ?")` 清理；结果文件落 `pmhub_apply_file`

**前端**



* `components/AsyncTaskDrawer.jsx`：并行拉两服务 `pageSize=1000`，内存合并排序 + 本地分页，2 秒轮询；`asyncTaskResultApi(taskId, service)` 按 `service` 选择下载路径；实例在 `layout/Topbar.jsx` 和 `pages/Apply.jsx`（重构后删除该组件与两处入口，改为系统管理下的独立任务中心页面）

### 2.4 存储与上传 / 下载基础



* `pmhub-base-core/.../core/storage/`：`FileStorage`、`LocalFileStorage`、`FileStorageProperties`、`StoreFileRequest`、`StoredFile`；root = `${pmhub.file.root:${pmhub.profile:/data/uploadPath}}`

* 工具类：`FileUploadUtils`（仅 `ApplyFileService.assertAllowed` 引用）、`FileUtils`、`FileNameSanitizer`、`MimeTypeUtils`（`DEFAULT_ALLOWED_EXTENSION`）、`ExcelUtil`、`ExcelUtils`（死）、`ZipDownloadUtil`（死）、`ExportLimitUtils`（8 个 system 同步导出引用）

* 网关：`RequestSizeLimitFilter`（multipart 100MB、JSON 2MB、URL 8KB，超限 413/414）；`AuthFilter` 会移除外部请求的 `from-source` 头

* 异常：`GlobalExceptionHandler` 已有 `MaxUploadSizeExceededException`、`MultipartException`、`InvalidExtensionException`/`FileUploadException` 分支

* 配置：project `application.yml` `pmhub.file.root: ${user.dir}/upload`、`result-retention-hours: 24`、22 个白名单扩展名；workflow `pmhub.file.root: ${pmhub.profile:/data/uploadPath}`；system 无 application.yml，走 Nacos 共享配置 `pmhub.profile: /data/uploadPath`

### 2.5 前端现状



* `lib/http.js`：自封装 fetch（blob 分支识别 JSON 错误，60s 超时）；`upload` 用 XHR + FormData + `upload.onprogress`

* `lib/download.js`：`downloadBlob` / `downloadFromApi` / `downloadCsv`

* `lib/fileRules.js`：50MB、accept、`PROJECT_FILE_CATEGORIES`

* `components/file/`：`FileUpload`、`FileList`、`VersionModal`、`ExportButton`、`ImportButton`

* 导出调用点：`Users.jsx`、`Roles.jsx`、`SystemSettings.jsx` 用 `downloadFromApi(同步导出Api)`；`Ledger.jsx`、`CaseLibrary.jsx`、`PlanDetail.jsx`、`ReportDetail.jsx`、`Apply.jsx` 已走异步任务



***

## 3. 总体架构（重构后）



```
┌───────────────────────────── pmhub-web ─────────────────────────────┐
│  FileUpload(进度)   FileList(登记状态+重试)   ExportButton/ImportButton(进度)  │
│  AsyncTaskDrawer → 只调 POST /system/async-task/page + 按 source 下载 │
└───────────────┬─────────────────────────────────────────────────────┘
                │ /dev-api → gateway(6880)
   ┌────────────┼──────────────────────┬─────────────────────────┐
   ▼            ▼                      ▼                         ▼
system(6801)  project(6806)         workflow(6808)           base-core
├ SysAsyncTaskController(聚合page)   │  AsyncTaskController     ├ AsyncTaskEngine (SPI)
│   ├ 本地 sys_async_task            │   ├ /inner/page          ├ AsyncTaskStore
│   ├ Feign→ProjectAsyncTaskFeign    │   └ /result/{id}         ├ AsyncTaskResultFileStore
│   └ Feign→WorkflowAsyncTaskFeign   │  ProjectAsyncTaskStore   ├ ProgressReporter(Redis Bitmap)
├ SysExportHandler(8类异步导出)      │  ProjectAsyncResultFile  ├ DownloadWriter / UploadValidator
├ SysFileRecordService(文件中心)     │  FileRegisterRetryJob    ├ SecurityContext snapshot + MDC
└ SysAsyncTaskStore/ResultFileStore └ ...                     └ ...
        ▲          ▲
        │ Feign    │ Feign (FileCenterFeignService.register，失败重试)
        └─── project / workflow 异步任务创建/更新/结果都在各自库 ───┘
```

关键原则：



1. 任务元数据 / 状态归属各自业务库，不集中迁到 system；system 只做聚合查询入口。

2. 文件实体存储统一到 `${pmhub.profile:/data/uploadPath}`，三服务挂同一共享卷；key 仍为相对路径 `bizDir/yyyyMM/uuid.ext`。

3. 文件台账（`sys_file_record`）保留统一注册，但改为旁路最终一致，与任务中心解耦。

4. 下载始终由源服务（文件所在服务）完成，不通过 Feign 代理大文件流。



***

## 4. 重构方向一：统一异步任务框架

### 4.1 公共内核（base-core `core.async`）



| 类                                                                            | 职责                                                                                                                                                               |
| ---------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `AsyncTaskStatusEnum`                                                        | `PENDING / RUNNING / SUCCESS / PARTIAL / FAILED`，统一 `statusName`                                                                                                 |
| `AsyncTaskContext`                                                           | `taskId`、`userId`、`bizType`、`queryParams` 及上下文快照                                                                                                                 |
| `AsyncTaskExecutionResult`                                                   | 执行结果（success/fail 计数、结果文件名、resultFileId/errorFileId、errorMessage）                                                                                                |
| `AsyncTaskHandler`                                                           | `bizType()` + `execute(AsyncTaskContext)`；各业务执行器实现此接口                                                                                                            |
| `AsyncTaskStore`                                                             | SPI：`insert`、`findRunningByDedupKey`、`findByDedupKey`、`markRunning`、`finish`、`page`、`listExpired`、`recoverStuckRunning`、`attachResult`、`destroy`、`clearDedupKey` |
| `AsyncTaskResultFileStore`                                                   | SPI：`save(taskId, fileName, bizDir, stream)` → `fileId`；`open(taskId)` → 流；`delete(taskId)`                                                                      |
| `AsyncTaskEngine`                                                            | 唯一调度入口：`submit(handler, request)`、去重（Redis SETNX + 唯一索引）、线程池执行、上下文快照 / 恢复、进度、结果文件过期 / 销毁、定时清理、启动恢复                                                               |
| `AsyncTaskPageResult`                                                        | 统一分页返回 `{ list, total }`                                                                                                                                         |
| `AsyncTaskInnerQuery / AsyncTaskInnerItem / AsyncTaskInnerPage`              | 跨服务内部接口 DTO（供 `pmhub-api-project` / `pmhub-api-workflow` /system 共用）                                                                                             |
| `ProgressReporter` / `RedisBitmapProgressReporter` / `LocalProgressReporter` | 进度抽象与实现（详见第 6 节）                                                                                                                                                 |

### 4.2 任务表统一模型

三张表字段一致（表名各自库不同）：



```
id                  VARCHAR(32)   PK  (ASSIGN_UUID)
user_id             BIGINT        NOT NULL
project_id          VARCHAR(64)   NULL
biz_type            VARCHAR(64)   NOT NULL
task_name           VARCHAR(200)  NOT NULL
status              VARCHAR(20)   NOT NULL
total_count         INT           NULL
success_count       INT           NULL
fail_count          INT           NULL
query_params        TEXT          NULL
dedup_key           VARCHAR(64)   NULL     -- 运行中去重键，终态置 NULL
result_file_id      VARCHAR(64)   NULL
error_file_id       VARCHAR(64)   NULL
error_message       VARCHAR(2000) NULL
result_expire_time  DATETIME      NULL
download_time       DATETIME      NULL
destroy_time        DATETIME      NULL
destroyed           TINYINT       NOT NULL DEFAULT 0
start_time          DATETIME      NULL
finish_time         DATETIME      NULL
deleted             TINYINT       NOT NULL DEFAULT 0
create_by           VARCHAR(64)   NULL
create_time         DATETIME      NOT NULL
update_by           VARCHAR(64)   NULL
update_time         DATETIME      NULL
UNIQUE KEY uk_dedup_key (dedup_key)
KEY idx_user_time (user_id, create_time)
```

**字段取舍（已确认）**



* **删除&#x20;**`task_no`：任务编号不再保留，不建 `uk_task_no`；workflow 结果文件名由 `taskName + "_" + taskNo + ".xlsx"` 改为 `taskName + "_" + taskId 前 8 位`。

* **不保留&#x20;**`param_hash`**（幂等指纹）**：不存历史参数指纹，去重只依赖运行中有效的 `dedup_key`，终态即置 `NULL`。

* `id`（taskId）承担主键、接口路径、前端 key、进度 bitmap key、结果文件归属。

### 4.3 去重设计（最终版）



1. **去重键计算**（`AsyncTaskEngine` 统一实现，不下放业务）：

   `dedupKey = sha256(userId + ":" + bizType + ":" + canonicalParamsJson)`

* `canonicalParamsJson`：去掉 `pageNum/pageSize` 和空值，Map 按 key 排序（`TreeMap` 或序列化开启 `MapSortField`），同一组参数必须得到同一个 hash；

* `userId`、`bizType` 参与 hash，所以不同用户、不同业务天然不碰撞。

1. **提交时序**：


   1. 计算 `dedupKey`；
   2. Redis：`SET pmhub:task:dedup:{dedupKey} {taskId} NX EX 1800`，把 Redis 作为重复提交快速拦截层；
      - 成功：说明没有同任务正在提交，继续查库、插入任务；
      - 失败：说明同任务已占位，直接抛出“相同任务正在处理中，请稍后查看任务中心”，不再查库或创建任务；
      - Redis 异常：不当作重复提交，跳过 Redis 降级到数据库查重与唯一索引兜底。
   3. 查库：`select ... where dedup_key = ? and deleted = 0`；若查到运行中任务，释放本次 Redis 占位并抛出重复提交提示；
   4. 查不到 → `insert`（`dedup_key = dedupKey`）；若捕获 `DuplicateKeyException`（`uk_dedup_key`），释放本次 Redis 占位并抛出重复提交提示；
   5. 其他落库异常或任务调度失败：释放 Redis 占位并向上抛错。

2. **终态释放**：

* 更新 `status / finish_time` 的同一条 SQL 把 `dedup_key = NULL`；
* 普通 `DEL` 删除 Redis 防重 key（不再做 Lua 比较 value；即使极端情况下误删，下一次提交也会被数据库去重拦住）；
* 启动恢复把残留 RUNNING 标 FAILED 时同样置 `dedup_key = NULL` 并清理 Redis key。

3. **容错**：

* Redis 不可用：跳过 Redis 步骤，直接查库 + 插入，依赖 `uk_dedup_key` 唯一索引兜底（异常日志记录）；
* Redis key TTL 默认 30 分钟，作为服务异常退出时残留 key 的自动过期兜底；
* 注意 MySQL 不支持部分唯一索引，靠 `dedup_key` 终态置 `NULL` 实现 “仅运行中唯一”（唯一索引允许多个 `NULL`）。

4. **接口返回**：正常创建的任务返回 `reused=false`；重复提交由后端抛出统一提示，由请求层统一 toast 展示。

2. **各服务适配**：

* project：删除现有 `paramHash` 相关计算 / 查询，改为调用 Engine；`AsyncTaskServiceImpl` 保留 submit\* 业务方法，内部委托 Engine；

* workflow：补齐去重（原实现没有）；`ApplyExportHandler` 实现 `AsyncTaskHandler`；

* system：`SystemExportHandler` 实现 `AsyncTaskHandler`，同样走去重。

1. **上传 / 下载不参与任务去重**：

* 上传：仅前端按钮禁用 + 提交中状态防双击，不建任务、不写 Redis 去重键；

* 下载：不做防重；保留 “下载即销毁” 的原子更新 `UPDATE ... SET destroyed=1, download_time=NOW() WHERE id=? AND destroyed=0`，影响行数 = 1 才删物理文件。

### 4.4 异步执行与上下文传递



* 线程池：project `pmhubIoExecutor`（core2/max4/queue100）、workflow `workflowIoExecutor`（core1/max2/queue50）、system 新增 `systemIoExecutor`（core2/max4/queue100），统一 `CallerRunsPolicy` 与优雅停机；

* 提交线程快照：`SecurityContextHolder.getLocalMap()` 拷贝 `HashMap` + `MDC.getCopyOfContextMap()`；执行线程 `SecurityContextHolder.setLocalMap(ctx)`、`MDC.setContextMap(mdc)`，`finally` 里 `SecurityContextHolder.remove()` + `MDC.clear()`；

* `FeignRequestInterceptor` 保持对 `RequestContextHolder` 判空，优先从 `MDC` 取 `traceId`；异步线程里发起的远程调用走 `@InnerAuth` + 显式 `from-source` 头，不依赖用户 token；

* 这一套收敛到 Engine 内部，业务 Handler 不感知；补单测覆盖 “上下文为空”“线程复用不串号” 两个场景。

### 4.5 结果文件、过期与销毁



* `AsyncTaskResultFileStore.save`：写统一存储 + 登记业务文件表（project → `pmhub_project_file` type=async\_result；workflow → `pmhub_apply_file` bizType=async\_result；system → `sys_file_record` fileType=ASYNC\_RESULT）；

* 过期时间统一读 `FileStorageProperties.resultRetentionHours`（默认 24），不再重复 `@Value` 注入；

* 各服务定时清理（保留错峰：project `0 17 * * * ?`、workflow `0 23 * * * ?`、system 新增 `0 37 * * * ?`）：清理过期且未下载的结果文件，条件更新保证并发安全；

* 下载接口：校验归属 → `open` → `DownloadWriter` 写响应 → 写成功后调用 `destroy`（删物理文件 + 逻辑删业务文件表 + 任务 `destroyed=1`）；写流异常（客户端断开 / 取消）不销毁；

* 重复下载返回统一提示 “文件已被下载或已过期”。

### 4.6 任务中心：system 聚合 + Feign 内部调用

**新增&#x20;**`pmhub-api-project`**&#x20;模块**



* `pmhub-api/pom.xml` 增加 `<module>pmhub-api-project</module>`；根 `pom.xml` dependencyManagement 增加 `pmhub-api-project`

* `pmhub-api-project/pom.xml`

* `ProjectAsyncTaskFeignService`：`@FeignClient(contextId="projectAsyncTaskFeignService", value="pmhub-project", fallbackFactory=...)`，方法 `@PostMapping("/project/async-task/inner/page") R<AsyncTaskInnerPage> innerPage(@RequestBody AsyncTaskInnerQuery query, @RequestHeader(SecurityConstants.FROM_SOURCE) String source)`

* `factory/ProjectAsyncTaskFeignFallbackFactory`

`pmhub-api-workflow`**&#x20;新增**



* `AsyncTaskFeignService`：调 `POST /workflow/async-task/inner/page`

* `factory/AsyncTaskFeignFallbackFactory`

**project /workflow 新增内部接口**



* project：`AsyncTaskController` 增加 `@InnerAuth @PostMapping("/inner/page")`；入参 `AsyncTaskInnerQuery`（`userId`、`pageNum`、`pageSize`、`bizType`、`status`）；按 `userId` 查本库任务并附带进度

* workflow：`WorkflowAsyncTaskController` 增加同样内部接口

* **安全**：内部接口用 `@InnerAuth` 校验 `from-source`，网关 `AuthFilter` 已移除外部请求的 `from-source`；另建议网关显式拒绝外部访问 `/inner/**` 路径

* **用户隔离**：内部接口没有登录态，`userId` 必须由 system 从自己的登录上下文 `SecurityContextHolder.getUserId()` 取出后放进 `AsyncTaskInnerQuery`，不能接受前端传入的 userId

**system 聚合**



* `SysAsyncTaskController`：


  * `POST /system/async-task/page`：入参 `{ pageNum, pageSize, category?, bizType?, status? }`；system 取当前 userId；并行调本地 `SysAsyncTaskStore.page` + `ProjectAsyncTaskFeignService.innerPage` + `AsyncTaskFeignService.innerPage`（`CompletableFuture` + 独立线程 / Feign 短超时：connect 1s、read 2s）；合并按 `createTime desc, id desc` 排序；各自的返回统一为 `{ list, total }`；合并分页策略：各源取前 `pageNum * pageSize` 条 → 合并排序 → 切片 → `total` 为三源 total 之和；单源失败时返回其余两源，并在返回体 `degradedSources` 中标注失败来源（前端提示 “xx 服务暂不可用”）

  * `GET /system/async-task/summary`：当前用户任务按业务分类汇总 `{ total, running, success, failed, byCategory: [{ category, categoryName, total, running, success, failed }] }`；由 `TaskCenterService` 并行调三源 inner summary 接口合并

  * `DELETE /system/async-task/{source}/{taskId}`：删除任务（`source ∈ project|workflow|system`）。`source=system` 走本地，`source=project|workflow` 通过 Feign 调对方 inner delete（传当前登录 userId）；只允许删除属于当前用户且已终态（SUCCESS/PARTIAL/FAILED）的任务；运行中（PENDING/RUNNING）返回“任务进行中，暂不能删除”；删除动作：清理未下载的结果文件（物理文件 + 业务文件表逻辑删）→ 清理进度 Redis key → 逻辑删任务（`deleted=1`）

  * `GET /system/async-task/result/{taskId}`：system 自己的结果下载（同样走 `DownloadWriter` + 下载即销毁）

* `TaskCenterService`（system）：封装三路并行查询/汇总、合并逻辑与删除分发

* 业务分类（`category`，由 `bizType` 映射，三服务统一枚举）：

  * `PROJECT_MANAGE` 项目管理（`PROJECT_EXPORT`，项目列表导出）

  * `PROJECT_TASK` 项目任务（`TASK_EXPORT_ALL`、`TASK_EXPORT_SELECTED`、`TASK_IMPORT`）

  * `PROJECT_LEDGER` 项目台账（`LEDGER_EXPORT`）

  * `TEST_MANAGE` 测试管理（`TEST_CASE_EXPORT`、`TEST_CASE_IMPORT`、`TEST_PLAN_CASE_EXPORT`、`TEST_REPORT_EXPORT`）

  * `WORKFLOW_APPLY` 申报审批（`APPLY_EXPORT`）

  * `SYSTEM_MANAGE` 系统管理（8 个 `SYS_*_EXPORT`）

* 返回项统一字段：`{ id(taskId), source: project|workflow|system, category, categoryName, bizType, taskName, status, statusName, totalCount, successCount, failCount, errorMessage, createTime, finishTime, resultExpireTime, destroyed, canDelete, progress: { percent, processed, total, stage } }`

* 内部接口补充：project / workflow 增加 `@InnerAuth GET /xxx/async-task/inner/summary?userId=...` 与 `@InnerAuth DELETE /xxx/async-task/inner/{taskId}?userId=...`

**前端任务中心页面（替换旧入口/抽屉）**

* 新增 `src/pages/system/TaskCenter.jsx`（系统管理 → 任务中心，路由如 `/system/task-center`，在侧栏系统管理分组加菜单项，按现有路由/菜单配置方式接入）

* 顶部汇总卡片：全部任务数 / 运行中 / 成功 / 失败；下方按业务分类 Tab（全部 / 项目任务 / 项目台账 / 测试管理 / 申报审批 / 系统管理）展示各分类数量与列表

* 列表列：任务名称、来源服务、业务类型、状态徽标、进度条（运行中显示百分比，结束后显示统计 `成功/失败` 条数）、创建时间、完成时间、操作（下载、删除）

* 支持状态筛选、业务类型筛选、分页（统一调 `/system/async-task/page`）、2 秒轮询（含进度）；下载按 `item.source` 走对应服务 `/project|workflow|system/async-task/result/{id}`（XHR 带下载进度）；删除前二次确认，调 `DELETE /system/async-task/{source}/{taskId}`，运行中按钮禁用并提示；`degradedSources` 非空时页面顶部提示“xx 服务暂不可用，已展示其余任务”

* 复用现有 UI 组件/样式规范，不引入新 UI 库

* **删除旧实现**：`components/AsyncTaskDrawer.jsx` 整个文件删除；`layout/Topbar.jsx` 移除“异步任务中心”菜单项及抽屉引用；`pages/Apply.jsx` 移除内嵌的 `AsyncTaskDrawer` 实例（导出成功后提示“可在 系统管理 → 任务中心 查看进度/下载”，或保留轻量跳转链接）。旧的 `/project/async-task/page`、`/workflow/async-task/page` 保留兼容接口

**备选方案（不采用）**：任务中心直接查 system 本地表需要把三服务任务元数据都写进 system（跨库写状态）或只靠 `sys_file_record`（只有结果文件没有任务状态），改动大且一致性差；如未来任务量大，再加 `sys_async_task_index` 只读投影表做本地查询。



***

## 5. 重构方向二：统一存储 / 上传下载契约 + 清理死代码

### 5.1 统一存储根目录



* 三个服务的 `pmhub.file.root` 统一为 `${pmhub.profile:/data/uploadPath}`；`pmhub-system` 不新增本地 yml，沿用 Nacos 共享配置；

* 部署层：docker / 启动脚本给 system、project、workflow 挂同一共享卷到 `/data/uploadPath`（单机开发即同一目录）；多实例需 NFS / 共享卷，否则任务在 A 实例写、B 实例读会找不到；

* 本地迁移：现有 `C:\pmhub\upload\{async,avatar,project,system,workflow,upload}` 下旧文件整体移到新 root 对应目录，`storageKey` 是相对路径，数据库不需要改；

* `FileStorage` 抽象保留，后续切 MinIO/OSS 只替换实现；

* 白名单：以 project 现有 22 项为准对齐 `MimeTypeUtils.DEFAULT_ALLOWED_EXTENSION`，`pmhub.file.allowed-extensions` 收敛为共享配置（或仅保留代码默认值），避免三服务校验不一致。

### 5.2 统一上传校验 `UploadValidator`（base-core）



* 方法：`validate(MultipartFile file)`（空文件、大小上限 50MB、扩展名白名单、文件名清洗）与 `validateExtension(fileName, allowed)`；

* 替换引用：`FileController` 上传、`ProjectFileServiceImpl.validateUploadFile`、`ApplyFileService`（原 `FileUploadUtils.assertAllowed`）、`AsyncTaskServiceImpl` 导入文件校验（xls/xlsx/csv）；

* 校验失败抛统一异常，由 `GlobalExceptionHandler` 返回中文提示；`GlobalExceptionHandler` 移除 `InvalidExtensionException` 分支，保留 `MaxUploadSizeExceededException` / `MultipartException` 处理并核对文案与网关 413 一致。

### 5.3 统一下载契约 `DownloadWriter`（base-core）



* 方法：


  * `writeAttachment(HttpServletResponse response, InputStream in, String fileName, Long contentLength)`：默认 `application/octet-stream`、`Content-Disposition: attachment; filename*=UTF-8''...`（RFC 5987，复用 `FileUtils.setAttachmentResponseHeader` 逻辑）、设置 `Content-Length`、8KB 缓冲拷贝、flush；

  * `setDownloadHeaders(response, fileName, contentLength)`：供 EasyExcel 直接写 response 的模板下载复用；

  * 统一错误文案 “文件不存在或已被清理”（文件不存在 / 物理缺失时抛业务异常，未开始写流前处理）。

* 替换范围：`ProjectFileController`（单文件 + 批量 zip）、`ApplyFileController.download`、`FileCenterController.download`（统一 octet-stream，原按记录 contentType 输出改为附件）、`FileController.fileDownload`（新存储分支 + `resourceDownload`；旧兼容分支保留并标 `@Deprecated`）、`AsyncTaskController.downloadResult`、`WorkflowAsyncTaskController.downloadResult`、`SysAsyncTaskController.downloadResult`、`ProjectTaskServiceImpl.downloadTemplate`、`TestCaseController.downloadImportTemplate`（仅用 `setDownloadHeaders`）。

### 5.4 清理死代码（含头像上传）



| 位置                                                                                                                                          | 处理                                                        |
| ------------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------- |
| `SysProfileController.avatar`（`/system/user/profile/avatar`）及其 import                                                                       | 删除                                                        |
| `ISysUserService.updateUserAvatar`、`SysUserServiceImpl.updateUserAvatar`、`SysUserMapper.updateUserAvatar`（+ XML 如有）                         | 删除                                                        |
| `PmhubConfig.getAvatarPath()`                                                                                                               | 删除（`sys_user.avatar` 列保留不删，不影响）                           |
| 前端 `api/system.js` `avatarUploadApi`                                                                                                        | 删除（`Profile.jsx` 本来未引用）                                   |
| `base-core/utils/file/FileUploadUtils.java`                                                                                                 | 删除（引用先全部替换为 `UploadValidator`）                            |
| `base-core/exception/file/FileNameLengthLimitExceededException.java`、`FileSizeLimitExceededException.java`、`InvalidExtensionException.java` | 删除（仅被 `FileUploadUtils`/`GlobalExceptionHandler` 引用）      |
| `base-core/utils/ExcelUtils.java`（Hutool 版）                                                                                                 | 删除                                                        |
| `base-core/utils/ZipDownloadUtil.java`                                                                                                      | 删除                                                        |
| `base-core/utils/ExportLimitUtils.java`                                                                                                     | 方向三迁移完成后删除                                                |
| `ProjectTaskService.downloadTaskTemplate(response)` / `ProjectTaskServiceImpl.downloadTaskTemplate`（死方法）                                    | 删除（Controller 实际用的是 `ExcelUtil.importTemplateExcel` 动态生成） |
| `project/async/AsyncTaskFileFactory.java`、`AsyncTaskExecutionResult.java`、`AsyncTaskStatusEnum.java`                                        | 方向一迁移到 base-core 后删除                                      |

### 5.5 文件管理中心分页优化



* `SysFileRecordService.page`：由 “全量查询 + 内存过滤 / 统计 / 切片” 改为 SQL 分页 + SQL `count/sum` 聚合；

* 物理文件是否存在（`physicalExists`）只对当前页 rows 计算；按 “文件缺失” 状态筛选时走轻量查询（只取 `id + storage_key` 逐条 exists）后再分页；

* 文件中心查询显式只查 `PROJECT / APPLY / SYSTEM` 三类，排除 system 异步结果 `ASYNC_RESULT`；

* `inner/register` 幂等：按 `biz_type + biz_id` upsert，重试不会插重复台账。

### 5.6 上传登记改为旁路最终一致（保留注册）



* 业务文件表（`pmhub_project_file`、`pmhub_apply_file`）新增字段：


  * `register_status` TINYINT（0 待登记 / 1 成功 / 2 失败）

  * `register_retry_count` INT

  * `register_error` VARCHAR(500)

  * `registered_time` DATETIME

* 上传流程：落盘 + 写业务表（`register_status=0`）成功即返回，上传一定成功；随后异步 / 定时任务调用 `FileCenterFeignService.register`，成功标 1，失败 `retry_count+1` 记录错误，按指数退避重试，超过 N 次（默认 5）标 `2`；

* 提供手动重试接口：project `POST /project/file/{id}/retry-register`，workflow `POST /workflow/apply/file/{id}/retry-register`；

* 文件列表返回 `registerStatus` / `registerError`；前端 `FileList` 对 `0` 显示 “同步中”、`2` 显示 “未同步到文件中心”+“重试” 按钮；文件本身可正常预览 / 下载，不阻塞业务；

* 重试任务：project `FileRegisterRetryJob`、workflow `ApplyFileRegisterRetryJob`，定时扫描待重试 / 失败记录（每 1 分钟），按类型各自调用 `FileCenterFeignService`。



***

## 6. 进度条设计（Bitmap）

### 6.1 抽象与存储



* `ProgressReporter`（base-core）：


  * `init(String taskId, long totalUnits)`

  * `mark(String taskId, long index)`（置位）

  * `snapshot(String taskId)` → `{ processed, total, percent, stage }`

  * `setStage(String taskId, String stage)`

  * `clear(String taskId)`

* Redis 实现 `RedisBitmapProgressReporter`：


  * 位图 key：`pmhub:progress:{taskId}`，第 i 位 = 第 i 个处理单元（批次 / 分片）完成；`SETBIT key i 1` 置位，`BITCOUNT key` 取已完成数；批量置位用 pipeline 减少 RTT；

  * 总数 key：`pmhub:progress:total:{taskId}`；阶段 key：`pmhub:progress:stage:{taskId}`；

  * TTL：任务保留期 + 1 小时；任务结束 / 销毁 / 过期时 `DEL` 相关 key；

  * 多线程 / 分片并发写各自 bit，无锁、幂等（同一位重复置 1 无副作用），适合导入的多线程 / 分页场景。

* 本地降级实现 `LocalProgressReporter`：`ConcurrentHashMap`，仅无 Redis 的开发环境使用（多实例不一致，生产必须 Redis）。

### 6.2 导入 / 导出



* **导出**：先按业务查询条件 `count` 总行数（`totalUnits = ceil(total / 1000)`，每 1000 行一个 bit）；分页写 Excel（每页 500\~1000 行，`ExcelWriter` 追加写入）每写完一批 `mark`；错误报告写入可独立阶段推进；

* **导入**：EasyExcel 流式读，尽量先获取 sheet 总行数（取最后行号 / 维度），拿不到时 `total` 存预估值、进度封顶 99%，结束置 100%；每 500\~1000 行 `mark` 一次；

* **阶段**：`QUEUED`（排队）→ `PROCESSING`（执行中）→ `MERGING`（合并 / 生成结果文件）→ `DONE` / `FAILED`；

* 查询：任务分页接口返回的每条任务都带 `progress`，由各源服务从自己 Redis 读取；前端复用现有 2 秒轮询，不新增轮询接口；

* 无法预估总量时前端展示 indeterminate 进度条 + 已处理行数。

### 6.3 上传 / 下载



* **上传**：50MB 以内整文件上传，前端 `FileUpload` 直接用 XHR `upload.onprogress` 显示百分比（现状 `lib/http.js` upload 已是 XHR）；后端不需要位图；

* **下载**：`lib/http.js` 下载改用 XHR（`responseType=blob`）监听 `onprogress`；后端 `DownloadWriter` 统一输出 `Content-Length` 以支持百分比；未知长度显示 indeterminate；`lib/download.js` 提供带进度的 `downloadFromApiWithProgress`；

* **分片上传 / 断点续传（二期）**：`POST init` 返回 `uploadId + chunkSize + totalChunks`；每片 `POST chunk` 后 `SETBIT pmhub:upload:{uploadId} index 1`；进度 `BITCOUNT / totalChunks`；`merge` 前校验位图全为 1。一期不做，仅保留接口设计。



***

## 7. 重构方向三：同步导出迁移

### 7.1 迁移范围

system 8 个导出改为异步（URL 不变，语义由 “返回文件流” 改为 “创建 / 复用任务返回任务对象”，返回体包含 `taskId`、`reused`）：



* `SysUserController` `/system/user/export`

* `SysRoleController` `/system/role/export`

* `SysConfigController` `/system/config/export`

* `SysDictTypeController` `/system/dict/type/export`

* `SysDictDataController` `/system/dict/data/export`

* `SysPostController` `/system/post/export`

* `SysOperlogController` `/monitor/operlog/export`

* `SysLogininforController` `/monitor/logininfor/export`

另外：`ProjectLedgerController.export`（同步旧接口）直接删除（前端 `Ledger.jsx` 已走 `/project/async-task/ledger/export`）；`ExportLimitUtils` 删除。模板下载、用户 Excel 导入保持同步不变。

### 7.2 system 新增



* `async/export/SysExportBizTypeEnum`：8 个 bizType（如 `SYS_USER_EXPORT`、`SYS_ROLE_EXPORT`、`SYS_CONFIG_EXPORT`、`SYS_DICT_TYPE_EXPORT`、`SYS_DICT_DATA_EXPORT`、`SYS_POST_EXPORT`、`SYS_OPERLOG_EXPORT`、`SYS_LOGIN_LOG_EXPORT`）+ 中文任务名 + sheet 名；

* `async/export/SystemExportHandler`（实现 `AsyncTaskHandler`）：按 bizType 反序列化 `queryParams` 为对应查询对象（剔除分页参数）→ 分页查数据 → `ExcelUtil.exportExcel(OutputStream, list, sheetName)` 写入 `ByteArrayOutputStream`（日志类大表分页每 2000 行用 `ExcelWriter` 追加）→ `ProgressReporter.mark` → 结果通过 `SysAsyncResultFileStore` 存 `sys_file_record`（`file_type = ASYNC_RESULT`）→ 返回 `AsyncTaskExecutionResult`；

* `async/SysAsyncTask.java`、`SysAsyncTaskMapper.java`、`SysAsyncTaskStore.java`、`SysAsyncResultFileStore.java`；

* `async/SysAsyncTaskController.java`：`POST /system/async-task/page`（聚合）、`GET /system/async-task/result/{taskId}`、`GET /system/async-task/{taskId}`（详情）；

* `async/TaskCenterService.java`：三源并行聚合；

* `async/SysAsyncTaskQuery.java`。

### 7.3 控制器改动（8 个）



* 每个 `/export` 方法保留 `@RequiresPermissions("system:xxx:export")` 与 `@Log(title=..., businessType=EXPORT)`；

* 方法体改为 `AsyncTask task = asyncTaskService.submitXxx(query); return AjaxResult.success(task)`（或统一通过 Engine submit，按 bizType 注册 handler）；

* 移除 `ExportLimitUtils.ensureWithin` 与 `ExcelUtil.exportExcel(response, ...)` 同步写响应代码。

### 7.4 project /workflow 改动



* `ProjectLedgerController` 删除同步 `export` 方法；

* project 7 个执行器改为实现 `AsyncTaskHandler`：结果文件写入由原来的内联 `buildResultFile` / `AsyncTaskFileFactory` 统一替换为 `AsyncTaskResultFileStore.save`；`TaskExportAsyncExecutor`、`LedgerExportAsyncExecutor` 去掉各自内联构建结果文件的代码；

* workflow `ApplyExportHandler` 承接原 `WorkflowAsyncTaskService` 内的导出逻辑。

### 7.5 前端改动



* `api/system.js`：`userExportApi`、`roleExportApi` 从 blob POST 改为普通 POST 返回任务；删除 `avatarUploadApi`；

* `api/systemAdmin.js`：6 个导出 API（config /dictType/dictData /post/operlog /loginlog）同样改为普通 POST；

* `pages/system/Users.jsx`、`Roles.jsx`、`SystemSettings.jsx`：导出按钮统一使用 `ExportButton` 调异步 API，成功后提示 “导出任务已创建，可在任务中心查看/下载”；重复提交由后端统一抛错并展示“相同任务正在处理中，请稍后查看任务中心”；

* `api/asyncTask.js`：新增 `systemAsyncTaskPageApi`（`/system/async-task/page`）、统一 `asyncTaskResultApi(taskId, source)` 支持 `project|workflow|system`、下载按 `source` 拼接；

* `components/AsyncTaskDrawer.jsx`：**删除整个组件**（被系统管理 → 任务中心独立页面替代）；`layout/Topbar.jsx` 移除入口与抽屉引用；`pages/Apply.jsx` 移除内嵌抽屉实例，导出成功提示“可在 系统管理 → 任务中心 查看进度/下载”并跳转任务中心；新增 `pages/system/TaskCenter.jsx` 并接入路由与系统管理菜单（按业务分类 Tab + 顶部汇总卡片 + 进度条 + 下载/删除按钮 + 状态/类型筛选 + 分页 + 2 秒轮询）；新增 `systemAsyncTaskSummaryApi`、`deleteAsyncTaskApi(source, taskId)`；
* `components/file/ProgressBar.jsx`：支持百分比与 indeterminate 两种模式，统一任务中心、上传、下载进度视觉；`lib/http.js` 在 blob 下载时改走 XHR `onprogress`（识别 JSON 错误体和 401），`lib/download.js` 提供 `downloadWithProgress`；`FileUpload.jsx`、`FileCenter.jsx`、`ProjectFiles.jsx`/`FileList.jsx`、`ExportButton.jsx`、`ImportButton.jsx` 接入进度展示；
* 阶段 3 落地补充（2026-12-21）：`ExcelUtil` 增加 `beginPageExport/appendPageRows/finishPageExport` 分页追加写能力；`SystemExportHandler` 首屏取总数后仅 `setTotal + setStage(PROCESSING)`，不重置阶段；任务中心列宽与时间展示调整为 `fmtDateTime`，确保 1280 宽下操作列完整可见。



***

## 8. 主流程（重构后端到端）

### 8.1 上传



1. 前端 `FileUpload` 选择文件（校验 50MB / 扩展名）→ XHR 上传（显示上传进度）→ 对应服务 `UploadValidator` 校验；

2. `FileStorage.store` 写入统一 root（key=`bizDir/yyyyMM/uuid.ext`）；

3. 写业务表（`pmhub_project_file` / `pmhub_apply_file` / `sys_file_record`），`register_status=0`；

4. 返回成功（上传即成功）；异步 / 定时 `FileRegisterRetryJob` 调 `FileCenterFeignService.register` 登记 `sys_file_record`，成功 `register_status=1`，失败重试 5 次后标 `2`；

5. 前端文件列表若 `register_status=2` 显示 “未同步到文件中心” + 重试按钮（调业务服务 retry 接口）。

### 8.2 导入 / 导出



1. 前端点导出 / 导入 → 调对应服务接口（system 8 类、project 任务 / 台账 / 测试、workflow 申报）；

2. `AsyncTaskEngine.submit`：计算 `dedupKey` → Redis `SETNX EX` 失败直接拒绝重复提交（Redis 异常降级数据库）→ 查库无运行中任务则插入任务（`dedup_key=dedupKey`），数据库命中或唯一索引冲突同样按重复提交拒绝；

3. 线程池执行：恢复 `SecurityContextHolder` + `MDC`；`markRunning`；`ProgressReporter.init(taskId, totalUnits)`；

4. Handler 执行：分页读取 / 写入，每批 `ProgressReporter.mark`；写结果文件到统一存储 + 登记业务文件表；`finish` 时同一条 SQL 写状态 / 计数 /`result_expire_time`/`dedup_key=NULL`；普通 `DEL` 删除 Redis 防重 key；`MDC.clear`/`SecurityContextHolder.remove`；

5. 前端轮询 `/system/async-task/page`（2 秒）看到状态与进度；成功后点下载：

* 按 `source` 调 `/project|workflow|system/async-task/result/{taskId}`；

* 服务校验任务归属（`userId` 匹配）→ `AsyncTaskResultFileStore.open` → `DownloadWriter` 流式输出（带 Content-Length，前端 XHR 显示下载进度）→ 写成功后原子销毁（删物理文件 + 逻辑删文件表 + `destroyed=1`），再返回 “文件已被下载或已过期” 给重复点击；

1. 定时清理过期且未下载的任务结果；服务重启把 RUNNING 置 FAILED 并释放 `dedup_key` + Redis key。

### 8.3 文件中心



* 管理员看全量，普通用户强制仅自己；分页在 SQL 层完成；

* 文件中心只展示 `PROJECT / APPLY / SYSTEM` 三类，任务结果 `ASYNC_RESULT` 不进入文件中心；

* 下载统一走 `DownloadWriter`（octet-stream 附件）。



***

## 9. 改动文件清单（按模块）

> 说明：文件数为规划口径；跨方向重复文件只计一次。
>
> `SysUserMapper.xml`
>
>  如有 
>
> `updateUserAvatar`
>
>  SQL 一并修改。

### 9.1 新增（约 44 个）



| 模块              | 文件                                                                                                                                                                                                                                                                                                                                                                                                                 |
| --------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| sql             | `sql/2026-12-21-async-task-unify.sql`、`sql/2026-12-21-file-register-status.sql`                                                                                                                                                                                                                                                                                                                                    |
| pmhub-base-core | `core/async/{AsyncTaskStatusEnum,AsyncTaskExecutionResult,AsyncTaskContext,AsyncTaskHandler,AsyncTaskStore,AsyncTaskResultFileStore,AsyncTaskEngine,AsyncTaskPageResult}.java`；`core/async/dto/{AsyncTaskInnerQuery,AsyncTaskInnerItem,AsyncTaskInnerPage}.java`；`core/progress/{ProgressReporter,RedisBitmapProgressReporter,LocalProgressReporter}.java`；`core/utils/file/{DownloadWriter,UploadValidator}.java` |
| pmhub-api       | `pmhub-api-project/pom.xml`、`ProjectAsyncTaskFeignService.java`、`factory/ProjectAsyncTaskFeignFallbackFactory.java`；`pmhub-api-workflow/AsyncTaskFeignService.java`、`factory/AsyncTaskFeignFallbackFactory.java`                                                                                                                                                                                                   |
| pmhub-project   | `async/ProjectAsyncTaskStore.java`、`async/ProjectAsyncResultFileStore.java`、`job/FileRegisterRetryJob.java`、`domain/vo/AsyncTaskVO.java`                                                                                                                                                                                                                                                                           |
| pmhub-workflow  | `async/WorkflowAsyncTaskStore.java`、`async/WorkflowAsyncResultFileStore.java`、`async/ApplyExportHandler.java`、`job/ApplyFileRegisterRetryJob.java`                                                                                                                                                                                                                                                                 |
| pmhub-system    | `async/{SysAsyncTask,SysAsyncTaskMapper,SysAsyncTaskStore,SysAsyncResultFileStore,SysAsyncTaskController,SysAsyncTaskQuery,TaskCenterService}.java`；`async/export/{SysExportBizTypeEnum,SystemExportHandler}.java`                                                                                                                                                                                                 |
| 测试              | `project/src/test/.../async/AsyncTaskEngineTest.java`、`UploadValidatorTest.java`、`DownloadWriterTest.java`                                                                                                                                                                                                                                                                                                         |
| 前端              | `src/components/file/ProgressBar.jsx`；`src/pages/system/TaskCenter.jsx`（系统管理下任务中心独立页面：分类 Tab + 汇总卡片 + 列表 + 进度条 + 下载/删除）

### 9.2 修改（约 62 个）



| 模块             | 文件                                                                                                                                                                                                                                                                                                                                                                                                                                                                                        |
| -------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 根 /api pom     | 根 `pom.xml`（dependencyManagement 增 `pmhub-api-project`）、`pmhub-api/pom.xml`（增 module）、`pmhub-modules/pmhub-system/pom.xml`（增 `pmhub-api-project`、`pmhub-api-workflow` 依赖）                                                                                                                                                                                                                                                                                                                 |
| pmhub-base     | `core/utils/file/MimeTypeUtils.java`、`core/config/PmhubConfig.java`、`pmhub-base-security/.../handle/GlobalExceptionHandler.java`、`pmhub-base-security/.../feign/FeignRequestInterceptor.java`（核对异步线程注释与行为）                                                                                                                                                                                                                                                                                |
| pmhub-project  | `async/{AsyncTask,AsyncTaskService,AsyncTaskServiceImpl,AsyncTaskController}.java`、7 个 `*AsyncExecutor.java`、`controller/{ProjectFileController,ProjectLedgerController,ProjectTaskController,TestCaseController}.java`、`service/ProjectTaskService.java`、`service/impl/{ProjectFileServiceImpl,ProjectTaskServiceImpl}.java`、`domain/ProjectFile.java`、`mapper/ProjectFileMapper.java`、`resources/application.yml`、测试 `AsyncTaskServiceImplTest.java`、`TaskImportAsyncExecutorTest.java` |
| pmhub-workflow | `async/{WorkflowAsyncTask,WorkflowAsyncTaskService,WorkflowAsyncTaskController}.java`、`apply/{controller/ApplyFileController,service/ApplyFileService}.java`、`apply/domain/ApplyFile.java`、`apply/mapper/ApplyFileMapper.java`、`resources/application.yml`（核对）                                                                                                                                                                                                                            |
| pmhub-system   | `controller/{FileController,FileCenterController,SysProfileController,SysUserController,SysRoleController,SysConfigController,SysDictTypeController,SysDictDataController,SysPostController,SysOperlogController,SysLogininforController}.java`、`service/{SysFileRecordService,ISysUserService}.java`、`service/impl/SysUserServiceImpl.java`、`mapper/{SysFileRecordMapper,SysUserMapper}.java`、`sys_user` 相关 XML（如有）                                                                      |
| 前端             | `src/api/{asyncTask,system,systemAdmin}.js`、`src/lib/{http,download}.js`、`src/components/file/{FileUpload,FileList,ExportButton,ImportButton}.jsx`、`src/pages/system/{Users,Roles,SystemSettings}.jsx`、`src/pages/Apply.jsx`（移除抽屉实例）、`src/layout/Topbar.jsx`（移除入口）、路由/侧栏菜单配置文件（新增系统管理 → 任务中心） |

### 9.3 删除（约 12 个）

`FileUploadUtils.java`、`ExcelUtils.java`、`ZipDownloadUtil.java`、`ExportLimitUtils.java`、`exception/file/{FileNameLengthLimitExceededException,FileSizeLimitExceededException,InvalidExtensionException}.java`、`project/async/{AsyncTaskFileFactory,AsyncTaskExecutionResult,AsyncTaskStatusEnum}.java`、前端 `src/components/AsyncTaskDrawer.jsx`（旧抽屉整体删除）；`AsyncTask` / `WorkflowAsyncTask` 中的 `taskNo` / `generateTaskNo`、`paramHash` 逻辑（字段方法删除，非文件）。



***

## 10. SQL 脚本草案（只出脚本，不执行）

### 10.1 `sql/2026-12-21-async-task-unify.sql`



```
-- 1) project: pmhub_async_task 收敛字段与去重索引
ALTER TABLE pmhub_project.pmhub_async_task
  DROP INDEX uk_task_no,
  DROP COLUMN task_no,
  DROP INDEX idx_running_duplicate,
  DROP COLUMN param_hash,
  ADD COLUMN dedup_key VARCHAR(64) NULL COMMENT '运行中去重键，终态置 NULL',
  ADD UNIQUE KEY uk_dedup_key (dedup_key),
  ADD KEY idx_user_time (user_id, create_time);

-- 2) workflow: pmhub_workflow_async_task 对齐统一模型
ALTER TABLE pmhub_workflow.pmhub_workflow_async_task
  DROP COLUMN task_no,
  ADD COLUMN project_id VARCHAR(64) NULL,
  ADD COLUMN dedup_key VARCHAR(64) NULL COMMENT '运行中去重键，终态置 NULL',
  ADD COLUMN error_message VARCHAR(2000) NULL,
  ADD COLUMN create_by VARCHAR(64) NULL,
  ADD COLUMN update_by VARCHAR(64) NULL,
  ADD UNIQUE KEY uk_dedup_key (dedup_key),
  ADD KEY idx_user_time (user_id, create_time);

-- 3) system: sys_async_task（结构同 pmhub_async_task 统一模型）
CREATE TABLE IF NOT EXISTS pmhub_system.sys_async_task (
  id VARCHAR(32) NOT NULL,
  user_id BIGINT NOT NULL,
  project_id VARCHAR(64) NULL,
  biz_type VARCHAR(64) NOT NULL,
  task_name VARCHAR(200) NOT NULL,
  status VARCHAR(20) NOT NULL,
  total_count INT NULL,
  success_count INT NULL,
  fail_count INT NULL,
  query_params TEXT NULL,
  dedup_key VARCHAR(64) NULL,
  result_file_id VARCHAR(64) NULL,
  error_file_id VARCHAR(64) NULL,
  error_message VARCHAR(2000) NULL,
  result_expire_time DATETIME NULL,
  download_time DATETIME NULL,
  destroy_time DATETIME NULL,
  destroyed TINYINT NOT NULL DEFAULT 0,
  start_time DATETIME NULL,
  finish_time DATETIME NULL,
  deleted TINYINT NOT NULL DEFAULT 0,
  create_by VARCHAR(64) NULL,
  create_time DATETIME NOT NULL,
  update_by VARCHAR(64) NULL,
  update_time DATETIME NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_dedup_key (dedup_key),
  KEY idx_user_time (user_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统异步任务';
```

> 历史数据说明：若上线时存在 PENDING/RUNNING 的旧任务，脚本中按新 
>
> `dedupKey`
>
>  算法回填 
>
> `dedup_key`
>
> ；终态历史行保持 
>
> `NULL`
>
> 。旧 
>
> `param_hash`
>
>  / 
>
> `task_no`
>
>  列数据不保留。

### 10.2 `sql/2026-12-21-file-register-status.sql`



```
ALTER TABLE pmhub_project.pmhub_project_file
  ADD COLUMN register_status TINYINT NOT NULL DEFAULT 0 COMMENT '0待登记 1成功 2失败',
  ADD COLUMN register_retry_count INT NOT NULL DEFAULT 0,
  ADD COLUMN register_error VARCHAR(500) NULL,
  ADD COLUMN registered_time DATETIME NULL,
  ADD KEY idx_register_status (register_status, register_retry_count);

ALTER TABLE pmhub_workflow.pmhub_apply_file
  ADD COLUMN register_status TINYINT NOT NULL DEFAULT 0 COMMENT '0待登记 1成功 2失败',
  ADD COLUMN register_retry_count INT NOT NULL DEFAULT 0,
  ADD COLUMN register_error VARCHAR(500) NULL,
  ADD COLUMN registered_time DATETIME NULL,
  ADD KEY idx_register_status (register_status, register_retry_count);
```

（`sys_file_record` 如无 `async_result` 类型限制则无需改表；仅文件中心查询排除该类型。）



***

## 11. 风险与问题清单（含解决办法）



| #  | 环节   | 问题                                                                              | 解决办法                                                                                              |
| -- | ---- | ------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------- |
| 1  | 存储   | 三服务 root 不一致，文件中心跨服务下载找不到文件                                                     | 统一 `${pmhub.profile:/data/uploadPath}` + 共享卷；旧 `C:\pmhub\upload` 文件按目录迁移，key 不变                   |
| 2  | 存储   | 多实例部署下本地磁盘结果 / 文件互不可见                                                           | 部署共享卷 / NFS；`FileStorage` 抽象预留 MinIO/OSS                                                          |
| 3  | 上传   | 50MB 业务上限与网关 100MB 不一致、413 文案不一                                                 | 统一限制与异常文案；前端先校验大小                                                                                 |
| 4  | 上传   | 登记文件中心失败导致文件中心缺记录                                                               | 旁路注册 + `register_status` 重试（指数退避 5 次）+ 前端状态徽标 / 手动重试；`inner/register` 幂等 upsert                   |
| 5  | 任务去重 | Redis SETNX 成功但落库失败造成 key 残留                                                    | 非冲突失败路径普通 DEL 释放 key；残留 key 由 30 分钟 TTL 自动过期，数据库唯一索引兜底                                                  |
| 6  | 任务去重 | 参数 JSON key 顺序不稳定导致 hash 漂移                                                     | 参数规范化：`TreeMap`/ 排序序列化、去分页与空值、userId+bizType 入 hash                                               |
| 7  | 任务去重 | 任务异常终态忘记置 `dedup_key=NULL` 导致该参数永久无法再提交                                         | 终态更新与 `dedup_key=NULL` 同 SQL；启动恢复同样置 NULL；单测覆盖                                                    |
| 8  | 任务去重 | Redis 不可用                                                                       | 降级只走数据库查库 + `uk_dedup_key`，冲突直接按重复提交拒绝；记录告警日志                                                              |
| 9  | 执行   | 异步线程丢失 `SecurityContext` 或串号                                                    | Engine 统一快照 + 恢复 + finally 清理；单测覆盖上下文为空 / 线程复用                                                    |
| 10 | 执行   | 异步线程没有 `MDC traceId`（现状 `TaskDecorator` 缺失）                                     | Engine 快照 `MDC.getCopyOfContextMap()` 并在执行线程恢复 / 清理                                               |
| 11 | 执行   | 执行器改造回归（7 个 executor、删工厂类）                                                      | 保持 `AsyncTaskExecutionResult` 字段兼容逐一切换；更新单测；浏览器验证导出 / 导入 / 错误报告                                   |
| 12 | 任务中心 | project/workflow 任一服务挂掉拖垮任务中心                                                   | Feign 短超时（connect 1s /read 2s）+ 并行 + 降级返回其他来源 + `degradedSources` 提示                              |
| 13 | 任务中心 | 跨三库合并分页：deep pageNum 时各源取前 N 变重                                                 | 任务量小可接受；限制最大 pageNum（如 100）或后续加只读索引表；翻页期间并发新增的少量重复可接受                                             |
| 14 | 任务中心 | 内部接口被外部伪造调用 / 越权看别人任务                                                           | `@InnerAuth` + 网关去除外部 `from-source`；建议网关显式拦截 `/inner/**`；userId 只取 system 登录上下文传入；内部接口按 userId 过滤 |
| 15 | 下载   | 客户端中断导致流异常却已销毁文件                                                                | 销毁放在流正常写完后执行；异常分支不销毁，允许重试                                                                         |
| 16 | 下载   | 第二次下载 404                                                                       | 统一提示 “文件已被下载或已过期”；前端刷新任务列表                                                                        |
| 17 | 下载   | 前端 fetch blob 无进度                                                               | 改 XHR `responseType=blob` + `onprogress`；后端 `DownloadWriter` 设置 `Content-Length`                  |
| 18 | 进度   | 导入无法预知总行数                                                                       | 先取 sheet 最后行号；拿不到用预估值 + 封顶 99%，结束置 100%；前端支持 indeterminate                                        |
| 19 | 进度   | Bitmap key 泄漏 / 过期                                                              | TTL = 保留期 + 1h；任务结束 / 销毁 / 过期 `DEL`；运行心跳续期                                                        |
| 20 | 导出   | 8 个同步导出改异步后查询权限（`@DataScope`）依赖登录态                                              | Engine 恢复上下文后执行 Handler；带当前登录用户权限查询                                                               |
| 21 | 导出   | 前端漏改某个导出按钮导致把 JSON 当文件保存                                                        | 8 个调用点同提交切换；`http.js` blob 分支识别 JSON 报错兜底；逐页面点击验证                                                 |
| 22 | 导出   | 日志表大导出 OOM                                                                      | Handler 分页查（每批 2000）+ `ExcelWriter` 追加写；取消 5000 硬限制改为异步 + 分页                                      |
| 23 | 文件中心 | 系统异步结果混入文件中心                                                                    | 文件中心只查 `PROJECT/APPLY/SYSTEM`，排除 `ASYNC_RESULT`                                                   |
| 24 | 死代码  | 删 `FileUploadUtils` 牵连 `ApplyFileService`、`FileUtils`、异常处理分支                    | 先落 `UploadValidator`/`DownloadWriter` 并替换所有引用再删；`GlobalExceptionHandler` 同步清理分支                   |
| 25 | 兼容   | 旧 `/project/async-task/page`、`/workflow/async-task/page`、`FileController` 旧下载分支 | 保留一版兼容并标 `@Deprecated`；历史 URL 后续再清                                                                |
| 26 | 兼容   | `AsyncTaskDrawer` 有两个实例（Topbar、Apply）                                           | 删除整个抽屉组件；`Topbar.jsx` 与 `Apply.jsx` 两处入口一并移除，改由系统管理 → 任务中心页面承载，回归检查导出入口提示文案 |
| 27 | 任务中心页面 | 旧入口删除后 `Apply.jsx` 导出成功无跳转 | 导出成功 toast 文案提示“可在 系统管理 → 任务中心 查看进度/下载”；任务中心按现有权限体系接入（所有登录用户可见自己的任务） |
| 28 | 删除任务 | 删除运行中任务/删除他人任务/删除已下载任务 | 仅允许删除当前用户且终态任务；运行中按钮禁用并提示；删除时一并清理未下载结果文件与进度 key，逻辑删除 `deleted=1`；失败给中文提示 |
| 29 | 任务分类汇总 | 三源分类统计口径不一致 | `bizType → category` 映射放 base-core 统一枚举；各源 inner summary 用同一映射统计，system 合并对分类求和 |



***

## 12. 实施顺序与验证计划

### 12.1 实施顺序（建议）



1. **方向二地基**：`DownloadWriter`、`UploadValidator`、`MimeTypeUtils`、`PmhubConfig`、死代码清理、头像链路删除、root 统一、`GlobalExceptionHandler`；文件登记状态字段与重试任务。

2. **方向一内核**：base-core `core.async` + `core.progress`；project /workflow 接入 Engine、表字段调整、去重（`dedup_key`）、上下文与 MDC；新增 `pmhub-api-project`、`pmhub-api-workflow` 任务 Feign；system 异步基座 + 任务中心聚合。

3. **方向三迁移**：system 8 类导出 handler + `/export` 语义切换 + `ExportLimitUtils` 删除 + 前端导出按钮切换 + 新建系统管理 → 任务中心独立页面（分类 Tab + 汇总 + 删除 + 进度条）、删除 `AsyncTaskDrawer.jsx` 与 Topbar/Apply 旧入口 + 进度条展示。

4. **验证与收尾**：单测、编译、前端构建、浏览器全链路验证、文档更新。

### 12.2 验证清单



* 后端：`mvn -DskipTests package`；关键模块单测通过（`AsyncTaskEngineTest` 覆盖去重命中 / 唯一键冲突 / 终态释放 / 启动恢复 / 上下文传递；`UploadValidatorTest`、`DownloadWriterTest`、已有 `AsyncTaskServiceImplTest`、`TaskImportAsyncExecutorTest`、`ProjectFileAccessGuardTest`、`ProjectTaskServiceImplExportTest`、`ApplyFileServiceTest`）。

* 前端：`cd pmhub-web && npm run build`。

* 浏览器按真实用户路径验证（admin/123456）：


  * 项目文件上传（进度条、版本、改名、批量 zip 下载）；申报附件上传 + 绑定；文件中心分页与下载；模拟登记失败显示 “未同步到文件中心” 并重试成功；

  * 任务导出 / 导入（真实任务状态、进度百分比、结果下载即销毁、重复下载提示、相同参数重复提交返回 `reused`）；

  * system 8 类导出（用户 / 角色 / 配置 / 字典类型 / 字典 / 岗位 / 操作日志 / 登录日志）异步化后能在任务中心看到并下载；

  * 任务中心（系统管理 → 任务中心独立页面）按业务分类 Tab 展示与汇总 project/workflow/system 三类任务，支持状态/类型筛选、分页、进度条、下载、删除；停掉一个服务时其余正常、提示降级；旧 Topbar/Apply 入口与抽屉已不存在；

  * 模板下载（任务模板、测试用例模板等）正常。

* 交付前检查：无无关文件改动；新增接口入参校验与空值处理；页面动作真实落库；文档 / 脚本同步。

### 12.3 待确认事项



* 本地 `C:\pmhub\upload` 旧文件迁移是否执行、由谁操作；

* 网关是否增加对 `/inner/**` 的显式拒绝规则（当前仅靠 `AuthFilter` 移除 `from-source`）；

* system 结果文件 `file_type=ASYNC_RESULT` 是否需要在字典里补枚举值（或代码常量即可）；

* 分片上传 / 断点续传是否纳入二期（本期只做前端上传 / 下载进度）。



***

## 13. 附：关键文件位置索引



* `pmhub-base/pmhub-base-core/src/main/java/com/laigeoffer/pmhub/base/core/storage/`（FileStorage / LocalFileStorage / FileStorageProperties / StoreFileRequest / StoredFile）

* `pmhub-base/pmhub-base-core/src/main/java/com/laigeoffer/pmhub/base/core/context/SecurityContextHolder.java`

* `pmhub-base/pmhub-base-security/src/main/java/com/laigeoffer/pmhub/base/security/feign/FeignRequestInterceptor.java`

* `pmhub-base/pmhub-base-security/src/main/java/com/laigeoffer/pmhub/base/security/handle/GlobalExceptionHandler.java`

* `pmhub-modules/pmhub-project/src/main/java/com/laigeoffer/pmhub/project/async/`

* `pmhub-modules/pmhub-workflow/src/main/java/com/laigeoffer/pmhub/workflow/async/`

* `pmhub-modules/pmhub-system/src/main/java/com/laigeoffer/pmhub/system/controller/FileCenterController.java`、`service/SysFileRecordService.java`

* `pmhub-gateway/src/main/java/com/laigeoffer/pmhub/gateway/filter/{AuthFilter,RequestSizeLimitFilter}.java`

* `pmhub-web/src/pages/system/TaskCenter.jsx`（任务中心新页面）、`src/api/asyncTask.js`、`src/lib/http.js`、`src/lib/download.js`、`src/layout/Topbar.jsx`、`src/pages/Apply.jsx`

* `sql/2026-12-16-async-task.sql`、`sql/2026-12-16-file-center.sql`、`sql/2026-12-17-workflow-async-task.sql`、`sql/2026-12-17-system-file-center.sql`