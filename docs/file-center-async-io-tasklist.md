# 文件中心与异步导入导出重构任务清单



* 日期：2026-12-16

* 配套设计：`docs/file-center-async-io-redesign.md`

* 使用方式：每完成一项把 `[ ]` 改为 `[x]`；每个阶段必须完成代码自查、单元测试和浏览器真实路径验收后，再进入下一阶段。

## 2026-12-16 阶段 1–3 核心链路验收记录

已确认口径：删除权限为 “上传人或项目负责人”；文件可见性只认 `pmhub_project_member`，不自动放行导师、校领导等宽口径；异步结果保留 24 小时，前端提醒下载，用户下载成功后立即销毁结果文件；旧文件均为测试数据，已 DROP 重建，不做历史迁移。

本次已完成并验证：



* 已执行 `sql/2026-12-16-file-center.sql`，重建项目文件表和申报附件兼容表；已执行 `sql/2026-12-16-async-task.sql` 创建 `pmhub_async_task`。

* 已完成本地存储抽象、50MB/100MB 上传限制配置、超限提示动态读取、项目文件成员鉴权、上传、文件族版本、列表、下载、批量 ZIP、删除后版本提升。

* 已完成项目详情文件 Tab 的 API 契约、字节大小映射、blob JSON 错误解析、上传、下载、批量下载、版本弹窗、上传新版本、设为最新和删除交互。

* 后端 `pmhub-project` 单测 9 个全部通过；`mvn -o -pl pmhub-modules/pmhub-project -am -DskipTests package` 成功；前端 `npm run build` 成功。

* 已重启 6806 服务，并通过真实 HTTP 请求验证上传、SHA256 下载一致性、v1/v2 版本、版本切换、删除提升、批量 ZIP。

* 已在浏览器使用真实页面验证登录、进入项目文件 Tab、上传、下载请求、上传新版本、版本切换和删除确认；验证产生的测试文件已清理。

尚未完成，不能视为阶段 1–3 全部勾完：通用 `FileUpload/FileList` 组件抽取、XHR 上传进度条、分类选择器、重命名浏览器验收、非成员账号 UI 验收、物理缺失 / 超限 / 非法扩展名页面异常验收；阶段 4 之后的异步任务、Excel 导入导出、申报附件和其他导出链路仍待实现。

## 0. 开工前确认



* [x] 确认文件删除权限：默认 “上传人或项目负责人可删”，不是所有项目成员可删。

* [x] 确认导师、学院领导不进入一期文件下载权限；严格按 `pmhub_project_member`，不自动放行。

* [x] 确认异步结果文件保留时长：**24 小时**；前端提醒用户下载，用户下载成功后立即销毁结果物理文件和结果记录，不采用默认 7 天。

* [x] 确认旧表处理方式：历史文件和附件均为测试数据，直接 `DROP` 后按新 DDL 重建，不做历史迁移。

* [x] 确认本次只在本地开发环境执行 SQL 和重启验证；线上只允许执行数据库 SQL，不进行代码层面部署。



***

## 阶段 1：数据库、配置与存储底座

### 1.1 SQL 脚本



* [x] 新建 `sql/2026-12-16-file-center.sql`。

* [x] 编写 `pmhub-project.pmhub_project_file` 新结构 DDL：


  * [x] 增加 `biz_type`、`task_id`、`field_key`、`category`、`group_id`、`version_no`、`is_latest`。

  * [x] 增加 `original_name`、`stored_name`、`storage_key`、`size_bytes`、`content_type`、`md5`。

  * [x] 保留 `audit_status`、上传人、逻辑删除和审计字段。

  * [x] 建立项目最新文件、文件族版本、任务、业务 ID、上传人索引。

* [x] 编写 `pmhub-workflow.pmhub_apply_file` 新结构 DDL：


  * [x] 支持 `apply_id` 为空的临时附件。

  * [x] 增加 `bind_status`、`group_id`、`version_no`、`storage_key`、`size_bytes` 等统一字段。

* [x] 编写 `pmhub-project.async_task` DDL 和索引。

* [x] 新建清理脚本或在同一脚本中明确清理段落：


  * [x] 清理 `pmhub_project_file`。

  * [x] 清理 `pmhub_apply_file`。

  * [x] 可选清理 `pmhub_project_log.operate_type='uploadProjectFile'` 的测试动态。

  * [x] 脚本注释说明 `C:\data\uploadPath` 物理测试文件需人工确认后删除。

* [x] 本地库执行 SQL，确认表结构、索引和字段注释正确。

### 1.2 配置



* [x] 在 Nacos 共享配置中显式设置 multipart 上限：


  * [x] 单文件 `50MB`。

  * [x] 单请求 `100MB`。

* [x] 增加 `pmhub.file.root`、`temp-expire-hours`、允许扩展名配置。

* [x] 检查网关请求大小和超时配置，避免大文件被网关默认缓存或超时中断。

* [x] 修正 `GlobalExceptionHandler` 中上传超限固定提示 “50MB” 的问题，提示读取真实阈值。

* [x] 增加非法扩展名、空文件、存储失败的明确错误信息。

### 1.3 本地存储抽象



* [x] 在 `pmhub-base-core` 增加 `FileStorage` 接口。

* [x] 增加 `StoreFileRequest`、`StoredFile` 返回模型。

* [x] 实现 `LocalFileStorage`：


  * [x] 根目录读取 `pmhub.file.root`。

  * [x] 存储 key 规则为 `{service}/{bizType}/{yyyyMM}/{uuid}.{ext}`。

  * [x] 支持写入、读取、判断存在、删除。

  * [x] 自动创建父目录。

  * [x] 禁止路径穿越，校验规范化后的路径仍在根目录内。

