# 文件中心与异步导入导出重构自查报告

日期：2026-12-17

## 1. 已实现内容

### 1.1 文件存储与项目文件

- 新增统一本地存储抽象 `FileStorage` / `LocalFileStorage` / `StoredFile`，项目文件、申报附件、异步任务结果统一落盘，数据库保存 `storage_key`。
- 项目文件单文件下载按 `storage_key` 读取，物理文件缺失时返回明确业务错误；批量下载支持缺失跳过、全部缺失前置报错；新增 `POST /project/file/query-ids` 支持按筛选条件返回全量最新文件 ID。
- 保留项目成员鉴权与文件访问守卫 `ProjectFileAccessGuard`。
- 交付物模板优先读取新存储文件，缺失时按 `DeliverableTemplateVO` 动态生成默认模板。
- 删除旧上传执行器包 `service/file/`（`UploadFileFactory`、`UploadAbstractExecutor`、四个 Executor、`UploadTypeEnum`）及 `ProjectFileUtil`；`ProjectFileController` 移除旧上传工厂分支和旧同步下载/批量下载接口。

### 1.2 异步任务与导入导出

- 项目侧异步任务继续使用 `pmhub_async_task`，支持 `PENDING -> RUNNING -> SUCCESS / PARTIAL / FAILED` 状态流转、任务分页、结果下载、下载后销毁与 24 小时过期清理。
- 任务列表页接入异步导出（`ExportButton`）、导入（`ImportButton`）与统一任务中心抽屉 `AsyncTaskDrawer`。
- 台账导出保持异步任务并复用现有台账查看权限。
- 申报列表新增 workflow 独立异步任务：`pmhub_workflow_async_task` 表、实体/Mapper/Service/Controller/线程池配置；结果存入 `FileStorage` 并登记 `pmhub_apply_file`，下载成功后销毁物理文件并逻辑删除附件记录。已移除旧 `POST /workflow/apply/export` 同步接口。
- 系统管理导出明确保留同步方案：8 个导出接口统一 5000 行上限；前端统一 `downloadFromApi`；请求层 blob 下载增加 60 秒超时提示。
- 系统 `FileController` 上传/下载改用 `FileStorage`，返回 `/system/file/download?fileName=...` 相对网关地址。

### 1.3 前端组件与清理

- 新增：`src/api/file.js`、`src/api/asyncTask.js`、`src/lib/fileRules.js`、`src/components/file/FileUpload.jsx`、`FileList.jsx`、`VersionModal.jsx`、`ExportButton.jsx`、`ImportButton.jsx`。
- 修改：`ProjectDetail.jsx`、`Tasks.jsx`、`Apply.jsx`、`ApplyDetail.jsx`、`AsyncTaskDrawer.jsx`、`http.js`、`download.js`、系统设置/用户/角色页面，以及 `api/project.js`、`api/task.js`。
- 移除 `project.js` 旧文件 API 别名 re-export、`task.js` 旧 `applyExportApi`、`SystemSettings` 未使用导入；`ApplyDetail` 附件下载改用 `downloadFromApi`。
- `AsyncTaskDrawer` 聚合 project 与 workflow 任务分页，轮询间隔 2 秒，并修复轮询闭包读取旧数据的问题。

### 1.4 文档

- `README.md` 补充文件中心 SQL 执行顺序、存储根目录、50MB/100MB 大小限制、扩展名配置、异步结果保留/销毁策略、系统导出 5000 行上限与 SQL DROP 注意事项。
- `docs/file-center-async-io-tasklist.md` 按实际完成情况勾选阶段 7 与阶段 8，并保留未完全覆盖的浏览器权限矩阵未勾选。

## 2. 本次新增 / 修改文件清单

### 后端 - 公共与系统

