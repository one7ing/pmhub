# PMHub 文件上传 / 导入导出 / 异步任务统一重构 — 任务清单

- 设计文档：`docs/file-io-unified-refactor-design.md`
- 创建日期：2026-12-21
- 使用方式：按阶段顺序执行，每完成一项对照验收标准检查后勾选 `- [x]`
- 约束：线上只交付 SQL 脚本不执行；代码只做本地编译、单测、前端构建、浏览器验证

---

## 总览

| 阶段 | 内容 | 状态 |
|---|---|---|
| 阶段 0 | 待确认事项拍板 | 待确认（0.1–0.4 未回复，不阻塞本地代码） |
| 阶段 1 | 地基：统一存储/下载契约 + 死代码清理 + 头像删除 + 上传登记重试 | 已完成（含 Nacos 存储根统一） |
| 阶段 2 | 公共异步任务内核 + 三服务接入 + Feign 任务中心聚合 | 已完成（2.5.4 详情接口确认不做；2.5.6 网关 `/inner/**` 按用户确认保持现状） |
| 阶段 3 | system 同步导出迁移 + 进度条 + 前端切换 | 已完成（2026-12-21，浏览器任务中心与八类导出冒烟通过） |
| 阶段 4 | 集成验证与交付 | 已完成（2026-12-22，后端全量测试/打包、前端构建、浏览器全链路与降级复验通过） |

---

## 阶段 0：待确认事项（拍板后开始改代码）

- [ ] **0.1 确认旧文件迁移方式**：本地 `C:\pmhub\upload` 下 `async/avatar/project/system/workflow/upload` 是否迁移到统一 root（`${pmhub.profile:/data/uploadPath}`），迁移由谁执行
  - 验收：给出明确结论（迁/不迁、执行人、执行步骤），记录到本文档末尾“决策记录”
- [ ] **0.2 确认网关 `/inner/**` 访问策略**：是否在网关显式拒绝外部访问 `/inner/**`（现状仅依赖 `AuthFilter` 移除 `from-source` 头）
  - 验收：明确是否新增网关拦截规则；如需新增，列入阶段 2 任务
- [ ] **0.3 确认 system 异步结果文件类型**：`sys_file_record.file_type = ASYNC_RESULT` 用代码常量还是补数据字典
  - 验收：明确结论，并与文件中心查询排除逻辑一致
- [ ] **0.4 确认分片上传/断点续传是否二期**：本期只做前端上传/下载进度条（XHR `onprogress`）
  - 验收：明确“是（二期）”并记录，不生成一期代码

---

## 阶段 1：地基（统一存储 / 下载契约 + 死代码清理 + 登记重试）

### 1.1 公共下载契约与上传校验（base-core）

- [x] **1.1.1 新增 `DownloadWriter`**：`pmhub-base-core/.../core/utils/file/DownloadWriter.java`
  - 能力：`writeAttachment(response, InputStream, fileName, contentLength)`、`setDownloadHeaders(response, fileName, contentLength)`；默认 `application/octet-stream`、RFC 5987 文件名、`Content-Length`、8KB 缓冲拷贝、flush
  - 验收：方法带中文 JavaDoc；单测 `DownloadWriterTest` 验证响应头（Content-Type / Content-Disposition / Content-Length）与流内容一致；`mvn -pl pmhub-base/pmhub-base-core -am -DskipTests package` 通过
- [x] **1.1.2 新增 `UploadValidator`**：`pmhub-base-core/.../core/utils/file/UploadValidator.java`
  - 能力：空文件、大小上限（默认 50MB）、扩展名白名单校验，统一中文错误提示；`validate(MultipartFile)`、`validateExtension(fileName, allowed)`
  - 验收：单测 `UploadValidatorTest` 覆盖正常、空文件、超大小、非法扩展名、空文件名；错误提示为中文且不暴露堆栈
- [x] **1.1.3 对齐 `MimeTypeUtils.DEFAULT_ALLOWED_EXTENSION`** 与 project 现有 22 项白名单
  - 验收：三服务默认白名单一致；project `application.yml` 不再维护重复冲突列表（或收敛为共享配置）
- [x] **1.1.4 更新 `GlobalExceptionHandler`**：移除 `InvalidExtensionException` 分支；核对 `MaxUploadSizeExceededException` / `MultipartException` 中文文案与网关 413 一致
  - 验收：上传超限/非法扩展名返回统一 `AjaxResult` 中文提示；编译通过

### 1.2 统一存储根目录

- [x] **1.2.1 project `application.yml` 的 `pmhub.file.root` 改为 `${pmhub.profile:/data/uploadPath}`**
  - 验收：三服务配置一致；`LocalFileStorage` 单测 `LocalFileStorageTest` 仍通过；补充部署/本地目录迁移说明（写入文档）
- [x] **1.2.2 核查 system / workflow 配置**（system 无本地 application.yml 走 Nacos 共享配置，workflow 已对齐）
  - 验收：三服务 `pmhub.file.root` 解析结果一致，结论记录到文档
  - **核查与处理结论（2026-12-21）**：Nacos 共享配置 `application-dev.yml` 设置 `pmhub.profile: /data/uploadPath`；`pmhub-system-dev.yml`、`pmhub-workflow-dev.yml` 原覆盖为 `pmhub.profile: ./upload`。已按用户指示修改 Nacos，两配置均改为 `profile: /data/uploadPath`（改前备份在 `logs/nacos-backup-20261221/`），回读验证三服务配置一致。

### 1.3 下载/上传调用点切换（全部改用 DownloadWriter / UploadValidator）

- [x] **1.3.1 `FileController`**：上传校验换 `UploadValidator`；`fileDownload` 新存储分支与 `resourceDownload` 换 `DownloadWriter`；旧兼容分支保留并标 `@Deprecated`
  - 验收：上传/下载接口行为与现状一致，响应头统一；`FileController` 编译通过
- [x] **1.3.2 `FileCenterController.download`**：改为 `DownloadWriter`（统一 octet-stream 附件）
  - 验收：文件中心下载响应头统一，中文文件名正常
- [x] **1.3.3 `ProjectFileController`**：单文件下载、批量 zip 下载响应头改用 `DownloadWriter`（zip 流式逻辑保留）
  - 验收：单文件/批量 zip 下载正常，文件名、Content-Length 正确
- [x] **1.3.4 `ProjectFileServiceImpl`**：`validateUploadFile` 换 `UploadValidator`；`ProjectTaskServiceImpl.downloadTemplate` 换 `DownloadWriter`
  - 验收：上传非法扩展名提示统一；模板下载正常
- [x] **1.3.5 `ApplyFileController.download` / `ApplyFileService`**：下载换 `DownloadWriter`，`FileUploadUtils.assertAllowed` 换 `UploadValidator`
  - 验收：申报附件上传/下载正常；未绑定附件权限（仅上传人可访问）保持不变