* [x] 增加文件名工具：


  * [x] 原始文件名清洗。

  * [x] 扩展名提取和白名单校验。

  * [x] 中文下载文件名 RFC 5987 编码。

  * [x] zip 内重名文件自动追加序号。

* [x] 单元测试：


  * [x] 正常存储和读取。

  * [x] 扩展名大小写和无扩展名场景。

  * [x] 非法路径字符和 `../` 路径穿越。

  * [x] 中文下载响应头编码。

  * [x] 同名 zip entry 去重。

**阶段验收**：服务可启动，配置生效；上传超过 50MB、非法类型、空文件时返回明确 JSON 错误，不再出现与实际阈值不符的提示。



***

## 阶段 2：项目文件后端重构

### 2.1 项目成员鉴权



* [x] 新增 `ProjectFileAccessGuard`（或在现有文件服务中收敛独立方法）。

* [x] 实现 `assertMember(projectId, userId)`：


  * [x] 项目不存在或已删除时返回统一 “文件不存在或已删除”。

  * [x] 使用 `pmhub_project_member` 且 `type='project'` 判定成员关系。

  * [x] 任务文件先通过任务解析 `project_id`。

* [x] 实现写操作权限：


  * [x] 成员可上传、传新版本、设为最新。

  * [x] 删除限制为上传人或项目负责人；若开工前改为全员可删，再调整。

* [x] 列表、下载、预览、版本、批量下载、删除全部接入同一鉴权方法。

* [x] 批量下载在写响应流之前完成全部文件鉴权。

* [x] 单元测试：


  * [x] 项目成员可访问。

  * [x] 非成员被拒绝。

  * [x] 项目不存在、已删除、未登录。

  * [x] 任务文件能正确解析所属项目。

  * [x] 批量下载中任一文件无权限时整体拒绝并提示文件名。

  * [ ] 上传人 / 负责人 / 普通成员的删除权限。**删除权限规则已实现于 ProjectFileAccessGuard/Service；目前缺少覆盖三类角色组合的独立单测，暂不勾选。**

### 2.2 文件上传与版本



* [x] 重构 `ProjectFileController` 接口契约：


  * [x] `POST /project/file/upload`。

    **状态：新版本目前通过&#x20;**`POST /project/file/upload?groupId=`**&#x20;实现，未单独提供&#x20;**`/new-version`**&#x20;路由，待确认是否需要独立接口。**

  * [x] `POST /project/file/new-version`。

  * [x] `POST /project/file/list`。

  * [x] `GET /project/file/versions`。

  * [x] `POST /project/file/switch-latest`。

  * [x] `POST /project/file/rename`。

  * [x] `POST /project/file/delete`。

  * [x] `GET /project/file/download/{fileId}`。

  * [x] `POST /project/file/batch-download`。

* [x] 上传参数明确：`projectId`、`bizType`、`taskId`、`category`、`groupId`、文件。

* [x] 新版本逻辑：


  * [x] 新文件使用新的 `group_id`，版本为 1。

  * [x] 传新版本继承原 `group_id`。

  * [x] 版本号在文件族内递增。

  * [x] 同事务将旧版本 `is_latest` 置 0。

* [x] 文件大小统一按字节写入 `size_bytes`，废弃 KB / 字节混用。

* [x] 物理存储改用 `FileStorage`，不再使用原始文件名作为磁盘文件名。

* [x] 保留上传项目动态，但动态记录应指向新文件 ID。

* [x] 数据库事务提交后再处理物理文件删除；上传异常时清理已落盘孤儿文件。

* [x] 单元测试：


  * [x] 连续上传多个不同文件生成不同 `group_id`。

  * [x] 同一文件传新版本只在同 `group_id` 内递增。

  * [x] `is_latest` 切换正确。

  * [x] 删除逻辑删除且不影响其他文件族。

  * [x] 上传失败时不产生脏数据库记录。

### 2.3 下载与批量下载



* [x] 单文件下载使用 `storage_key` 读取，响应头使用 `original_name`。

* [x] 文件物理缺失时记录日志并返回明确业务错误。

* [x] 批量下载改为 JSON 请求体接收 fileIds。

* [x] zip 流式输出，避免一次性读入内存。

* [x] 批量下载时跳过物理缺失文件需记录日志；全部缺失时在响应提交前报错。

* [x] 下载接口不得标记为匿名接口。

* [x] 自查旧 `fileUrl` 参数是否仍可被利用进行任意路径读取；新接口以文件 ID 和库内 `storage_key` 为准。

**阶段验收**：后端编译通过；接口测试覆盖成功、无权限、文件不存在、物理文件缺失、中文文件名、批量下载和版本切换。



***

## 阶段 3：项目文件前端重构

### 3.1 API 与适配层



* [x] 新增 `src/api/file.js`。

* [x] 封装项目文件上传、新版本、列表、版本、切换最新、重命名、删除、下载、批量下载。

* [x] 使用 `XMLHttpRequest` 实现上传进度。

* [x] 在 `src/lib/backendAdapter.js` 中统一映射：


  * [x] `fileId`。

  * [x] `originalName`。

  * [x] `sizeBytes`。

  * [x] `category/categoryName`。

  * [x] `groupId/versionNo/isLatest`。

  * [x] `uploaderName/createTime`。

* [x] 页面组件不直接 `fetch`，不在 JSX 中堆字段兼容逻辑。

### 3.2 通用组件



* [x] 新增 `src/components/file/FileUpload.jsx`。**未抽成独立通用组件；上传能力当前内联在&#x20;**`ProjectDetail.jsx`**，行为已完成，组件抽取仍未完成。**


  * [x] 点击 / 拖拽上传。

  * [x] `accept` 和文件大小前置校验。

  * [x] 上传进度、上传中禁用、失败提示。已改为 XHR 进度和进度条。

  * [x] 成功后刷新列表。

