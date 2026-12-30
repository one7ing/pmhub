# PMHub 文件上传 / 导入导出 / 异步任务统一重构交付说明

- 日期：2026-12-22
- 适用范围：PMHub 本地代码交付与线上 SQL 交付；代码只做本地编译、单测、构建、浏览器验证，未执行线上部署
- 关联文档：`docs/file-io-unified-refactor-design.md`、`docs/file-io-unified-refactor-tasklist.md`

---

## 1. 线上 SQL 执行顺序（由运维/用户执行）

**必须先执行 1.1，再执行 1.2**；脚本只交付到 `sql/` 目录，本地开发库已执行，线上未执行。

1. `sql/2026-12-21-file-register-status.sql`
   - 给 `pmhub-project.project_file`、`pmhub-workflow.apply_file` 增加 `register_status`、`register_retry_count`、`register_error`、`registered_time` 字段并回填存量数据。
2. `sql/2026-12-21-async-task-unify.sql`
   - 迁移 project / workflow 旧异步任务表到统一字段（含 `dedup_key` 唯一索引、`task_no`/`param_hash` 清理），并在 `pmhub-system` 新建 `sys_async_task`。

执行后检查：
- `pmhub-project.project_file`、`pmhub-workflow.apply_file` 新列存在且存量记录 `register_status=1`；
- 三库异步任务表存在 `dedup_key` 与唯一索引 `uk_dedup_key`；
- 各业务表旧任务数据行数迁移前后一致。

---

## 2. 变更摘要

### 2.1 统一存储与下载契约 + 死代码清理
- 统一存储根为 `${pmhub.profile:/data/uploadPath}`（Nacos dev 已修正，备份 `logs/nacos-backup-20261221/`）。
- 公共组件：`UploadValidator`（上传校验）、`DownloadWriter`（统一响应头、Content-Length、流式写出与附件下载）。
- 删除旧工具类：`FileUploadUtils`、`ExcelUtils`、`ZipDownloadUtil`、文件异常类；删除整套头像上传链路（后端接口/Service/Mapper/配置 + 前端 `avatarUploadApi`）。
- 上传登记改旁路最终一致：业务表增加登记状态/重试次数/错误信息/登记时间；project、workflow 增加重试任务与手动重试接口；前端文件列表展示“未同步到文件中心 + 重试”。
- 文件中心改 SQL 分页/SQL 统计，按类型统计，排除 `ASYNC_RESULT`。

### 2.2 公共异步任务内核（三服务共用实现、各用各库表）
- `pmhub-base-core` 新增 `core/async`：`AsyncTaskEngine`、`AsyncTaskHandler`、`AsyncTaskStore`、`AsyncTaskResultFileStore`、`AsyncTaskExecutionResult` 等；新增 `core/progress`：`ProgressReporter`（Redis bitmap + 本地降级）。
- 去重统一为 `dedup_key`：删除 `task_no`，不保留 `param_hash`；采用 **Redis SETNX EX + 数据库唯一索引兜底**；相同参数运行中任务复用并返回 `reused=true`，完成后同参数再次提交生成新任务。
- project 的 7 个异步执行器改为 Handler；workflow 新增 `ApplyExportHandler` 接入统一内核，删除重复的调度/清理/恢复/销毁代码。
- system 新增 `SysAsyncTask` / `SysAsyncTaskStore` / `SysAsyncResultFileStore` / `TaskCenterService` / `SysAsyncTaskController`，通过 Feign 聚合 project / workflow 任务与本地任务，支持分页、汇总、删除、结果下载；project / workflow 增加 `@InnerAuth` 的 inner page/summary/delete 接口。
- 下载即销毁：结果文件下载成功后原子销毁；重复下载提示“结果文件已被下载或已过期，请重新发起”；下载防重不做。

### 2.3 system 同步导出迁移 + 任务中心 + 进度条
- 8 类 system 导出改为异步：用户、角色、参数配置、字典类型、字典数据、岗位、操作日志、登录日志；`ExcelUtil` 增加分页写出方法；删除旧同步台账导出 `ProjectLedgerController.export` 与 `ExportLimitUtils`。
- 前端新增独立任务中心 `pages/system/TaskCenter.jsx` 和 `components/file/ProgressBar.jsx`，入口放在“系统管理 → 任务中心”；按业务分类 Tab（全部/项目任务/项目台账/测试管理/申报审批/系统管理）+ 汇总卡 + 下载 + 删除；删除旧 `AsyncTaskDrawer.jsx` 以及 Topbar/Apply 旧入口。
- 上传/下载使用 XHR 进度（`onprogress`）；导入/导出使用 `ProgressReporter`（Redis bitmap），任务中心 2 秒轮询；`ExportButton` / `ImportButton` / `FileUpload` / 文件中心 / 项目文件 / 申报页面接入进度展示。