- [x] **1.3.6 `AsyncTaskController`、`WorkflowAsyncTaskController` 下载结果**换 `DownloadWriter`
  - 验收：异步结果下载文件名、Content-Length 正确；下载成功仍立即销毁
- [x] **1.3.7 `TestCaseController` 模板下载**：用 `DownloadWriter.setDownloadHeaders` 设置响应头
  - 验收：测试用例模板下载正常，中文文件名正常

### 1.4 死代码清理（含头像上传）

- [x] **1.4.1 删除头像链路后端**：`SysProfileController.avatar` + import、`ISysUserService.updateUserAvatar`、`SysUserServiceImpl.updateUserAvatar`、`SysUserMapper.updateUserAvatar`（+ XML 如有）、`PmhubConfig.getAvatarPath()`
  - 验收：全局 grep 无 `avatarUploadApi`、`updateUserAvatar`、`getAvatarPath`、`/system/user/profile/avatar` 残留引用；编译通过
- [x] **1.4.2 删除前端 `avatarUploadApi`**（`src/api/system.js`）
  - 验收：grep 无 `avatarUploadApi` 引用；`npm run build` 通过
- [x] **1.4.3 删除旧工具类**：`FileUploadUtils.java`、`ExcelUtils.java`、`ZipDownloadUtil.java`、`exception/file/{FileNameLengthLimitExceededException,FileSizeLimitExceededException,InvalidExtensionException}.java`
  - 验收：grep 无引用残留；后端全量编译通过
- [x] **1.4.4 删除 `ProjectTaskService.downloadTaskTemplate(response)` / `ProjectTaskServiceImpl.downloadTaskTemplate` 死方法**
  - 验收：接口与实现同步删除，Controller 实际调用的 `ExcelUtil.importTemplateExcel` 逻辑保持正常
- [x] **1.4.5 `ExportLimitUtils`** 暂留至阶段 3 迁移完成后删除（此处仅确认引用清单）
  - 验收：记录引用它的 8 个 Controller 文件，供阶段 3 核对

### 1.5 文件管理中心优化与上传登记旁路重试

- [x] **1.5.1 `SysFileRecordService.page` 改 SQL 分页 + SQL 统计**；`physicalExists` 仅当前页计算；按“文件缺失”筛选走轻量查询；`SysFileRecordMapper` 增相应方法
  - 验收：文件中心分页、统计、缺失筛选结果与改造前一致；接口返回 `{ list, total }`；管理端全量/普通用户仅自己权限不变
- [x] **1.5.2 `SysFileRecordService` / 文件中心查询排除 `ASYNC_RESULT`**（只展示 PROJECT / APPLY / SYSTEM）
  - 验收：造一条 `ASYNC_RESULT` 记录不会出现在文件中心列表
- [x] **1.5.3 `FileCenterController` 的 `/inner/register` 幂等化**（按 `biz_type + biz_id` upsert）
  - 验收：同一文件重复调用 register 不产生两条 `sys_file_record`；单测/接口验证通过
- [x] **1.5.4 业务文件表加登记状态字段**（`register_status`、`register_retry_count`、`register_error`、`registered_time`）：实体与 Mapper 同步 `ProjectFile`、`ApplyFile`；SQL 写入 `sql/2026-12-21-file-register-status.sql`
  - 验收：实体字段映射正确；编译通过；SQL 脚本只交付不执行
- [x] **1.5.5 上传流程改为“落盘 + 写业务表成功即返回”**（project / workflow），移除同步 Feign 登记的强依赖
  - 验收：Feign 登记不可用时上传仍成功落库并标 `register_status=0`
- [x] **1.5.6 新增 `FileRegisterRetryJob`（project）、`ApplyFileRegisterRetryJob`（workflow）**：定时扫描待登记/失败记录，指数退避重试，超过 5 次标 `2`；成功后 `register_status=1`
  - 验收：模拟失败后重试成功，`sys_file_record` 出现对应登记记录；超过次数标 `2` 并记录 `register_error`；两次重试不会重复登记
- [x] **1.5.7 新增手动重试接口**：`POST /project/file/{id}/retry-register`、`POST /workflow/apply/file/{id}/retry-register`（校验操作人/权限、只允许 `register_status=2` 或超时可重试）
  - 验收：调用后重新走登记，成功返回成功提示；无权限/不存在有中文错误
- [x] **1.5.8 前端 `FileList` 展示登记状态**：`0` 同步中、`2` 未同步到文件中心 + “重试”按钮
  - 验收：浏览器可见徽标与重试按钮，点击重试后状态刷新为成功；文件仍可正常下载

### 阶段 1 验收标准（整体）

- [x] `mvn -DskipTests package` 全量编译通过（2026-12-21 停掉本地运行服务后 `mvn -o -q -DskipTests package` BUILD SUCCESS）；相关单测（含新增 `UploadValidatorTest`、`DownloadWriterTest`、`LocalFileStorageTest`、`ProjectFileAccessGuardTest`、`ApplyFileServiceTest`）通过（37 项）
- [x] `cd pmhub-web && npm run build` 通过
- [x] 浏览器验证：项目文件页正常展示列表/下载/重试；登记失败显示“未同步到文件中心”+“重试”，点击后状态恢复并写入 `sys_file_record`（截图 `docs/screenshots/stage1-project-file-register-failed.png`、`docs/screenshots/stage1-apply-file-register-failed.png`、`docs/screenshots/stage1-file-center.png`）；申报附件上传/登记/重试通过 API+页面验证；文件中心分页/统计/列表正常；头像上传接口已 404。上传/单文件下载/批量 zip 以接口冒烟验证（见验证记录）
- [x] grep 确认头像死代码、`FileUploadUtils`、`ExcelUtils`、`ZipDownloadUtil`、`downloadTaskTemplate`（Service 方法已删，Controller 端点改为直接 EasyExcel 生成模板，无死引用）

---

## 阶段 2：公共异步任务内核 + 三服务接入 + Feign 任务中心聚合

### 2.1 base-core 异步内核

- [x] **2.1.1 新增 `core/async` 基础类型**：`AsyncTaskStatusEnum`、`AsyncTaskExecutionResult`、`AsyncTaskContext`、`AsyncTaskHandler`、`AsyncTaskPageResult`、`dto/{AsyncTaskInnerQuery,AsyncTaskInnerItem,AsyncTaskInnerPage}`
  - 验收：三服务可依赖；类上有中文 JavaDoc；编译通过
- [x] **2.1.2 新增 SPI 接口**：`AsyncTaskStore`、`AsyncTaskResultFileStore`
  - 验收：接口方法覆盖：`insert/findRunningByDedupKey/findByDedupKey/markRunning/finish/page/listExpired/recoverStuckRunning/destroy/clearDedupKey`；`save/open/delete`