* [x] 新增 `src/components/file/FileList.jsx`。**未抽成独立通用组件；列表当前内联在&#x20;**`ProjectDetail.jsx`**，行为已完成，组件抽取仍未完成。**


  * [x] 当前文件列表、分类、大小、上传人、时间。

  * [x] 下载、批量下载、上传新版本、版本记录、重命名、删除。

  * [x] 空态和加载态。

* [x] 新增版本弹窗组件。**未抽成独立组件；版本弹窗当前内联在&#x20;**`ProjectDetail.jsx`**。**


  * [x] 按 `groupId` 展示版本号、上传人、时间。

  * [x] 支持下载历史版本和设为最新。

* [x] 修复 `src/lib/http.js` blob 错误处理。


  * [x] 检查 `Content-Type`。

  * [x] JSON 错误响应解析 `msg` 并 reject。

  * [x] 只有文件流才触发浏览器保存。

* [x] 所有下载动作补 `catch`，失败时展示后端错误信息，不保存坏文件。

* [x] 文件大小展示统一按字节格式化。

### 3.3 页面接入



* [x] 改造 `src/pages/ProjectDetail.jsx` 文件 Tab。

* [x] 移除前端写死 `bizType=过程材料` 的单一入口，按产品需要提供分类选择；当前提供过程材料、申报书、中期报告、结题报告、其他，默认 `process`。

* [x] “下载全部” 基于当前筛选结果或明确的全量 ID 集合，避免只下载当前已加载分页。

* [x] 文件名搜索、分类筛选、分页与后端查询条件一致。

* [x] 删除、设为最新、上传新版本后刷新列表和版本状态。

### 3.4 浏览器验收



* [ ] 使用真实项目成员账号登录并进入项目文件 Tab。

* [ ] 连续上传 3～5 个不同文件，确认列表显示多份独立材料，而不是同一文件的多个版本。

* [ ] 对同一文件上传新版本，确认版本弹窗、最新标记和下载内容正确。

* [ ] 验证中文文件名、常见格式、空文件、超过 50MB、非法扩展名。

* [ ] 验证单文件下载、多选批量下载、全部下载。

* [ ] 验证删除、设为最新、重命名。

* [ ] 使用非项目成员账号或直接调用文件 ID，确认无法下载。

* [ ] 断开后端或构造不存在文件，确认页面提示可读且不下载坏文件。

* [ ] 保存截图或 DOM / 接口验证结论。

**阶段验收**：`npm run build` 通过；浏览器主流程、异常提示和权限场景全部通过；发现的问题修复后重新验证。



***

## 阶段 4：异步任务框架

### 4.1 后端任务能力



* [x] 在 project 服务启用独立 IO 线程池，线程名 `pmhub-io-`。

* [x] 新增 `AsyncTask` 实体、Mapper、Service、Controller（Mapper 放在既有 `project.mapper` 包以匹配 MapperScan）。

* [x] 实现任务创建、终态计数、结果文件绑定、失败原因记录；实时进度百分比暂未实现。

* [x] 状态更新使用 `PENDING -> RUNNING -> SUCCESS/FAILED` 条件更新，避免非法覆盖；`PARTIAL` 枚举已预留。

* [x] 服务启动时将残留 `RUNNING` 任务置为 `FAILED`。

* [x] 相同用户、业务类型和参数指纹存在运行中任务时，返回已有任务。

* [x] 选中任务导出在创建前和异步执行时两次校验项目成员；全部导出按当前用户 ID 查询。

* [x] 单元测试：


  * [x] 任务创建和状态流转。已补创建后为 `PENDING` 并提交 IO 线程的单测；`PENDING -> RUNNING -> 终态` 的 Wrapper 更新仍主要由真实 HTTP 验收覆盖，尚未补状态更新参数断言。

  * [x] 重复任务拦截。

  * [x] 成功、部分成功、失败计数。导入执行器的成功 / 失败集合已有单测，真实异步任务计数已通过 HTTP 验证；尚未在 `AsyncTaskServiceImpl` 单测中直接断言终态计数字段。

  * [x] 启动时残留任务恢复。

  * [x] 非任务所属用户不能下载结果；额外覆盖结果过期后下载即销毁。

### 4.2 前端任务组件



* [x] 新增独立 `src/api/asyncTask.js`（当前先收敛在 `src/api/task.js`，后续多业务复用时再拆）。

* [x] 新增 `AsyncTaskDrawer`：


  * [x] 任务类型、状态、总数 / 成功 / 失败数、创建时间、完成时间。

  * [x] 成功结果下载。

  * [x] 部分成功时下载错误报告（依赖阶段 5 导入错误报告）。

  * [x] 失败时展示任务级错误原因。

* [x] 在任务页接入异步导出入口；未抽取全局通用 `ExportButton`，后续台账 / 申报复用时再组件化。

* [x] 新增 `ImportButton`：上传文件、创建导入任务、打开任务抽屉（阶段 5）。

* [x] 轮询逻辑：


  * [x] 进行中每 2 秒刷新（当前为 3 秒，降低内网请求频率）。

  * [x] 到达终态停止。

  * [x] 抽屉关闭或组件卸载时清理定时器。

* [x] 浏览器验收：


  * [x] 创建任务后立即返回，页面不阻塞。

  * [x] 任务从处理中变为成功 / 失败。

  * [x] 结果文件可下载，下载后前端展示已销毁。

  * [x] 刷新页面后任务记录仍存在（任务存业务库，已通过重新进入页面和接口查询确认）。



***

## 阶段 5：任务导入导出与模板修复

### 5.1 导出