- 新增 `pmhub-base/pmhub-base-core/.../storage/FileStorage.java`、`LocalFileStorage.java`、`StoredFile.java`、`FileStorageProperties.java`、`FileStorageConfiguration.java`（含对应测试）
- 新增 `pmhub-base/pmhub-base-core/.../utils/ExportLimitUtils.java`
- 修改 `pmhub-base/pmhub-base-core/.../utils/file/FileNameSanitizer.java`、`MimeTypeUtils.java` 等文件工具
- 修改 `pmhub-modules/pmhub-system/.../controller/FileController.java` 及 8 个系统导出 Controller

### 后端 - 项目模块

- 新增 `ProjectFileAccessGuard`、`DeliverableTemplateVO` 及异步任务/文件中心相关 DTO、Service、Controller 改动
- 修改 `ProjectFileController.java`、`ProjectFileServiceImpl.java`、`ProjectFileService.java`、`ProjectTaskServiceImpl.java`
- 新增测试 `AsyncTaskServiceImplTest.java` 等；删除 `service/file/` 整个包与 `utils/ProjectFileUtil.java`

### 后端 - 流程模块

- 新增 `sql/2026-12-17-workflow-async-task.sql`
- 新增 `workflow/async/WorkflowAsyncTask.java`、`WorkflowAsyncTaskStatusEnum.java`、`WorkflowAsyncTaskQuery.java`、`WorkflowAsyncExecutorConfig.java`、`WorkflowAsyncTaskService.java`、`WorkflowAsyncTaskController.java`
- 新增 `workflow/mapper/WorkflowAsyncTaskMapper.java`
- 修改 `ApplyController.java`（移除旧同步导出）、`ApplyFileService` 相关销毁逻辑

### 前端

- 新增 `src/api/file.js`、`src/api/asyncTask.js`、`src/lib/fileRules.js`、`src/components/file/*` 五个组件
- 修改页面与公共模块：`ProjectDetail.jsx`、`Tasks.jsx`、`Apply.jsx`、`ApplyDetail.jsx`、`AsyncTaskDrawer.jsx`、`http.js`、`download.js`、`SystemSettings.jsx`、`Users.jsx`、`Roles.jsx`
- 修改 `src/api/project.js`、`src/api/task.js`

### 文档

- 修改 `README.md`
- 修改 `docs/file-center-async-io-tasklist.md`
- 新增 `docs/file-center-async-io-self-check.md`

## 3. 验证记录

### 3.1 构建与单测

- `mvn -o -pl pmhub-modules/pmhub-system,pmhub-modules/pmhub-project,pmhub-modules/pmhub-workflow -am -DskipTests package`：BUILD SUCCESS。
- `mvn -o -pl pmhub-modules/pmhub-project,pmhub-modules/pmhub-workflow -am test -DfailIfNoTests=false`：
  - base-core 11 个测试通过（`LocalFileStorageTest` 6、`FileNameSanitizerTest` 5）
  - project 37 个测试通过（含 `AsyncTaskServiceImplTest` 10、`TaskImportAsyncExecutorTest` 10、`ProjectTaskServiceImplExportTest` 1、`ProjectFileAccessGuardTest` 5 等）
  - workflow 6 个测试通过（`ApplyFileServiceTest`）
- `cd pmhub-web && npm run build`：构建成功。

### 3.2 服务与接口冒烟

- 服务端口：Nacos 8848、网关 6880、认证 6800、系统 6801、项目 6806、流程 6808、前端 8081。
- `POST /auth/login`（admin/123456）、`GET /system/user/getInfo`、`POST /project/file/list`、`GET /workflow/apply/page`、`POST /workflow/async-task/page` 均正常返回。
- 旧接口：`POST /project/file/download` 返回 404；`POST /workflow/apply/export` 不再映射（返回不支持 POST 的全局错误）。
- 系统上传/下载与用户导出此前已通过真实 HTTP 验证（上传 18 字节 txt 下载一致；用户导出 xlsx 为 `PK` 头）。
- workflow 异步导出复验：提交任务 `53591f67504de8fb7c3ca7d718d39b6f`，`SUCCESS total=5`，下载结果 4487 字节 xlsx；下载后任务 `destroyed=1`，`pmhub_apply_file.deleted=1` 且 `deleted_time=2026-12-17 11:24:23`。