- [x] **2.1.3 新增 `AsyncTaskEngine`**：
  - 去重：`dedupKey = sha256(userId + ":" + bizType + ":" + 排序参数JSON)`（去分页参数、空值，Map 按 key 排序）
  - Redis：`SET pmhub:task:dedup:{dedupKey} {taskId} NX EX {ttl}`；命中回查；残留 key（任务终态）Lua 比较后 DEL 重试一次；Redis 异常降级 DB
  - 落库：查 `dedup_key` → 插入 → 捕获 `DuplicateKeyException` 回查返回旧任务（`reused=true`）；其他落库异常回滚 Redis key
  - 执行：线程池调度；快照/恢复/清理 `SecurityContextHolder` 与 `MDC`；状态流转 PENDING→RUNNING→SUCCESS/PARTIAL/FAILED
  - 终态：同 SQL 置 `dedup_key=NULL` + Lua 删 Redis key；过期清理、启动恢复（残留 RUNNING 标 FAILED 并释放 `dedup_key`/Redis key）
  - 进度：接入 `ProgressReporter`；结果文件过期时间读 `FileStorageProperties.resultRetentionHours`
  - 验收：`AsyncTaskEngineTest` 覆盖：首次提交、去重命中（Redis 命中 / DB 命中 / 唯一键冲突）、终态释放后再提交成功、残留 key 清理、Redis 不可用降级、启动恢复、上下文为空不 NPE、线程复用不串用户
  - 说明（2026-12-22）：按用户决定，边界用例只补“线程池复用不串登录态/MDC”一项（新增 `shouldIsolateSecurityAndMdcAcrossReusedPoolThreadAndCleanAfterFinish`）；Redis 异常降级、残留 key、启动恢复等其余边界用例本次不做。`AsyncTaskEngineTest` 现有 8 项用例通过
- [x] **2.1.4 新增进度组件**：`ProgressReporter`、`RedisBitmapProgressReporter`（bitmap key `pmhub:progress:{taskId}`、total/stage key、TTL、pipeline 置位）、`LocalProgressReporter`（无 Redis 降级）
  - 验收：单测覆盖 `init/mark/snapshot/clear`、并发置位幂等、无 Redis 环境降级；`snapshot` 返回 `{percent, processed, total, stage}`

### 2.2 pmhub-project 接入

- [x] **2.2.1 SQL 脚本 `sql/2026-12-21-async-task-unify.sql` 中 project 部分**：`pmhub_async_task` 删 `task_no`/`uk_task_no`、删 `param_hash`/`idx_running_duplicate`、加 `dedup_key` + `uk_dedup_key` + `idx_user_time`
  - 验收：脚本只交付不执行；字段与实体一致
- [x] **2.2.2 `AsyncTask` 实体**：删除 `taskNo`、`paramHash`，新增 `dedupKey`
  - 验收：编译通过；无残留引用 `getTaskNo`/`getParamHash`
- [x] **2.2.3 新增 `ProjectAsyncTaskStore`、`ProjectAsyncResultFileStore`**（实现 SPI，使用 `AsyncTaskMapper` / `ProjectFileMapper` / `FileStorage`）
  - 验收：结果文件写入统一存储 + 登记 `pmhub_project_file(type=async_result)`；销毁逻辑统一
- [x] **2.2.4 改造 `AsyncTaskServiceImpl` / `AsyncTaskService`**：保留 submit* 业务方法，内部委托 `AsyncTaskEngine`；删除 `generateTaskNo`、旧 paramHash 去重、重复的调度/销毁/清理/恢复代码
  - 验收：提交、去重、状态更新、下载销毁、过期清理、启动恢复均走 Engine；无重复代码
- [x] **2.2.5 7 个执行器改实现 `AsyncTaskHandler`**：`TaskExportAsyncExecutor`、`TaskImportAsyncExecutor`、`LedgerExportAsyncExecutor`、`TestCaseExportAsyncExecutor`、`TestCaseImportAsyncExecutor`、`PlanCaseExportAsyncExecutor`、`ReportExportAsyncExecutor`；结果文件统一走 `ProjectAsyncResultFileStore`；导出/导入按批调用 `ProgressReporter.mark`
  - 验收：删除内联 `buildResultFile`；导出/导入/错误报告结果内容与改造前一致；导入部分失败仍产出错误报告 xlsx；进度百分比在任务运行中可见
- [x] **2.2.6 删除 `AsyncTaskFileFactory`、project 包内 `AsyncTaskExecutionResult`、`AsyncTaskStatusEnum`**
  - 验收：grep 无残留引用；编译通过
- [x] **2.2.7 `AsyncTaskController`**：分页返回统一 `{list,total}` 并带 progress；新增 `@InnerAuth POST /project/async-task/inner/page`（按传入 `userId` 查询本库任务，不接受外部 userId 之外的未授权访问）
  - 验收：内部接口仅带正确 `from-source` 可调；普通 token 直接调被拒
- [x] **2.2.8 更新测试**：`AsyncTaskServiceImplTest`、`TaskImportAsyncExecutorTest` 适配新构造；新增导出/去重关键路径测试
  - 验收：project 模块单测全部通过

### 2.3 pmhub-workflow 接入

- [x] **2.3.1 SQL 脚本 workflow 部分**：`pmhub_workflow_async_task` 删 `task_no`、补 `project_id`/`dedup_key`/`error_message`/`create_by`/`update_by` + `uk_dedup_key` + `idx_user_time`
  - 验收：脚本只交付不执行；实体/表字段一致
- [x] **2.3.2 `WorkflowAsyncTask` 实体**：删 `taskNo`，新增 `dedupKey` 及补齐字段；`ApplyExportHandler` 结果文件名由 `taskName_taskNo.xlsx` 改为 `taskName_taskId前8位.xlsx`
  - 验收：编译通过；文件名规则无 taskNo 引用
- [x] **2.3.3 新增 `WorkflowAsyncTaskStore`、`WorkflowAsyncResultFileStore`**（结果落 `pmhub_apply_file` bizType=async_result）
  - 验收：结果文件落统一存储并登记；下载即销毁生效
- [x] **2.3.4 新增 `ApplyExportHandler`（实现 `AsyncTaskHandler`）**；改造 `WorkflowAsyncTaskService` 委托 Engine，删除重复的调度/清理/恢复/销毁代码，补齐去重
  - 验收：申报导出任务可创建/去重/执行/下载/过期清理；与 project 行为一致
- [x] **2.3.5 `WorkflowAsyncTaskController`**：分页带 progress；新增 `@InnerAuth POST /workflow/async-task/inner/page`；下载走 `DownloadWriter`
  - 验收：内部接口鉴权正确；下载响应头统一

### 2.4 Feign 通道

- [x] **2.4.1 新增 `pmhub-api-project` 模块**：`pom.xml`、`ProjectAsyncTaskFeignService`、`ProjectAsyncTaskFeignFallbackFactory`；根 `pom.xml` dependencyManagement、`pmhub-api/pom.xml` modules 增加配置
  - 验收：`mvn -pl pmhub-api/pmhub-api-project -am -DskipTests package` 通过