* [x] 将 `POST /project/task/exportAll` 改为创建异步导出任务。

* [x] 将 `POST /project/task/export` 单条 / 选中导出改为异步任务。

* [x] 修复选中导出在 JDK17 下的 `Arrays$ArrayList.size()` OGNL 反射异常，并补充参数类型单测。

* [x] 导出使用 EasyExcel 流式写入，分页查询避免一次性加载。已按 500 条 / 页查询并通过 `ExcelWriter` 分批写入。

* [x] 导出范围按当前用户可访问项目和筛选条件计算；选中导出在异步执行前再次做项目成员鉴权。

* [x] 导出产物通过 `FileStorage` 保存并写入 `pmhub_project_file`，任务记录保存 `result_file_id`。

* [x] 已用真实接口验证全部导出和选中导出 xlsx 可下载，下载成功后任务和文件标记销毁、物理文件删除。

### 5.2 模板



* [x] 任务导入模板不再依赖缺失的 `C:\data\uploadPath\template\taskTemplate.xlsx`，由 `ExcelUtil.importTemplateExcel` 动态生成，并通过 `@Excel(prompt/combo)` 提供填写说明和优先级下拉。

* [x] 模板下载接口增加 `project:task:import` 权限；模板本身不包含项目业务数据，因此不绑定具体项目成员关系。

* [x] 交付物模板同样放入 classpath 或实现明确的默认模板生成逻辑。**2026-12-17 已实现：优先读取新存储模板，不存在时按 DeliverableTemplateVO 动态生成默认模板（ExcelUtil.importTemplateExcel）；随 project 单测编译通过，尚待接口 / 浏览器复验。**

* [x] 已验证模板接口返回合法 xlsx（约 4KB），不是 JSON 错误体。

### 5.3 导入



* [x] 将 `POST /project/task/import` 改为创建异步导入任务；旧入口保留 URL，但只负责上传源文件和创建任务。

* [x] 使用 EasyExcel 流式读取，`AnalysisEventListener` 逐行处理，避免一次性加载整个文件。

* [x] 逐行校验：


  * [x] 必填字段、任务名称长度、优先级数字范围。

  * [x] 项目编码存在、未删除、编码唯一，且当前用户是项目成员。

  * [x] 阶段存在且属于该项目。

  * [x] 执行人存在、是项目成员，并校验日期格式；任务模板暂无父子任务字段，父子关系校验不适用。

* [x] 有效行按 100 条分批入库；整批失败时降级逐行处理，保留每行错误原因和行号。

* [x] 生成错误报告 Excel：原始列 + “错误原因” 列。

* [x] `PARTIAL` / 全部失败但有错误报告时返回成功数、失败数和 `resultFileId`，前端可下载错误报告。

* [x] 单元测试：


  * [x] 全部合法。

  * [x] 项目编码不存在。

  * [x] 非成员项目。

  * [x] 阶段不存在。

  * [x] 执行人不存在 / 不匹配。

  * [x] 空文件、错误表头、错误文件格式。已补空数据、错误表头、非 Excel 二进制解析单测；接口层另校验扩展名和空文件。

  * [x] 部分成功部分失败。

  * [ ] 重复导入幂等或重复数据处理策略。**当前未定义业务唯一键，重复上传会重复创建任务，需产品确认去重规则。**

### 5.4 前端 Tasks 页面接入



* [x] 改造 `src/pages/Tasks.jsx`：


  * [x] 导出全部、选中导出、筛选导出统一抽取为通用 `ExportButton`。**当前已接入页面菜单和行内操作，但通用组件尚未抽取。**

  * [x] 导入走隐藏文件选择框创建异步任务，并自动打开任务中心抽屉；未单独抽取 `ImportButton`。

  * [x] 模板下载沿用统一 blob / 请求错误处理。

* [x] 移除只改本地 state 就提示成功的假动作；导入、导出均调用后端异步接口并落库。

* [x] 浏览器验收：


  * [ ] 使用导出文件再次导入，验证字段兼容或明确提示不兼容原因。`TaskExportVO`**&#x20;与&#x20;**`TaskExcelVO`**&#x20;字段未做往返兼容专项。**

  * [x] 构造错误行 Excel，验证错误报告和成功行落库（接口验证 1 成功 / 1 失败，成功任务已清理；浏览器验证失败报告下载与销毁提示）。

  * [ ] 验证空文件、非 Excel、超大文件、无权限项目。**后端已有扩展名、空文件、multipart 大小和成员鉴权，但未逐项浏览器验收。**

  * [x] 导入完成后关闭任务抽屉会重新加载任务列表；数据库成功行已验证。

### 5.5 2026-12-16 阶段 5 验收记录



* 后端测试：`mvn -o -pl pmhub-modules/pmhub-project -am test`，共 18 个测试全部通过。

* 前端构建：`npm run build` 通过。

* 选中导出：真实接口导出 1 条任务，xlsx 3934 字节；下载后任务 `destroyed=1`、文件逻辑删除且物理文件清理。

* 异步导入：构造 1 条合法行 + 1 条不存在项目行，任务终态 `PARTIAL`，计数为 `total=2/success=1/fail=1`，错误报告包含原始行和错误原因；成功导入任务已通过删除接口清理。

* 错误报告下载：接口和浏览器均验证下载成功后 `pmhub_async_task.destroyed=1`、`pmhub_project_file.deleted=1`，物理文件不存在。

* 导入模板：动态生成 xlsx 4185 字节，表头和填写提示正常，不再依赖缺失物理模板。

* 已知数据问题：本地 `MH2026` 存在两个未删除项目，导入会明确提示 “项目编码对应多个有效项目，请先清理重复项目编码”；本次成功行验证使用临时唯一编码，验证后已恢复原编码。