---

## 3. 阶段 4 验证结论

| 项目 | 结果 | 证据 |
|---|---|---|
| 后端全量单测 `mvn -o test` | BUILD SUCCESS；project 147、workflow 6、monitor 47、system 7 等全部通过，0 failures / 0 errors | `logs/stage4-mvn-test.log` |
| 后端全量打包 `mvn -o -DskipTests package` | BUILD SUCCESS；五服务重启后 6800/6801/6806/6808/6880 端口就绪 | `logs/stage4-mvn-package.log` |
| 前端构建 `npm run build` | 成功，built in 42.63s | `logs/stage4-web-build.log` |
| 项目文件上传/版本/下载/批量 zip | 浏览器上传新文件成功；历史版本弹窗上传同名 v2 成功；版本下载与批量下载接口均 `ok` | 浏览器 DOM/网络记录 |
| 申报附件上传/绑定/下载 | 发起申报表单上传附件，保存草稿生成 `SB202612220001`，详情可见附件并下载成功 | 浏览器 DOM/网络记录 |
| 文件中心分页/下载/缺失筛选 | 共 13 条，第 2 页可翻页；按项目文件筛选 8 条；正常文件下载 `ok`；缺失文件下载按钮禁用 | 浏览器 DOM/网络记录 |
| 导出与任务中心 | 台账导出生成异步任务并在任务中心显示；下载结果成功且下载即销毁；分类 Tab 与汇总数量正确；申报导出任务按来源展示 | 截图 `docs/screenshots/stage4-task-center.png` |
| 任务中心降级与恢复 | 停 project 后提示“项目服务暂不可用，已展示其余任务”，其余来源正常；重启后提示消失、聚合数量恢复 | 浏览器 DOM 记录 |
| 模板下载 | 用例库展开“导入用例 → 下载导入模板”，`/project/test/case/import/template` 返回 `ok` | 浏览器网络记录 |
| 阶段 1–3 已有覆盖 | 头像接口 404；登记失败/重试；system 8 类导出下载；登录日志进度 43%→88%→100%；重复下载提示；相同参数去重复用 | 任务清单阶段 1–3 验证记录 |

---

## 4. 明确不做 / 未覆盖项

- `GET /system/async-task/{taskId}` 详情接口：已确认不做，任务中心列表字段满足展示需要。
- 网关 `/inner/**` 拦截：按用户确认保持现状，不改网关规则，继续依赖 `@InnerAuth` 校验 `from-source=inner`。
- `AsyncTaskEngine` 边界测试：按用户确认只补线程池上下文隔离用例，不补 Redis 异常、残留 key、启动恢复用例。
- 下载防重：不做，仅保留“下载即销毁”。
- 分片上传/断点续传：列入二期，本期只做前端上传/下载进度条。
- 阶段 0 待确认：0.1 旧文件迁移方式、0.3 `ASYNC_RESULT` 用常量还是字典、0.4 分片二期已实际按二期处理；0.2 网关已确认保持现状。
- 本地验证数据：项目“我要offer”下保留了 `stage4-project-upload.txt`（v1/v2）、申报草稿 `SB202612220001` 与测试附件；未清理，如需干净环境可手工删除。

---

## 5. 上线/本地验证步骤

1. 线上先执行 `sql/2026-12-21-file-register-status.sql`，再执行 `sql/2026-12-21-async-task-unify.sql`（本次未执行代码部署）。
2. 部署新代码后检查服务健康：auth 6800 / system 6801 / project 6806 / workflow 6808 / gateway 6880。
3. 冒烟路径：
   - `POST /auth/login` → `GET /system/user/getInfo`；
   - 项目文件上传，确认业务表 `register_status=1` 且文件中心可见；停 system 上传仍成功并显示“未同步到文件中心”，恢复后重试成功；
   - 导出任意列表，任务中心出现任务并进度更新，下载结果成功，再次下载提示已销毁/过期；
   - 任务中心按分类 Tab 查看、删除终态任务；停 project 验证降级提示后恢复；
   - 测试用例库下载导入模板。
4. 回归重点：上传/下载校验、文件中心分页/筛选、申报附件权限、异步任务去重与下载即销毁、system 八类导出、任务中心分类与删除。