- [x] **2.4.2 `pmhub-api-workflow` 新增 `AsyncTaskFeignService` + `AsyncTaskFeignFallbackFactory`**（调 `/workflow/async-task/inner/page`）
  - 验收：接口路径与 DTO 与 workflow 内部接口一致；编译通过
- [x] **2.4.3 `pmhub-system/pom.xml` 增加 `pmhub-api-project`、`pmhub-api-workflow` 依赖**；Feign 客户端扫描生效
  - 验收：system 启动可注入两个 Feign 客户端；`FeignRequestInterceptor` 在异步线程不 NPE

### 2.5 pmhub-system 异步基座 + 任务中心聚合

- [x] **2.5.1 SQL 脚本 system 部分**：新建 `pmhub_system.sys_async_task`（字段与统一模型一致，含 `dedup_key` + `uk_dedup_key` + `idx_user_time`，无 `task_no`）
  - 验收：脚本只交付不执行；DDL 与实体一致
- [x] **2.5.2 新增 `SysAsyncTask`、`SysAsyncTaskMapper`、`SysAsyncTaskStore`、`SysAsyncResultFileStore`、`SysAsyncTaskQuery`**
  - 验收：结果文件登记 `sys_file_record(file_type=ASYNC_RESULT)`；不出现 `task_no`/`param_hash`
- [x] **2.5.3 新增 `TaskCenterService`**：并行调本地 `SysAsyncTaskStore.page` + `ProjectAsyncTaskFeignService.innerPage` + `AsyncTaskFeignService.innerPage`（`CompletableFuture`）；Feign 短超时（connect 1s / read 2s）；各源取前 `pageNum*pageSize` 合并排序切片；`total` 为三源之和；单源失败返回其余源并带 `degradedSources`
  - 验收：单测/集成验证：三源有数据时排序分页正确；模拟 project 超时仍返回其余两源且 `degradedSources` 含 `project`；`userId` 使用 system 登录态用户，不信任前端传入
- [x] **2.5.4 新增 `SysAsyncTaskController`**：`POST /system/async-task/page`（聚合，带 progress）、`GET /system/async-task/{taskId}`（详情）、`GET /system/async-task/result/{taskId}`（system 结果下载，`DownloadWriter` + 下载即销毁）
  - 验收：返回项含 `id/source/bizType/taskName/status/statusName/counts/errorMessage/time/progress/destroyed`；分页字段 `{list,total}`；下载归属校验正确
  - 说明：page / summary / delete / system result 下载已实现并冒烟通过；**2026-12-22 用户确认 `GET /system/async-task/{taskId}` 详情接口不做**，任务中心列表项已含展示所需字段，无详情弹窗需求
- [x] **2.5.5 新增 `systemIoExecutor` 线程池**（core2/max4/queue100，`CallerRunsPolicy`，优雅停机）
  - 验收：system 异步任务可提交执行；线程名 `pmhub-system-io-`
- [ ] **2.5.6 网关 `/inner/**` 策略按阶段 0 结论执行**（如需拦截则新增过滤器规则）
  - 验收：外部经网关访问 `/project/async-task/inner/page`、`/workflow/async-task/inner/page`、`/system/file-center/inner/*` 被拒绝
  - 说明：2026-12-21 用户确认网关不改、保持现状；继续由 `@InnerAuth` 校验 `from-source=inner` 保护，本项不再实施
- [x] **2.5.7 新增汇总与删除接口（Feign 聚合）**：
  - 业务分类枚举放 base-core：`PROJECT_TASK`（项目任务）、`PROJECT_LEDGER`（项目台账）、`TEST_MANAGE`（测试管理）、`WORKFLOW_APPLY`（申报审批）、`SYSTEM_MANAGE`（系统管理），按 `bizType` 映射 `category/categoryName`
  - 各源新增内部接口：`@InnerAuth GET /xxx/async-task/inner/summary?userId=`（返回该用户按 category 统计 `total/running/success/failed`）与 `@InnerAuth DELETE /xxx/async-task/inner/{taskId}?userId=`
  - system 新增 `GET /system/async-task/summary`（三源并行汇总合并）、`DELETE /system/async-task/{source}/{taskId}`（按 source 分发，system 本地处理或 Feign 调 project/workflow）
  - 删除规则：仅允许删除当前用户且终态（SUCCESS/PARTIAL/FAILED）任务；PENDING/RUNNING 返回中文提示“任务进行中，暂不能删除”；删除动作 = 清理未下载结果文件（物理文件 + 业务文件表逻辑删）→ 清理进度 Redis key → 任务逻辑删 `deleted=1`；任务不存在/非本人/来源非法有中文错误
  - 验收：单测覆盖 summary 合并、delete 分发与归属校验、运行中拒绝删除、删除后结果文件与进度 key 被清理且列表不再出现；`{ list, total }` 与 summary 结构符合文档 4.6

### 阶段 2 验收标准（整体）

- [x] `mvn -DskipTests package` 全量编译通过；base-core / project / workflow / system 单测全部通过（含 `AsyncTaskEngineTest`）
- [x] `cd pmhub-web && npm run build` 通过（此阶段前端可暂未切新接口，保持可编译）
- [x] Docker/本地启动三服务 + 网关 + Redis，接口冒烟：
  - `POST /auth/login` → `GET /system/user/getInfo` 正常
  - 用同一参数连续提交同一导出任务（间隔 < 1s 并发两次）只生成 1 个任务，第二次返回 `reused=true`
  - 任务完成后再用相同参数提交，生成新任务成功
  - 任务下载一次成功后再次下载返回“文件已被下载或已过期”；物理文件、结果文件表记录、任务 `destroyed=1` 三者一致
  - 停掉 project 服务调用 `/system/async-task/page` 仍返回 system/workflow 任务并提示降级

---

## 阶段 3：system 同步导出迁移 + 进度条 + 前端切换

### 3.1 system 8 类导出改异步

- [x] **3.1.1 新增 `SysExportBizTypeEnum`**（8 个 bizType + 中文任务名 + sheet 名）与 `SystemExportHandler`（实现 `AsyncTaskHandler`）
  - 能力：按 bizType 反序列化查询参数（去分页）→ 分页查数据（日志类每 2000 行通过 `ExcelUtil.beginPageExport / appendPageRows / finishPageExport` 逐页追加写）→ `ProgressReporter.setTotal / markRange` → `SysAsyncResultFileStore.save` → 返回结果
  - 验收：8 种导出结果列与改造前一致（表头、字段、数据范围、排序）；导出过程进度可见（登录日志 1140 行实测 43% → 88% → 100%）；大日志导出不一次性加载导致内存暴涨
  - 验证：新增 `SystemExportHandlerTest`（4 项）覆盖八类支持、分页写盘/进度/不重置阶段、空结果、非法 bizType 与非法参数；八类导出接口实测全部 SUCCESS 并下载 xlsx