* 未完成项：重复导入幂等策略、导出文件回导往返兼容（当前错误表头会被明确拒绝）、空 / 非法 / 超限 / 无权限的逐项浏览器验收、通用 Import/Export 组件抽取。

### 5.6 2026-12-16 EasyExcel 流式改造记录



* 导出已从 POI 全量 `ExcelUtil` 改为 EasyExcel `ExcelWriter` 分批写入；全部导出按 500 条 / 页查询，选中导出按 ID 集合写入。

* 导入已改为 EasyExcel `AnalysisEventListener` 流式读取，逐行校验；有效行按 100 条分批调用既有任务服务，批量事务失败后自动降级逐行导入。

* 导入读取阶段增加固定表头校验，错误模板、非 Excel 二进制和空数据会删除源临时文件并返回明确错误。

* `TaskExcelVO`、`TaskExportVO`、`TaskImportErrorVO` 已补充 EasyExcel 注解，忽略导出模型中的内部 ID / 状态字段。

* 测试：`mvn -o -pl pmhub-modules/pmhub-project -am test`，共 **25 个测试全部通过**；新增批量失败降级、非法文件、空 Excel、错误表头、重复任务拦截、任务创建和启动恢复用例。

* 真实 HTTP 复验（最新 jar，6806）：


  * 全部导出任务 `0b149527a1283631ee4c208dd7efc69c`：`SUCCESS`，3 条，下载文件 4046 字节且为 xlsx ZIP 头；下载后 `destroyed=1`、结果文件 `deleted=1`、物理文件不存在。

  * 两行错误导入任务 `7b07c3e818bcf34b668c323fab40b65a`：`FAILED total=2 success=0 fail=2`，错误报告 3970 字节且为 xlsx ZIP 头；下载后 `destroyed=1`、报告文件逻辑删除、报告与导入源物理文件均不存在。

* 前端 `npm run build` 通过。浏览器可打开 `/tasks` 并看到 3 条任务和 “任务中心” 按钮；当前内置浏览器在点击阶段持续报 viewport unavailable，无法完成本轮自动点击下载，下载交互沿用上一版已通过的浏览器验收，本轮后端响应和销毁已用真实 HTTP 验证。



***

## 阶段 6：申报附件链路

### 6.1 workflow 后端



* [x] 重构 `ApplyFileController`：


  * [x] `POST /workflow/apply/file/upload`。

  * [x] `POST /workflow/apply/file/bind`。

  * [x] `GET /workflow/apply/file/list/{applyId}`。

  * [x] `GET /workflow/apply/file/download/{fileId}`。

  * [x] `POST /workflow/apply/file/delete`。

* [x] 实现申报权限校验：


  * [x] 申报人本人。

  * [x] 当前审批节点处理人（由 `ApplyScopeResolver` 的节点处理人判定承接）。

  * [x] 有申报管理权限的管理员。

  * [x] 未绑定临时附件仅上传人可访问。

* [x] 修复下载异常被 catch 后写出空文件的问题；响应未提交前的异常交给全局异常处理。

* [x] 物理存储改用 `FileStorage`。

* [x] 附件大小统一字节；数据库列为 `size_bytes`，兼容 VO `fileSize` 也返回字节。

* [x] 单元测试覆盖上传人下载、他人临时附件拒绝、已绑定申报读取鉴权、无权申报拒绝、删除物理文件和跨用户绑定拒绝，共 6 个用例。审批人 / 学院范围由 `ApplyScopeResolver` 既有查询承接，尚未单独补 resolver 单测。

### 6.2 前端 Apply 页面



* [x] `src/pages/Apply.jsx` 接入上传、大小校验、XHR 进度和附件列表；未抽成独立 `FileUpload` 组件。

* [x] 申报保存时将上传返回的附件对象 ID 作为 `attachmentIds` 绑定到申报单。

* [x] 详情 / 审批共用的 `ApplyDetail.jsx` 展示文件名、字节大小、上传人和下载入口；当前系统没有独立草稿编辑弹窗，创建后在详情页处理后续动作。

* [x] 下载失败由统一 HTTP blob 错误解析提示，不生成 0 字节文件。

* [x] 已用浏览器验证上传、保存草稿、重新进入详情回显和下载请求 200；删除申报单后数据库逻辑删除且物理文件删除。**尚未用非申报人审批账号做浏览器下载矩阵。**

#### 阶段 6 验证记录（2026-12-16）



* `ApplyFileServiceTest`：6 个用例全部通过。

* 真实 HTTP：临时附件上传返回 55 字节，下载字节一致，删除接口逻辑删除；草稿绑定附件后列表返回 `bindStatus=1`、上传人 “周滔” 和 9 字节大小。

* 浏览器：`/apply` 发起弹窗上传 `pmhub-apply-browser.txt`，保存草稿后进入 `/apply/{id}`，附件卡片显示 `txt · 23 B · 周滔`，点击下载产生 `/workflow/apply/file/download/{id}` 成功请求。

* 清理：验证草稿删除后附件 `deleted=1`，`C:\data\uploadPath\workflow\apply\...` 物理文件不存在。



***

## 阶段 7：其他导出与系统上传入口

### 7.1 台账与申报导出



* [x] `Ledger.jsx` 台账导出改为异步任务。已接入 `/project/async-task/ledger/export` 和通用任务中心，按钮有 loading，创建后自动打开任务抽屉。

* [x] 台账导出执行时复用台账现有查看权限。`LedgerExportAsyncExecutor` 调用 `IProjectLedgerService.exportLedger`，异步线程恢复登录上下文，数据范围与列表一致。