### 3.3 浏览器验收（内置 Chromium，admin 账号）

- `/login`：admin 登录进入工作台。
- `/tasks`：点击“导出全部”创建异步任务；任务中心出现新任务，下载后刷新显示结果文件已下载销毁；点击“下载导入模板”触发下载。
- `/apply`：点击“导出申报”创建 workflow 异步任务；任务中心下载成功后刷新显示结果文件已下载销毁。
- `/system/settings` 文件工具：上传测试文件成功并展示相对网关地址 `/system/file/download?fileName=...`；按相对路径下载可触发下载；输入不存在文件路径显示失败提示“文件不存在或已被清理”。
- `/system/users`：点击“导出”触发用户导出。
- `/projects` → 项目详情 → “文件” Tab：展示文件列表、上传、下载全部、筛选、搜索、行操作；打开“版本”弹窗展示历史版本表格与“上传新版本”入口。
- 验收过程中发现 `ApplyDetail.jsx` 仍手写 `URL.createObjectURL` 下载，已改用 `downloadFromApi` 并重新构建。

## 4. 风险点与假设

1. **重复导入幂等规则未定**：导入业务唯一键需产品确认，当前依赖后端实际校验结果，不能假设同一文件重复导入一定幂等。
2. **导出文件回导兼容未验证**：异步导出生成 xlsx 与导入模板的列映射按现有约定实现，尚未做导出后直接回导的完整往返用例。
3. **权限单测覆盖有限**：上传人/负责人/普通成员删除权限已有访问守卫单测与实现，但缺少按角色枚举的完整删除权限单测。
4. **系统导出保留同步**：超 5000 行统一报错提示缩小筛选范围，不自动拆分异步任务；若后续数据量增长需再评估异步化。
5. **旧表/旧物理文件清理**：`2026-12-16-file-center.sql` 含 DROP，仅清理数据库表；历史物理文件需人工确认后删除。测试期间生成的临时上传文件与异步结果文件已清理或销毁，旧测试记录 `75af826b9ea07f98b4d217d8a0e65797` 仍在库中为历史缺陷数据。
6. **worker 配置本地化**：本地 FileStorage 根目录复用 `pmhub.profile` 配置；生产部署需确保目录存在且多实例共享同一存储或改为共享存储实现。

## 5. 未覆盖的浏览器或环境限制

- 浏览器验收使用内置浏览器与 admin 账号，未覆盖普通成员、未授权用户、跨部门用户对各导出/下载/删除接口的权限拒绝页面表现。
- 未做多角色全量筛选组合矩阵、大数据量（接近 5000 行上限）导出与超时实际触发验证。
- 当前未验证无网络/存储不可写等环境异常场景的前端提示。
- 任务清单中阶段 8 的“浏览器验证记录”因上述权限/空态矩阵未全覆盖而保持未勾选，其余阶段 7/8 项已按实际验证结果勾选。

## 6. SQL 执行与回滚说明

执行顺序（本地已执行）：

1. `sql/2026-12-16-file-center.sql`（重建 `pmhub_project_file`、`pmhub_apply_file`）
2. `sql/2026-12-16-async-task.sql`（创建 `pmhub_async_task`）
3. `sql/2026-12-17-workflow-async-task.sql`（创建 `pmhub_workflow_async_task`，库 `pmhub-workflow`）

注意：`2026-12-16-file-center.sql` 含 DROP TABLE，会清空项目文件与申报附件记录；上线前需备份并确认历史物理文件处理方案。

回滚说明：

- 代码回滚前先停止 6801/6806/6808 服务；
- 数据库层面如需回滚，可保留新表仅停用新代码，或按备份恢复 `pmhub_project_file`、`pmhub_apply_file`；不要直接删除新表数据以免丢失已上传文件元数据；
- 仅允许执行数据库 SQL 脚本，不做线上代码部署。