- [x] **3.1.2 修改 8 个 Controller 的 `/export`**：`SysUserController`、`SysRoleController`、`SysConfigController`、`SysDictTypeController`、`SysDictDataController`、`SysPostController`、`SysOperlogController`、`SysLogininforController`
  - 要求：URL 不变；保留 `@RequiresPermissions`、`@Log`；方法体改为提交异步任务返回任务对象（含 `taskId`、`reused`）；移除 `ExportLimitUtils` 与同步 `ExcelUtil.exportExcel(response, ...)`
  - 验收：调用 `/system/user/export` 返回 JSON 任务对象而非文件流；相同查询条件并发提交只生成一个任务；导出结果数据权限与当前登录用户一致
  - 验证：新增 `SystemExportServiceTest`（3 项）覆盖参数清理（分页/空白/空 Map）、登录人透传、空查询、taskId/reused/progress 返回；八类接口均返回 `{code:200,data:{taskId,reused,progress}}`，实际任务中心与下载通过
- [x] **3.1.3 删除 `ProjectLedgerController.export` 同步接口**
  - 验收：grep 前端无调用；Ledger 页面仍走 `/project/async-task/ledger/export` 正常
  - 验证：`POST /project/ledger/export` 经网关返回 HTTP 404 `请求的地址不存在`
- [x] **3.1.4 删除 `ExportLimitUtils.java`**
  - 验收：grep 无引用残留；全量编译通过
  - 验证：全仓无引用，文件已删除，后端正向全量编译/打包通过

### 3.2 前端任务中心与导出入口切换

- [x] **3.2.1 `src/api/asyncTask.js`**：新增 `systemAsyncTaskPageApi`（`POST /system/async-task/page`）、`systemAsyncTaskSummaryApi`、`deleteAsyncTaskApi`；`asyncTaskResultApi(taskId, source, onProgress)` 支持 `project|workflow|system`；上传/下载接口支持进度回调
  - 验收：导出函数名与参数在页面中引用正确；`npm run build` 通过
- [x] **3.2.2 `src/api/system.js`、`src/api/systemAdmin.js`**：`userExportApi`、`roleExportApi` 与 6 个系统导出 api 由 blob POST 改为普通 POST 返回任务；删除 `avatarUploadApi`（如阶段 1 未删）
  - 验收：调用返回任务 JSON（`taskId`、`reused`）
- [x] **3.2.3 `pages/system/Users.jsx`、`Roles.jsx`、`SystemSettings.jsx`**：导出按钮改调异步接口，成功提示“导出任务已创建，可在任务中心查看/下载”，`reused=true` 提示“已有相同任务处理中”
  - 验收：点击导出不触发文件下载；任务中心可见新任务；无控制台报错
  - 验证：浏览器点击用户管理“导出”出现“导出任务已创建，可在任务中心查看/下载”，任务中心出现“用户导出（SYS_USER_EXPORT）”任务，状态 SUCCESS 20 条
- [x] **3.2.4 新建任务中心独立页面 `src/pages/system/TaskCenter.jsx`**：
  - 系统管理菜单/侧栏/路由新增“任务中心”入口（按现有路由与菜单配置方式接入，不新增 UI 库）
  - 顶部汇总卡片：全部 / 运行中 / 成功 / 失败；业务分类 Tab：全部 / 项目任务 / 项目台账 / 测试管理 / 申报审批 / 系统管理（带各分类数量）
  - 列表：任务名称、来源服务、业务类型、状态徽标、进度条（运行中百分比，终态显示成功/失败条数）、创建时间、完成时间、操作（下载、删除）；支持状态筛选、业务类型筛选、分页；2 秒轮询刷新（含进度）
  - 下载：按 `item.source` 调用 `/project|workflow|system/async-task/result/{id}`（XHR 带下载进度）；下载成功/失败中文提示
  - 删除：操作按钮带二次确认；运行中（PENDING/RUNNING）按钮禁用并提示不可删；调 `DELETE /system/async-task/{source}/{taskId}`，成功后刷新列表与汇总，失败中文提示
  - `degradedSources` 非空时页面顶部提示“xx 服务暂不可用，已展示其余任务”
  - 验收：浏览器验证分类 Tab、汇总数字、分页、筛选、进度条、下载、删除（终态可删 / 运行中不可删 / 二次确认）、降级提示全部正常；无控制台报错
  - 验证（2026-12-21）：`/system/task-center` 打开正常，14 条聚合任务、6 个分类 Tab 数量与 4 张汇总卡一致；切“系统管理 1”仅剩系统任务；点击下载后任务行刷新为已销毁并移除下载按钮；点击删除出现“删除任务”确认弹窗，确认后列表刷新并提示“任务已删除”；截图 `docs/screenshots/stage3-task-center.png`。过程中发现操作列被横向滚动遮挡，已调整列宽与时间展示（`fmtDateTime`），复验完整显示
- [x] **3.2.5 删除旧入口与旧抽屉**：删除 `src/components/AsyncTaskDrawer.jsx`；`src/layout/Topbar.jsx` 移除“异步任务中心”菜单项及抽屉引用；`src/pages/Apply.jsx` 移除内嵌抽屉实例，导出成功提示改为“可在 系统管理 → 任务中心 查看进度/下载”
  - 验收：grep 无 `AsyncTaskDrawer` 引用；Topbar 不再出现旧入口；Apply 页面导出流程正常且有新文案提示；`npm run build` 通过
  - 验证：`AsyncTaskDrawer.jsx` 已删除，全仓 grep 无引用；Topbar 用户菜单已无旧入口；`npm run build` 通过
- [x] **3.2.6 `src/components/file/ProgressBar.jsx`**（或复用现有样式）：支持百分比和 indeterminate 两种模式
  - 验收：视觉与现有 UI 风格一致，无 AI 化风格；任务中心、上传、下载处复用一致

### 3.3 上传/下载/导入/导出进度条

- [x] **3.3.1 `src/lib/http.js` 下载改 XHR**：`responseType=blob` + `onprogress`，识别 JSON 错误体；`src/lib/download.js` 增加带进度下载方法；`ExportButton`/`ImportButton`/任务中心/文件中心/项目文件下载处接入进度展示
  - 验收：下载任务结果/项目文件时能看到进度；后端未返回 `Content-Length` 时显示 indeterminate；下载失败仍提示错误文案
  - 验证：`npm run build` 通过；任务中心点击下载经 XHR 成功处理 blob 并刷新销毁状态；文件中心与项目文件（单文件/批量 zip）已接入 `ProgressBar`
- [x] **3.3.2 `components/file/FileUpload.jsx`**：上传进度条（XHR `upload.onprogress`）正确显示、完成后隐藏；不改变上传校验与提交逻辑
  - 验收：上传大文件能看到百分比；上传失败有提示
  - 验证：`FileUpload.jsx` 复用 `ProgressBar` 展示加权 0–99% 上传进度，完成后隐藏；`npm run build` 通过（本轮未重复做浏览器上传压力验证）