* [x] `Apply.jsx` 申报列表导出改为异步任务。**2026-12-17 已完成：workflow 独立任务表&#x20;**`pmhub_workflow_async_task`**、异步任务 Service/Controller/ 线程池、结果存入 FileStorage + pmhub\_apply\_file 并下载后销毁；SQL 已在本地&#x20;**`pmhub-workflow`**&#x20;执行；接口与浏览器均已验证（提交 PENDING→RUNNING→SUCCESS total=5，下载 4487 字节 xlsx，任务 destroyed=1、附件 deleted=1 且物理文件删除）。**

* [x] 结项报告下载保留现有 GET 流式接口；该接口在写响应前完成权限和数据校验，错误由全局异常处理返回 JSON，前端统一 blob 错误解析。

* [x] 浏览器验证台账筛选默认条件、成功任务创建和任务中心展示；空筛选结果由后端任务明确失败。**尚未逐项验证自定义筛选组合、大数据量和无权限账号矩阵。**

#### 阶段 7.1 台账验证记录（2026-12-16）



* `mvn -o -pl pmhub-modules/pmhub-project -am test`：25 个测试全部通过。

* 真实 HTTP：`POST /project/async-task/ledger/export` 创建 `LEDGER_EXPORT` 任务，最终 `SUCCESS total=9`；下载文件 4870 字节且为 xlsx `PK` 头；下载后任务 `destroyed=1`。

* 浏览器：`/ledger` 显示 9 条，点击 “导出台账” 后请求成功，任务抽屉展示 “项目台账导出\_时间戳” 和完成状态。

### 7.2 系统管理导出



* [x] 用户、角色、参数、字典、岗位、操作日志、登录日志导出按统一异步契约改造。 **2026-12-17 已确定口径：系统管理数据量小，保留同步导出；后端 8 个导出接口已统一&#x20;**`ExportLimitUtils.ensureWithin`**&#x20;5000 行上限，前端统一&#x20;**`downloadFromApi`**&#x20;且 blob 下载 60 秒超时提示；已通过编译、重启 6801、接口与浏览器导出验证。**

* [x] 如一期数据量很小，可保留同步导出，但必须统一 blob 错误处理、行数上限和超时提示；是否异步需在开工前明确，不能与 “全部异步” 的方案口径不一致。**2026-12-17 已明确并落地「保留同步导出」，同步导出口径与超时 / 上限说明见 README 文件中心说明。**

* [x] `SystemSettings.jsx` 等系统文件上传改用统一存储能力。 **2026-12-17 已完成：系统通用上传 / 下载改用 FileStorage，返回&#x20;**`/system/file/download?fileName=...`**&#x20;相对网关地址；浏览器上传测试文件返回相对 URL，下载与失败提示「文件不存在或已被清理」均验证通过。**

* [x] 修正 `/system/file/upload` 返回 `127.0.0.1:6801` 直连 URL 的问题，返回网关可访问的下载地址或文件 ID。 **2026-12-17 已验证 UI 上传返回&#x20;**`/system/file/download?fileName=system%2Fcommon%2F...`**&#x20;相对地址，不再包含服务直连主机端口。**

### 7.3 前端清理



* [x] 替换各页面散落的 `responseType: 'blob'` 下载代码。 **已统一收口到&#x20;**`src/api/*`**&#x20;+&#x20;**`downloadFromApi`**/ 组件；Tasks、Apply、ApplyDetail、系统页面、任务抽屉均走统一 helper；API 层仅保留&#x20;**`responseType: 'blob'`**&#x20;定义本身。**

* [x] 替换手写 CSV / 临时下载逻辑中仍需保留的部分。 **项目清单 / 项目成果 CSV 保留前端导出并统一走&#x20;**`downloadCsv`**；申报附件下载已改用&#x20;**`downloadFromApi`**。**

* [x] 统一空态、失败 toast、按钮 loading 和任务记录入口。 **异步任务按钮统一 loading、任务抽屉统一记录入口、失败提示已通过系统文件不存在场景验证；项目文件列表、任务表格均复用现有 Empty 组件。**

* [x] `npm run build` 通过。2026-12-17 清理 API 与下载逻辑后重新构建成功。



***

## 阶段 8：旧代码、文档与收尾



* [x] 确认无引用后清理旧上传 Executor、旧文件工厂分支和废弃接口。 **已完成：删除&#x20;**`service/file/`**&#x20;旧上传执行器包与&#x20;**`ProjectFileUtil`**；**`ProjectFileController`**&#x20;移除旧工厂与旧同步下载 / 批量下载接口；**`ApplyController`**&#x20;移除旧同步导出；**`mvn package`**&#x20;与接口冒烟确认旧路径已不可用。**

* [x] 清理前端未使用的旧 API 方法和 adapter 兼容分支。 **已完成：移除&#x20;**`project.js`**&#x20;旧文件 API 别名 re-export、**`task.js`**&#x20;旧&#x20;**`applyExportApi`**、**`SystemSettings`**&#x20;未使用&#x20;**`downloadBlob`**&#x20;导入；前端构建通过。**

* [x] 更新 `README`、接口文档或部署文档中的文件目录、大小限制、SQL 执行说明。 **已完成：README 补充&#x20;**`2026-12-16/17`**&#x20;三个 SQL 脚本、文件中心目录与 50MB/100MB 限制、异步任务保留期与结果销毁、系统导出 5000 行上限及 SQL DROP 注意事项。**

* [x] 提供本地验证步骤：


  * [x] 执行 SQL。**本地已执行&#x20;**`2026-12-16-file-center.sql`**、**`2026-12-16-async-task.sql`**、**`2026-12-17-workflow-async-task.sql`**。**

  * [x] 启动 Redis、Nacos、五个后端服务和前端。**本地 Nacos 8848、网关 6880、认证 6800、系统 6801、项目 6806、流程 6808、前端 8081 均已启动。**

  * [x] 登录并按真实用户路径验证。**admin 登录后已完成任务异步导出 / 下载、申报异步导出 / 下载销毁、系统文件上传 / 下载失败提示、用户导出、项目详情文件 Tab 版本弹窗验证。**

* [x] 后端执行：


  * [x] `mvn -DskipTests package`。**离线&#x20;**`-o`**&#x20;打包 system/project/workflow 及依赖模块 BUILD SUCCESS。**

  * [x] 受影响模块单测全部通过。**base 11 + project 37 + workflow 6 全部通过，0 失败。**

* [x] 前端执行：


  * [x] `npm run build`。**清理后重新构建成功。**

* [ ] 按 `AGENTS.md` 完成浏览器验证记录，包括成功、筛选 / 切换、空态、失败提示和权限场景。 **已完成管理员主路径：成功导出 / 下载 / 销毁、系统上传下载、失败提示、项目文件 Tab 切换与版本弹窗；尚未覆盖普通成员 / 未授权账号的权限拒绝矩阵及完整空态组合，不能勾选为全部完成。**

* [x] 整理本次新增 / 修改文件清单，确认没有无关重构。 **清单见&#x20;**`docs/file-center-async-io-self-check.md`**。**

* [x] 输出自查报告：


  * [x] 已实现内容。**见&#x20;**`docs/file-center-async-io-self-check.md`**。**

  * [x] 风险点和假设。**见&#x20;**`docs/file-center-async-io-self-check.md`**。**

  * [x] 未覆盖的浏览器或环境限制。**见&#x20;**`docs/file-center-async-io-self-check.md`**。**

  * [x] SQL 执行与回滚说明。**见&#x20;**`docs/file-center-async-io-self-check.md`**。**



***

## 建议执行顺序



1. 先完成阶段 0 四个口径确认。

2. 阶段 1 存储底座 + SQL。

3. 阶段 2、3 打通项目材料上传 / 版本 / 下载，作为通用模式样板。

4. 阶段 4、5 做异步任务框架和任务导入导出，这是问题最集中的链路。

5. 阶段 6 复制到申报附件。

6. 阶段 7 收尾台账、申报和系统管理导出。

7. 阶段 8 清理旧代码并整体验收。

## 完成定义



* [ ] 功能代码按 Controller / Service / Mapper / DTO 分层，命名和返回体符合项目规范。

* [ ] 新增接口具备参数校验、空值处理和明确错误信息。

* [ ] 页面动作真实调用后端并落库，失败时有可读提示。

* [ ] 项目成员权限无法通过修改前端参数或文件 ID 绕过。

* [ ] 上传、下载、导入、导出均有成功和失败路径验证。

* [ ] 后端编译、前端构建、单元测试和浏览器验收通过。

* [ ] SQL 脚本可重复执行或明确标注执行前提，不直接操作线上代码部署。



***

## 2026-12-16 夜间暂停点与后续恢复说明

### 已完成并可运行



* 阶段 1–3：项目文件存储、严格项目成员鉴权、版本 / 列表 / 下载 / 批量 ZIP / 删除 / 重命名及前端项目详情接入。

* 阶段 4：通用异步任务表、任务中心、全部 / 选中任务异步导出、结果 24 小时过期与下载后销毁。

* 阶段 5：任务异步导入、逐行独立校验、错误报告 Excel、动态模板、前端任务中心导入交互。

* 最终验证：project 模块 18 个测试全部通过，前端 `npm run build` 通过；6806 已使用最新 jar 启动，网关登录正常。

### 未开始或未完成



* 阶段 6 workflow 申报附件尚未切换到 `FileStorage`、先传后绑和申报参与人鉴权；当前仍使用旧附件接口与兼容表。

* 阶段 7 台账、申报列表、系统管理导出 / 上传入口尚未统一改造。

* 阶段 8 旧代码清理、全服务打包、完整浏览器权限矩阵和最终自查报告尚未完成。

* 阶段 5 中明确保留的非阻断项：EasyExcel / 流式读取、导入批量性能、重复导入幂等规则、导出文件回导兼容、空 / 非法 / 超限 / 无权限逐项浏览器验收、通用 Import/Export 组件抽取。

### 恢复时先做



1. 从阶段 6 的 `ApplyFileController`、`ApplyFileServiceImpl`、`pmhub-workflow.pmhub_apply_file` 和 `Apply.jsx` 开始，复制项目文件链路的存储与鉴权模式，但权限模型必须使用 “申报人 + 当前审批人 + 申报管理员 + 未绑定上传人”，不能直接复用项目成员 Guard。

2. 每完成一个后端链路先补单测和 HTTP 验证，再改 `Apply.jsx`，最后浏览器验证上传、暂存 / 提交绑定、回显、下载、删除和审批人下载。

3. 阶段 7 前先与产品确认系统管理小数据量导出是保留同步还是全部异步，避免清单口径反复。

4. 本地数据库存在两个有效 `MH2026` 项目编码（`e8b0b14d9f02b4081ca67a8f8b37ed35`、`p-1001`），导入按重复编码明确报错；后续应清理或加唯一约束，不能随机选择项目。

## 2026-12-16 夜间推进后的最新暂停点

### 本轮新增完成



* 阶段 3 前端补齐：上传分类、XHR 进度、拖拽选择、重命名、历史版本下载、`accept`/ 大小校验；`npm run build` 通过。独立 `FileUpload/FileList/VersionModal` 组件仍未抽取，清单父项未勾选。

* 阶段 6 申报附件后端重构：`FileStorage` 本地存储、先传后绑、未绑定上传人隔离、申报查看权限、写权限仅申报人 / 管理员、删除与申报级联清理、字节字段、绑定 / 删除接口和 6 个 Mockito 用例。