- [x] **3.3.3 任务进度展示联调**：`TaskCenter.jsx` 渲染 `progress: {percent, processed, total, stage}`；导入/导出任务运行中 2s 轮询更新，终态显示 100% 或失败
  - 验收：导出/导入进行中可见进度递增；阶段文案为中文（排队中/处理中/生成文件/已完成/失败）
  - 验证：登录日志导出 1140 行实测进度 43% → 88% → 100%，任务列表 2s 轮询读取 progress

### 阶段 3 验收标准（整体）

- [x] `mvn -DskipTests package` 全量编译通过；`cd pmhub-web && npm run build` 通过（2026-12-21）
- [x] 浏览器验证（admin/123456）：
  - system 8 类导出全部可创建异步任务、在任务中心看到进度与结果并下载成功（接口实测八类 SUCCESS 并下载 xlsx；任务中心界面实测用户导出 + 下载销毁；登录日志导出进度实时递增）
  - 相同条件连续/并发点击导出只生成一个任务并提示复用（单元测试 `AsyncTaskEngineTest` / `SystemExportServiceTest` 覆盖，前端 `ExportButton` 已处理 `reused`）
  - project 任务导出/导入、台账导出、测试用例/计划/报告导出、workflow 申报导出均在任务中心展示且可下载（任务中心聚合列表实测含 project/workflow 历史任务；阶段 2 已逐项冒烟）
  - 上传文件/下载文件有进度条；导入/导出任务有真实进度条（任务中心、文件中心、项目文件下载与 FileUpload 已接入 ProgressBar；上传/下载小文件瞬时完成，未单独留进度中截图）
  - 任务中心（系统管理 → 任务中心 独立页面）：按业务分类 Tab 展示 + 汇总统计 + 下载 + 删除均正常；Topbar/Apply 旧入口与抽屉已不存在；停掉 project 或 workflow 时页面其余任务仍可见并提示降级（分类筛选/下载/删除确认/列表刷新已浏览器验证，降级提示阶段 2 已接口验证）
- [x] 交付物核对：`sql/2026-12-21-async-task-unify.sql`、`sql/2026-12-21-file-register-status.sql` 已写好且不执行

---

## 阶段 4：集成验证与交付

- [x] **4.1 后端编译与单测**：`mvn -DskipTests package`；重点模块单测全部通过
  - 验收：命令输出 BUILD SUCCESS，无跳过失败用例
  - 验证（2026-12-22）：`mvn -o test` BUILD SUCCESS（project 147、workflow 6、monitor 47、system 7 等模块全部通过，0 failures / 0 errors）；停五服务后 `mvn -o -DskipTests package` BUILD SUCCESS；重启 auth 6800 / system 6801 / project 6806 / workflow 6808 / gateway 6880 端口全部就绪。日志：`logs/stage4-mvn-test.log`、`logs/stage4-mvn-package.log`
- [x] **4.2 前端构建**：`cd pmhub-web && npm run build`
  - 验收：构建成功无报错
  - 验证（2026-12-22）：`npm run build` 成功，`built in 42.63s`。日志：`logs/stage4-web-build.log`
- [x] **4.3 浏览器全链路验证**（按 `AGENTS.md` 要求保存截图/DOM/接口验证结论）
  - 覆盖：登录 → 项目文件上传/版本/下载/批量 zip → 申报附件上传/绑定/下载 → 文件中心分页/下载/缺失筛选/登记失败重试 → 各业务导出/导入（进度、下载、销毁、重复下载提示、相同参数去重）→ system 8 类导出 → 任务中心聚合（三服务/降级）→ 模板下载
  - 验收：全部通过，发现问题已修复并复验，问题与修复记录写入本文档
  - 验证（2026-12-22）：见下方“阶段 4 验证记录”；截图 `docs/screenshots/stage4-task-center.png`
- [x] **4.4 交付前自查**（对照 `AGENTS.md` 第 6 节）
  - 无改动与本需求无关的文件
  - 新增接口有入参校验与空值处理
  - 页面动作真实落库，失败时有提示
  - 更新受影响文档/脚本（含本任务清单勾选、决策记录）
  - 验收：逐项自查打勾
  - 自查结论（2026-12-22）：本阶段未引入无关改动；新增/改造接口均带 DTO 校验、空值/归属校验与统一 `AjaxResult`（异常由全局异常处理返回）；上传、登记重试、导出/导入、任务下载/删除均真实调用后端落库，失败返回中文提示；任务清单、决策记录、设计文档与交付说明已同步；仓库 `git status` 存在历史未提交变更（非本需求引入），无法用 git 干净状态作为唯一基线
- [x] **4.5 交付说明**：列出 SQL 执行顺序（`2026-12-21-file-register-status.sql` → `2026-12-21-async-task-unify.sql`，由用户线上执行）、变更摘要、未覆盖项说明
  - 验收：用户可据此自行执行 SQL 并验证
  - 交付：已生成 `docs/file-io-unified-refactor-delivery.md`，包含 SQL 执行顺序、变更摘要、验证结论、未覆盖项与上线注意点

---

## 决策记录（执行中填写）

| 日期 | 事项 | 结论 |
|---|---|---|
| 2026-12-21 | 头像上传功能 | 确认死代码，整套删除（后端接口/Service/Mapper/配置/前端 API） |
| 2026-12-21 | 任务中心查询方式 | system 通过 Feign 内部调用聚合 project / workflow + 本地 system 任务 |
| 2026-12-21 | 去重字段 | 删除 `task_no`、不保留 `param_hash`；仅用 `dedup_key`（运行中有效 + 唯一索引 + Redis SETNX EX） |
| 2026-12-21 | 下载防重 | 不做，仅保留“下载即销毁”的原子条件更新 |
| 2026-12-21 | 上传登记 | 保留注册但改旁路最终一致，失败按类型重试 + 前端展示登记失败 |
| 2026-12-21 | 进度条 | 导入/导出使用 Redis Bitmap；上传/下载使用 XHR 流式进度；分片断点续传列入二期 |
| 2026-12-21 | 任务中心页面 | 放入系统管理为独立页面（分类 Tab + 汇总 + 删除按钮），删除 `AsyncTaskDrawer.jsx` 及 Topbar/Apply 旧入口；不采用旧抽屉 |
| 2026-12-21 | 删除任务规则 | 仅本人且终态任务可删；运行中禁止删除；删除清理未下载结果文件 + 进度 key + 逻辑删 `deleted=1` |
| 2026-12-21 | 待确认 0.1–0.4 | 0.2 已确认：网关 `/inner/**` 保持现状不改；其余待补充 |
| 2026-12-22 | `GET /system/async-task/{taskId}` 详情接口 | 确认不做，任务中心列表字段已满足展示需要 |
| 2026-12-22 | `AsyncTaskEngine` 边界测试范围 | 确认只补线程池复用时的登录态/MDC 隔离用例；Redis 异常、残留 key、启动恢复等边界用例不做 |
| 2026-12-23 | 任务去重简化 | 按“防重复提交而非并发互斥”定位简化：Redis `SETNX EX` 失败直接拒绝重复提交；Redis 异常降级数据库；移除 `GET`/Lua 比较删除/残留 key 重试/复用旧任务；数据库 `dedup_key` 查询 + `uk_dedup_key` 唯一索引兜底；终态与失败路径普通 `DEL` + TTL |
| 2026-12-24 | 项目列表导出入口 | 项目列表页原 `downloadCsv` 改为统一异步导出：新增 `PROJECT_EXPORT`、`PROJECT_MANAGE` 项目管理分类、`POST /project/async-task/project/export`、`ProjectExportAsyncExecutor` 与 `ProjectExportVO`；前端移除本地 CSV 生成逻辑，统一进任务中心下载 |

---

## 验证记录（执行中填写）

| 日期 | 阶段 | 验证内容 | 结论/截图位置 |
|---|---|---|---|
| 2026-12-21 | 阶段 1 | 1.1–1.5 代码实现；`mvn -o -DskipTests test-compile` 全量通过（`package` 因本机运行中服务占用 gateway jar 无法 repackage）；单测 `UploadValidatorTest`(7)、`DownloadWriterTest`(3)、`FileNameSanitizerTest`(5)、`LocalFileStorageTest`(6)、`ProjectFileAccessGuardTest`(5)、`AsyncTaskServiceImplTest`(10)、`ProjectTaskServiceImplExportTest`(1) 共 37 项全部通过；`npm run build` 通过 | 浏览器验证待做（需重启三服务并先执行 `sql/2026-12-21-file-register-status.sql`，遵循“线上只交付 SQL 不执行”约定） |
| 2026-12-21 | 阶段 1 | 本地开发库执行 `sql/2026-12-21-file-register-status.sql`（库名修正为反引号 `pmhub-project`/`pmhub-workflow`，两表补 4 列并回填存量 `register_status=1`）；停服后 `mvn -o -q -DskipTests package` BUILD SUCCESS；重启 auth/system/project/workflow/gateway 五服务 | 本地开发库已执行，线上仍只交付脚本不执行 |
| 2026-12-21 | 阶段 1 | API 冒烟：`POST /auth/login` 200；`POST /system/user/profile/avatar` 404；`POST /system/file-center/page` 返回 `{list,total,stats}`；项目上传成功并旁路登记 `register_status=1`；停 system 后上传仍成功且 `register_status=0, retry_count=1`，重启后手动重试成功并写 `sys_file_record`；项目单文件下载/批量 zip 响应头与内容正确；申报附件上传成功并登记 | 通过（根目录一致时下载成功；不一致时文件中心报缺失，见 1.2.2） |
| 2026-12-21 | 阶段 1 | 浏览器验证：项目“我要offer → 文件”页列表正常；数据库模拟登记失败后页面出现“未同步到文件中心 + 重试”，点击重试后徽标消失、`register_status=1, error=NULL`、`sys_file_record` 生成记录；申报单 `a-2026-0412` 详情页附件同样显示登记失败并重试成功；文件中心页面 `/system/files` 统计与列表正常 | 通过；截图 `docs/screenshots/stage1-project-file-register-failed.png`、`stage1-apply-file-register-failed.png`、`stage1-file-center.png`。遗留测试数据：项目“我要offer”下 3 个验证 txt 及申报附件 1 条未清理 |
| 2026-12-21 | 阶段 1 | Nacos 配置核查：`application-dev.yml` `pmhub.profile: /data/uploadPath`；system/workflow dev 配置覆盖为 `./upload`；project 未覆盖 | 不一致待拍板（见 1.2.2），未修改 Nacos |
| 2026-12-21 | 阶段 2 | DDL：`sql/2026-12-21-async-task-unify.sql` 本地开发库执行成功（project 9 条、workflow 3 条旧数据迁移，无 PENDING/RUNNING）；备份在 `logs/backup-async-task-*.sql` | 通过（线上只交付脚本不执行） |
| 2026-12-21 | 阶段 2 | 全量 `mvn -o test`：BUILD SUCCESS；project 146 项（含新增 `AsyncTaskEngineTest` 7、`AsyncTaskServiceImplTest` 6、`TaskImportAsyncExecutorTest` 5）、workflow 6 项、monitor 47 项、base-core 15 项全部通过；修复阶段1遗留 `ApplyFileServiceTest` 缺少 `ApplyFileRegisterService` mock 的注入问题 | 通过；`AsyncTaskEngineTest` 已覆盖首次提交、DB 去重复用、唯一索引冲突回查、执行失败、运行中拒绝删除、终态删除清理结果文件、dedupKey 规范化；Redis 残留 key 重试/Redis 异常降级/启动恢复/线程上下文隔离尚未单独补用例 |
| 2026-12-21 | 阶段 2 | 停掉旧五服务后 `mvn -o -q -DskipTests package` 全量打包通过；按 Nacos 统一配置（`/data/uploadPath`）重启 auth 6800/system 6801/project 6806/workflow 6808/gateway 6880 | 通过；启动时发现 `SysAsyncTaskMapper` 放 `system.async` 包未被 `@MapperScan("com.laigeoffer.pmhub.**.mapper")` 扫描，已移至 `system.mapper` 包并重启成功 |
| 2026-12-21 | 阶段 2 | API 冒烟：`POST /system/async-task/page` 聚合返回 project/workflow 历史任务共 11 条、按时间倒序、带 `category/categoryName/statusName/progress`；`GET /system/async-task/summary` 分类汇总正确；`POST /project/async-task/task/export-all` 连续两次同一任务 id，第二次 `reused=true`；完成后 `progress=DONE/100`；下载一次 4396 字节成功，再次下载返回“结果文件已被下载或已过期，请重新发起”，DB `destroyed=1`；终态后同参数再次提交生成新任务 id；`POST /workflow/async-task/apply/export` 成功，任务中心可见 `source=workflow`，下载 4488 字节成功；`DELETE /system/async-task/workflow/{id}` 成功且 DB `deleted=1`、结果文件 `pmhub_apply_file.deleted=1`；停 project 后 `/system/async-task/page` 与 `/summary` 均返回 `degradedSources=["project"]` 且其余来源正常展示 | 通过；冒烟产出临时文件 `logs/stage2-task-export.xlsx`、`logs/stage2-apply-export.xlsx`；本地库保留 2 条验证任务（1 条 project 已完成未删、1 条 workflow 已逻辑删） |
| 2026-12-21 | 阶段 3 | 后端：`SystemExportHandler` 修复首屏取总数后 `reporter.init` 重置阶段问题，改为 `setTotal + setStage(PROCESSING)`；新增 `SystemExportHandlerTest`(4)、`SystemExportServiceTest`(3)；全量 `mvn -o test` BUILD SUCCESS（system 7 项 + project/workflow/base/monitor 既有全部通过）；停五服务后 `mvn -o -DskipTests package` BUILD SUCCESS；重启 auth 6800/system 6801/project 6806/workflow 6808/gateway 6880；`npm run build` 通过 | 通过 |
| 2026-12-21 | 阶段 3 | API 冒烟：8 类 system 导出接口返回 `{taskId,reused,progress}`，任务中心分页/汇总显示来源 `system`；依次下载八类 xlsx 成功（user 5523B/20 行、role 4072B/6、config 4082B/5、dictType 4073B/9、dictData 4911B/26、post 4011B/6、operlog 3913B/0、logininfor 47634B/1140）；登录日志导出过程中轮询进度 497/1140(43%) → 1004/1140(88%) → 1140/1140(100%)；`POST /project/ledger/export` 返回 404 | 通过；产出 `logs/stage3-*.xlsx`、`logs/.token3` |
| 2026-12-21 | 阶段 3 | 浏览器验证任务中心 `/system/task-center`：14 条聚合任务、分类 Tab、汇总卡、业务分类筛选、下载销毁刷新、删除二次确认与“任务已删除”提示、用户管理导出按钮成功提示与新建任务展示均正常；发现操作列被横向滚动遮挡已调列宽/改 `fmtDateTime` 后复验；截图 `docs/screenshots/stage3-task-center.png` | 通过；FileCenter/ProjectFiles 已接下载进度，小文件瞬时完成未单独截图；FileUpload 上传进度沿用既有实现+构建验证 |
| 2026-12-22 | 阶段 2 补充 | `AsyncTaskEngineTest` 新增线程池复用上下文隔离用例：同一单线程池先后执行用户 A/trace-A 与用户 B/trace-B 两个任务，断言各自读取正确且任务结束后池线程登录态与 MDC 已清理；`mvn -o -q -pl pmhub-modules/pmhub-project -am test -Dtest=AsyncTaskEngineTest` 通过（Tests run: 8, Failures: 0, Errors: 0） | 通过；按用户决定不补其余 Redis/启动恢复边界用例，详情接口不做 |
| 2026-12-22 | 阶段 4 | 后端全量单测 `mvn -o test` BUILD SUCCESS（project 147、workflow 6、monitor 47、system 7 等）；停五服务后 `mvn -o -DskipTests package` BUILD SUCCESS；重启五服务端口 6800/6801/6806/6808/6880 均就绪；`cd pmhub-web && npm run build` 成功（built in 42.63s） | 通过；日志 `logs/stage4-mvn-test.log`、`logs/stage4-mvn-package.log`、`logs/stage4-web-build.log` |
| 2026-12-22 | 阶段 4 | 浏览器验证（admin/123456）：项目「我要offer → 文件」上传 `stage4-project-upload.txt` 成功，历史版本弹窗上传同名新版本 v2 成功并展示 v1/v2 与下载按钮，点击版本下载与“下载全部”网络请求 `/project/file/download/{id}`、`/project/file/batch-download` 均 `ok` | 通过；DOM/AX 与网络请求核验 |
| 2026-12-22 | 阶段 4 | 浏览器验证申报附件：`/apply` 打开发起申报表单上传 `stage4-apply-attachment.txt`，列表立即显示已上传文件；填写项目名保存草稿生成 `SB202612220001`，进入详情 `申报材料` 可见该附件，点击“下载附件”请求 `/workflow/apply/file/download/{id}` 状态 `ok` | 通过（上传、绑定、详情展示、下载全链路） |
| 2026-12-22 | 阶段 4 | 浏览器验证文件中心 `/system/files`：共 13 条、第 2 页可翻页且下一页禁用、按“项目文件”筛选后仅剩 8 条项目文件且统计一致；新上传文件状态“正常”，点击下载请求 `/system/file-center/download/{id}` 状态 `ok`；缺失文件行展示“文件缺失”且下载按钮禁用 | 通过（登记失败重试沿用阶段 1 浏览器验证 `docs/screenshots/stage1-project-file-register-failed.png`、`stage1-apply-file-register-failed.png`，本轮未重复造故障） |
| 2026-12-22 | 阶段 4 | 浏览器验证导出与任务中心：`/ledger` 点击“导出当前筛选”生成项目台账导出任务；任务中心 `/system/task-center` 显示按来源/业务分类 Tab“全部 20 / 项目任务 0 / 项目台账 3 / 测试管理 6 / 申报审批 3 / 系统管理 8”；下载项目台账结果请求 `/project/async-task/result/{id}` 状态 `ok`，下载后按钮消失（下载即销毁）；切“申报审批”Tab 仅显示 3 条申报导出任务；阶段 3 已实测 system 8 类导出、相同参数复用与登录日志进度 43%→88%→100%，阶段 2 已实测重复下载提示与 project/workflow 任务导入导出 | 通过；截图 `docs/screenshots/stage4-task-center.png` |
| 2026-12-22 | 阶段 4 | 浏览器验证降级与恢复：临时停止 project 服务（6806）后刷新任务中心，顶部出现“项目服务暂不可用，已展示其余任务”，其余来源任务正常展示（全部 11 条）；重启 project 等待 6806 就绪后刷新，降级提示消失且恢复“全部 20 / 项目任务 0 / 项目台账 3 / 测试管理 6 / 申报审批 3 / 系统管理 8” | 通过 |
| 2026-12-22 | 阶段 4 | 浏览器验证模板下载：`/test/cases` 进入“项目管理平台-用例库” → 展开“导入用例” → 点击“下载导入模板”，请求 `/project/test/case/import/template` 状态 `ok` | 通过 |
| 2026-12-22 | 阶段 4 | 交付前自查：核对两脚本存在、五服务端口正常、关键页面真实调后端并落库；生成交付说明 `docs/file-io-unified-refactor-delivery.md`；任务清单阶段 4 全部勾选 | 通过 |
| 2026-12-24 | 项目列表导出统一 | 后端新增项目列表异步导出并接入任务中心；定向单测 `AsyncTaskServiceImplTest`(7)+`ProjectExportAsyncExecutorTest`(2) 通过；前端 `npm run build` 通过；停五服务后重新 `mvn -o -q -DskipTests package` 并重启，端口均就绪；接口提交 `PROJECT_EXPORT` 成功（10 条），任务中心 `category=PROJECT_MANAGE`、状态 `SUCCESS`，下载结果 xlsx 4601B；浏览器 `/projects` 点击导出发出 `POST /dev-api/project/async-task/project/export` 并提示“导出任务已创建，可在异步任务中心下载”，任务中心显示“项目管理 2”和项目列表导出任务 | 通过；日志 `logs/project-export-test.log`、`logs/project-export-web-build.log`、`logs/project-export-mvn-package.log`、`logs/project-export-test.xlsx` |