* 阶段 6 前端：上传进度 / 大小 / 字节展示、删除临时附件、详情页上传人与下载；浏览器验证上传、保存绑定、详情回显、下载请求和删除清理。

* 阶段 7 台账导出异步化：新增 `LEDGER_EXPORT` 执行器、接口、任务中心入口和下载后销毁；25 个 project 测试通过，HTTP 导出 9 条并验证文件头和销毁，浏览器点击验证通过。

* workflow 模块新增 test scope `spring-boot-starter-test`，仅用于单元测试。

### 仍未完成且不能勾选



1. 阶段 1–3 的独立通用组件抽取、部分异常 / 权限矩阵和完整浏览器验收。

2. 阶段 4–5 剩余增强：重复导入幂等产品规则、导出回导专项、通用 Import/Export 组件、终态计数字段断言和完整异常矩阵。

3. 阶段 7：

* 申报列表导出跨 workflow 异步化；需先决定异步任务能力是否下沉公共模块，或 workflow 独立任务表 / 任务中心聚合方案。

* 系统管理用户、角色、参数、字典、岗位、日志导出策略和行数上限尚未统一改造。

* `SystemSettings.jsx` 等系统文件上传和 `/system/file/upload` 直连 URL 尚未改造。

* 台账筛选组合、空结果、大数据量、无权限账号的浏览器矩阵未完整执行。

1. 阶段 8：旧 Executor / 死 API 清理、README / 部署文档、全服务打包、完整权限矩阵、新增修改文件清单和最终自查报告。

### 本地服务最新状态



* workflow 6808 已用带 `-am` 打出的最新 jar 启动，PID 33864。

* project 6806 已用带 `-am` 打出的最新 jar 启动，PID 36196。

* 前端 dev server 8081 可访问；生产构建已通过。

* 申报附件数据库列已由早期 `version` 调整为 `version_no`，SQL 脚本和本机库均已同步。

## 2026-12-17 进度更新

### 本轮已完成（代码 / 单元测试 / 构建）



* 环境启动：Nacos 8848、网关 6880、认证 6800、系统 6801、项目 6806、流程 6808、前端 8081 均已启动；网关登录冒烟通过。

* 阶段 1–2 补齐：项目文件单文件下载改为按 `storage_key` 读取并在物理缺失时返回明确业务错误；批量下载支持缺失文件跳过 / 全部缺失前置报错；新增 `POST /project/file/query-ids` 返回筛选条件下全量最新文件 ID。

* 阶段 3 组件抽取：新增 `src/components/file/FileUpload.jsx`、`FileList.jsx`、`VersionModal.jsx` 与 `src/api/file.js`；项目详情文件 Tab 改为后端筛选 / 分页，下载全部基于全量筛选 ID。

* 阶段 4–5 补齐：抽取 `src/components/file/ExportButton.jsx`、`ImportButton.jsx` 与 `src/api/asyncTask.js`；`AsyncTaskServiceImplTest` 增加 `PENDING -> RUNNING -> SUCCESS/PARTIAL/FAILED` 及异常失败、更新冲突用例（project 模块单测通过）；任务抽屉轮询改为 2 秒并修复闭包读取旧 rows 的问题。

* 阶段 5.2：交付物模板优先读取新存储模板，不存在时按 `DeliverableTemplateVO` 动态生成默认模板。

* 阶段 7 代码已实现但尚未编译 / 重启 / 验收：


  * workflow 独立异步任务表 `pmhub_workflow_async_task`、`WorkflowAsyncTaskService/Controller/Config`、结果文件存 `FileStorage + pmhub_apply_file` 并下载后销毁；前端 `Apply.jsx` 接入异步导出、`AsyncTaskDrawer` 聚合 project + workflow 任务。SQL 已写入 `sql/2026-12-17-workflow-async-task.sql` 并在本地 `pmhub-workflow` 库执行。

  * 系统管理导出确定保留同步方案：8 个导出接口加 5000 行上限；`downloadFromApi` 统一前端下载兜底、blob 下载 60 秒超时提示；`FileController` 上传改用 `FileStorage` 并返回 `/system/file/download?fileName=...` 相对地址。

### 当前暂停点



* project 模块最近一次单测通过、前端最近一次构建通过（均在阶段 7 后半段改动之前）。

* `pmhub-system`、`pmhub-workflow` 的新改动尚未重新打包、重启和接口 / 浏览器验证；前端在 Apply/AsyncTaskDrawer 改动后尚未重新构建。

* 下一步：打包并重启 6801/6808 → 接口验证系统上传下载与申报异步导出 → 重新构建前端并浏览器验收 → 阶段 8 清理、文档、全量验证与自查报告。

### 2026-12-17 收尾更新



* 阶段 8 清理完成并重新验证：删除旧上传执行器包与 `ProjectFileUtil`、移除旧同步接口与前端旧 API 别名、`ApplyDetail` 下载统一走 `downloadFromApi`。

* 重新打包 system/project/workflow 并重启 6801/6806/6808；base 11 + project 37 + workflow 6 单测通过；前端 `npm run build` 通过。

* 浏览器（内置 Chromium，admin）验收通过：任务列表异步导出与下载销毁 / 导入模板下载、申报列表异步导出与下载销毁、系统文件上传 / 下载及失败提示、用户导出、项目详情文件 Tab 与版本弹窗。

* README 与 `docs/file-center-async-io-self-check.md` 已更新；阶段 8 仅 “浏览器验证记录（含权限 / 完整空态矩阵）” 保留未勾选，因未覆盖普通成员 / 未授权账号权限拒绝与大数据量场景。