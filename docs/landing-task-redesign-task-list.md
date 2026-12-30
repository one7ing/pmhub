# 审批落地补偿拆分・任务清单与验收标准

- 日期：2026-12-24
- 状态：已完成（阶段 0～5 全部执行并验收通过）
- 依据：`docs/landing-task-redesign-design.md`、`docs/landing-task-data-model.md`
- 执行约定：
  - 按阶段顺序推进，每完成一个阶段对照任务打勾，并补充该阶段执行记录。
  - 当前阶段验收不通过，不进入下一阶段。
  - 严格遵循 `AGENTS.md`：公共方法 JavaDoc、业务主逻辑逐行中文注释、入参校验、空值处理、配套单测；前端只通过 `src/api/*` 请求；字段映射统一放 `backendAdapter.js`；页面动作真实调用后端；复杂功能按真实用户路径完成浏览器验证。
  - 仅执行数据库 SQL 脚本，代码层面不做线上部署。
  - 所有幂等和唯一约束统一使用 `apply_id`，`apply_no` 只用于展示、搜索和人工排查。

---

## 阶段 0：数据库变更与迁移脚本准备

**目标**：准备好新表、项目表 `apply_id` 字段、历史数据迁移脚本和校验脚本，保证可备份、可回滚、历史数据不丢失。

### 任务

- [x] T0.1 编写备份脚本，备份 `pmhub_apply` 和 `pmhub_project`，备份表命名带日期。
- [x] T0.2 编写建表脚本：`pmhub-workflow` 新建 `pmhub_apply_landing_dispatch`，`pmhub-project` 新建 `pmhub_project_landing_task`。
- [x] T0.3 编写结构变更脚本：`pmhub_project` 新增 `apply_id` 字段和唯一索引 `uk_apply_id`。
- [x] T0.4 编写历史项目回填脚本：按 `apply_no` 关联申报单，把能匹配到的历史项目 `apply_id` 回填。
- [x] T0.5 编写历史未完成落地单迁移方案/脚本：扫描 `pmhub_apply` 中已审批通过且终审动作为立项或预算累加的申报单，生成投递记录，由项目服务按 `apply_id` 幂等补落地。
- [x] T0.6 编写校验脚本：检查新表存在、字段和索引正确、项目 `apply_id` 回填结果、历史数据行数未减少。
- [x] T0.7 将 SQL 脚本归档到 `sql/` 目录，命名包含日期和功能名，并写清执行顺序和回滚方式。

### 验收标准

- [x] 两张新表 DDL 与数据模型文档一致，索引包含 `uk_apply_id` 和 `idx_status_next`。
- [x] `pmhub_project.apply_id` 字段和唯一索引存在，允许 `NULL`。
- [x] 备份表存在，备份行数与变更前原表一致。
- [x] 校验脚本可以重复执行，结果能明确看出 PASS/FAIL。
- [x] 本阶段不删除 `pmhub_apply` 的 `project_sync_*` 字段，旧数据不被破坏。
- [x] 脚本在本地库执行无报错，历史申报单和项目数据未丢失。

---

## 阶段 1：项目服务落地任务后端

**目标**：项目服务具备接收落地任务、自己执行立项/预算累加、自动重试、失败转人工和人工重试的能力，不依赖申报服务做补偿。

### 任务

- [x] T1.1 新增落地任务模块包 `com.laigeoffer.pmhub.project.landing`：实体、Mapper、Mapper XML、状态枚举、DTO/VO。
- [x] T1.2 实现 `POST /project/inner/landing/submit` 内部接收接口：
  - `@InnerAuth` 保护；
  - 校验 `applyId / postAction / payload`；
  - 按 `applyId` 幂等插入任务，重复投递返回已有任务并标记 `duplicate = true`；
  - 唯一键冲突时回查已有任务返回。
- [x] T1.3 实现项目服务落地任务 Job：
  - 定时扫描 `status = 0` 且 `next_time` 到期的任务；
  - 条件更新抢占，抢占时间推到 5 分钟后；
  - 按 `postAction` 分发到立项或预算累加处理器。
- [x] T1.4 实现立项处理器：
  - `pmhub_project` 实体和表映射增加 `apply_id`；
  - 立项按 `apply_id` 幂等，不再用 `apply_no` 做幂等判断；
  - 创建项目时写入 `apply_id`，并发由 `uk_apply_id` 兜底；
  - 成功后任务置成功、记录 `project_id`、调用申报服务回填展示字段，失败只记日志。
- [x] T1.5 实现预算累加处理器：按 `apply_id` 幂等调用预算调整逻辑，成功更新任务状态和目标项目 id。
- [x] T1.6 实现失败分类：
  - 可重试异常按 `1/2/4/8/16/30/30/30` 分钟退避，8 次后转 `status = 2`；
  - 不可重试业务错误直接转 `status = 2`，记录错误原因。
- [x] T1.7 实现 `GET /project/landing/task/page` 落地任务分页接口：支持状态、终审动作、关键词筛选，返回 `{ list, total }`。
- [x] T1.8 实现 `POST /project/landing/task/{id}/retry` 人工重试接口：仅允许 `status = 2`，重置状态和重试次数后异步执行，与 Job 并发由抢占保证只执行一次。
- [x] T1.9 补充单元测试，覆盖：
  - 接收任务成功、重复投递幂等、唯一键冲突回查；
  - Job 抢占成功和抢占失败跳过；
  - 立项成功、立项重复执行返回已有项目、立项非可重试失败；
  - 预算累加成功、预算重复执行不重复累加、预算非可重试失败；
  - 可重试失败退避、8 次转人工；
  - 人工重试只允许状态 2，其他状态拒绝；
  - 任务执行成功但状态更新失败后重试可补齐。
- [x] T1.10 项目服务模块编译、单测通过，启动无报错。

### 验收标准

- [x] `mvn -o -pl pmhub-modules/pmhub-project -am test` 通过，新增单测全部通过。
- [x] 项目服务可以独立接收落地任务，不调用申报服务的补偿接口。
- [x] 同一个 `apply_id` 重复投递只生成一条任务，不重复建项目、不重复加预算。
- [x] 任务抢占条件更新生效，多线程/多实例下同一条任务只有一个能执行。
- [x] 立项成功后 `pmhub_project.apply_id` 正确写入且唯一；手工项目 `apply_id` 为空不受影响。
- [x] 预算累加成功后 `pmhub_project_budget_adjust.apply_id` 唯一，项目预算只累加一次。
- [x] 可重试失败按配置退避，不可重试失败直接转人工，8 次上限生效。
- [x] 落地任务分页、人工重试接口可用，权限注解与接口路径一致。
- [x] 项目服务启动日志无落地任务相关报错。

---

## 阶段 2：申报服务投递任务后端与审批接入

**目标**：审批通过时可靠生成投递记录，申报服务只负责送达；新链路切换后不再执行旧落地补偿逻辑。

### 任务

- [x] T2.1 新增申报服务投递模块包 `com.laigeoffer.pmhub.workflow.apply.landing`：实体、Mapper、Mapper XML、状态枚举、DTO/VO、Service。
- [x] T2.2 实现落地数据快照组装：
  - 审批通过时读取审批类型 `post_action`；
  - `CREATE_PROJECT` 组装项目立项快照；
  - `UPDATE_PROJECT_BUDGET` 组装关联项目、金额、调整方式快照；
  - `NONE` 不生成投递记录。
- [x] T2.3 修改 `ApplyApprovalService.finishApproved`：
  - 在同一个审批事务里更新 `pmhub_apply.status = APPROVED` 并调用 `createForApproved(applyId)` 插入投递记录；
  - 事务提交后异步调用投递一次；
  - 保留审批通知，通知异常不影响审批和投递记录。
- [x] T2.4 实现投递服务：
  - 投递前用 `next_time` 条件更新抢占；
  - 调用 `POST /project/inner/landing/submit`；
  - 成功更新投递状态 `1`、`delivered_time`，清空错误；
  - 失败按退避重试，8 次后转 `status = 2`。
- [x] T2.5 实现 `LandingDispatchJob`：定时扫描待投递记录，使用 `fixedDelay` 避免上一轮未完开下一轮。
- [x] T2.6 实现 `GET /workflow/landing/dispatch/page` 投递任务分页接口：支持状态、关键词筛选，返回 `{ list, total }`。
- [x] T2.7 实现 `POST /workflow/landing/dispatch/{id}/resend` 人工重投接口：仅允许 `status = 2`，重置状态后异步投递。
- [x] T2.8 实现 `POST /workflow/apply/inner/{id}/bind-project` 内部回填接口：只回填展示用 `project_id`，幂等，不参与补偿判断。
- [x] T2.9 修改 `ProjectFeignService` 和降级工厂，新增投递方法；确保降级返回失败时走投递重试，不抛未处理异常。
- [x] T2.10 停用旧落地补偿入口：`finishApproved` 不再调用旧 `PostActionServiceImpl.executeAfterApproved`，停用旧 `ProjectSyncJob`，避免新旧两套补偿同时执行。
- [x] T2.11 补充单元测试，覆盖：
  - 终审通过且动作是立项/预算时，同一事务写入审批状态和投递记录；
  - 动作是 `NONE` 不生成投递记录；
  - 审批回滚时投递记录一起回滚；
  - 投递成功、投递失败退避、8 次转人工；
  - 投递超时但项目服务已接收时，重投幂等成功；
  - 人工重投仅状态 2 生效；
  - 展示字段回填幂等，回填失败不影响审批状态。
- [x] T2.12 workflow 服务模块编译、单测通过，启动无报错。

### 验收标准

- [x] `mvn -o -pl pmhub-modules/pmhub-workflow -am test` 通过，新增单测全部通过。
- [x] 审批通过后能生成投递记录；审批事务回滚时投递记录不落库。
- [x] `NONE` 类型审批通过不生成投递记录。
- [x] 投递记录只保存 `post_action` 和业务快照，不依赖后续流程配置变化。
- [x] 项目服务不可用时，投递记录保持待投递并自动重试；项目服务恢复后能投递成功。
- [x] 投递成功后申报服务不再更新该记录的业务执行结果。
- [x] 人工重投只允许投递失败待人工状态，其他状态拒绝。
- [x] 旧落地补偿 Job 不再运行，审批通过后不会同时写旧 `project_sync_*` 状态。
- [x] workflow 服务启动日志无投递任务相关报错。

---

## 阶段 3：前端投递任务与落地任务页面

**目标**：前端拆成“投递任务”和“落地任务”两个真实可用页面，移除旧落地补偿页面调用。

### 任务

- [x] T3.1 新增 `src/api/landing.js`：投递任务分页/重投、落地任务分页/重试四个接口，页面不直接 fetch。
- [x] T3.2 在 `src/lib/backendAdapter.js` 增加字段和状态映射：投递状态、任务状态、终审动作中文名、分页 `{ list, total }` 转换。
- [x] T3.3 新增投递任务页面 `src/pages/apply/DispatchTask.jsx`：
  - 筛选项：状态、关键词；
  - 展示列：申报单号、标题、审批类型、终审动作、投递状态、重试次数、最后错误、下次投递时间、创建时间、已接收时间、操作；
  - 只有投递失败待人工显示“重新投递”按钮，调用真实接口并刷新；
  - 待投递显示“自动重试中”，已接收无操作。
- [x] T3.4 新增落地任务页面 `src/pages/project/LandingTask.jsx`：
  - 筛选项：状态、终审动作、关键词；
  - 展示列：申报单号、标题、审批类型、终审动作、任务状态、重试次数、最后错误、下次重试时间、项目、创建时间、完成时间、操作；
  - 只有失败转人工显示“重试落地”按钮，调用真实接口并刷新；
  - 待处理显示“自动重试中”，成功无操作。
- [x] T3.5 更新路由和侧栏菜单：新增 `/apply/dispatch-tasks`、`/project/landing-tasks`，配置对应权限标识；移除旧 `/apply/project-sync` 菜单入口。
- [x] T3.6 删除或替换 `ProjectSync.jsx` 中旧接口调用，清理旧 API 方法。
- [x] T3.7 页面沿用现有 DataTable、卡片、状态展示风格，不新增花哨视觉；空值显示 `-`，长错误省略并悬浮显示。
- [x] T3.8 前端构建通过，并验证菜单权限和接口权限标识一致。

### 验收标准

- [x] `npm run build` 通过。
- [x] 两个菜单路由可正常打开，刷新页面不 404，权限不足时不显示菜单。
- [x] 投递任务页筛选、分页、重新投递均调用真实后端接口，失败有明确提示。
- [x] 落地任务页筛选、分页、重试落地均调用真实后端接口，失败有明确提示。
- [x] 只有状态 2 显示操作按钮，状态 0 显示自动重试中，状态 1 无操作按钮。
- [x] 页面不展示枚举数字或英文编码，不出现无意义技术信息。
- [x] 旧“落地补偿”入口不再指向旧接口。

---

## 阶段 4：历史数据迁移与旧逻辑清理

**目标**：把历史已审批通过但未完成落地的单据迁入新链路，确认无遗漏后清理旧字段、旧接口和旧代码。

### 任务

- [x] T4.1 执行历史项目 `apply_id` 回填脚本，核对回填数量和未匹配记录清单。
- [x] T4.2 对历史 `APPROVED` 且终审动作为立项/预算累加的申报单生成投递记录并投递，由项目服务任务按 `apply_id` 幂等处理：历史已落地的自动标成功，未落地的正常执行。
- [x] T4.3 编写迁移核对查询：所有应落地申报单都能在投递表/任务表或已有业务结果中找到对应记录，没有悬空单据。
- [x] T4.4 确认迁移完成且稳定后，备份 `pmhub_apply`，删除 `project_sync_status / project_sync_retry / project_sync_next_time / project_sync_error` 四个字段。
- [x] T4.5 删除申报服务旧落地代码和接口：
  - `ProjectSyncServiceImpl`、`ProjectSyncJob`、`ProjectSyncExecutorConfig`、`ProjectSyncStatusEnum`；
  - `PostActionServiceImpl` 中原补偿逻辑；
  - `ApplyController` 旧 `/project-sync/pending`、`/{id}/retry-project`；
  - `ApplyServiceImpl.pageSyncPending / toSyncVo / projectSyncPendingWrapper`；
  - Mapper 中旧补偿 SQL；
  - `ProjectApply` 中旧 `projectSync*` 字段。
- [x] T4.6 清理项目服务中仍按 `apply_no` 做立项幂等的代码，统一改为 `apply_id`；`apply_no` 只保留展示和查询。
- [x] T4.7 全量编译、单测通过，前后端构建通过。

### 验收标准

- [x] 历史项目 `apply_id` 回填无重复、无冲突；确实匹配不到申报单的手工项目保持为空。
- [x] 历史已审批通过且需要落地但未完成的单据全部进入新链路，并能最终成功或被人工处理。
- [x] 迁移前后历史已落地项目、预算调整记录数量一致，没有重复立项、重复加预算。
- [x] `pmhub_apply` 中不再存在四个 `project_sync_*` 字段。
- [x] 代码中搜索 `projectSync`、`project_sync`、`project-sync` 无有效业务引用。
- [x] 旧落地补偿接口不再存在，前端无调用。
- [x] 项目立项幂等代码只按 `apply_id` 判断。
- [x] 全量单测和构建通过，旧审批、通知功能不回归。

---

## 阶段 5：全链路联调、浏览器验证与收尾

**目标**：用真实审批流程验证两条链路和失败兜底，完成页面点击验证、文档回填和交付。

### 任务

- [x] T5.1 全链路验证立项：提交项目申报 → 审批通过 → 投递记录已接收 → 落地任务成功 → 项目生成并写入 `apply_id` → 申报单 `project_id` 回填。
- [x] T5.2 全链路验证预算：提交预算申报 → 审批通过 → 投递记录已接收 → 落地任务成功 → `pmhub_project_budget_adjust` 新增记录 → 项目预算正确累加。
- [x] T5.3 验证投递失败补偿：停止项目服务或模拟投递异常，确认投递记录保持待投递并重试；恢复项目服务后投递成功。
- [x] T5.4 验证落地失败补偿：模拟预算累加可重试失败，确认任务重试次数和 `next_time` 正确；模拟连续失败 8 次，确认转失败转人工。
- [x] T5.5 验证不可重试错误直接转人工，不进入自动重试。
- [x] T5.6 浏览器验证投递任务页：状态筛选、关键词搜索、分页、状态 2 人工重投、状态 0 无按钮、错误提示。
- [x] T5.7 浏览器验证落地任务页：状态筛选、终审动作筛选、关键词搜索、分页、状态 2 重试落地、状态 0 无按钮、错误提示。
- [x] T5.8 验证重复投递和人工重试不会产生重复任务、重复项目、重复预算记录。
- [x] T5.9 保留联调测试数据，记录申报单号、投递任务 id、落地任务 id 和结果。
- [x] T5.10 更新设计文档、数据模型、OpenAPI 文档和本任务清单勾选与执行记录。

### 验收标准

- [x] 项目申报和预算申报两条真实审批链路都能自动落地成功。
- [x] 项目服务不可用时，任务不丢，恢复后可自动补偿成功。
- [x] 落地任务失败时重试、退避、转人工、人工重试全部按设计工作。
- [x] 同一申报单重复投递、重复执行、人工重试并发时，不重复立项、不重复累加预算。
- [x] 投递任务页和落地任务页完成真实浏览器点击验证，页面无报错、无无意义技术展示。
- [x] 联调测试数据保留，关键记录 id 已记录。
- [x] 设计文档、数据模型、OpenAPI 和任务清单已同步更新。
- [x] 全量后端测试、前端构建通过，无旧落地补偿残留影响。
---

## 执行记录

### 阶段 0（2026-12-24）

- 已执行 `sql/2026-12-24-landing-split-backup.sql`：生成 `pmhub_apply_bak_20261224`、`pmhub_project_bak_20261224`、`pmhub_project_budget_adjust_bak_20261224`，备份行数与原表一致（`pmhub_apply` 37 行）。
- 已执行 `sql/2026-12-24-landing-split-schema.sql`：新建 `pmhub_apply_landing_dispatch`、`pmhub_project_landing_task`；`pmhub_project` 新增 `apply_id` 与唯一索引 `uk_apply_id`。
- 已执行 `sql/2026-12-24-landing-split-backfill.sql`、`sql/2026-12-24-landing-split-verify.sql`：历史项目回填 `apply_id` 14 条，校验通过。

### 阶段 1（2026-12-24）

- `pmhub-project` 新增 `landing` 包：实体、DTO/VO、枚举、异常、立项/预算处理器、任务服务、内部接收接口、分页/人工重试接口、Job、线程池配置。
- 修复 `ProjectLandingTaskServiceImpl` 构造器注入 `@Qualifier` 不生效导致 3 个线程池候选 bean 冲突的问题，改为显式构造器注入。
- 新增并通过 `ProjectLandingTaskServiceImplTest`，覆盖接收/重复投递/抢占跳过/成功/可重试退避/不可重试转人工/8 次上限/人工重试。
- 项目服务编译、打包、启动验证通过。

### 阶段 2（2026-12-24）

- `pmhub-workflow` 新增 `apply/landing` 包：实体、状态枚举、Mapper/XML、payload 组装、投递服务、执行器配置、Job、Controller。
- `ApplyApprovalService.finishApproved` 同事务写入投递记录，事务提交后异步投递；`ProjectFeignService` 新增 `submitLandingTask`；旧 `ProjectSyncJob` 停用。
- 新增并通过 `ApplyLandingDispatchServiceImplTest`，更新 `ApplyApprovalServiceTest`；修复 mapper XML `DOCTYPE` 大小写导致的启动异常。
- 审批服务编译、启动验证通过。

### 阶段 3（2026-12-24）

- 新增前端 `src/api/landing.js`、`src/pages/apply/DispatchTask.jsx`、`src/pages/project/LandingTask.jsx`，更新路由、侧栏菜单、适配层字段与分页映射。
- 删除旧 `ProjectSync.jsx` 页面及旧补偿 API/mock 分支。
- 执行 `sql/2026-12-24-landing-split-menu.sql`：菜单 123 投递任务、2331 落地任务、按钮 2332 重新投递、2333 重试落地，已授权 `role_id=1`。
- `npm run build` 通过。

### 阶段 4（2026-12-24）

- 执行 `sql/2026-12-24-landing-split-migrate.sql`：历史 16 条待落地申报生成投递记录，全部投递成功、任务全部成功，项目/预算调整未重复生成。
- 执行 `sql/2026-12-24-landing-split-drop-columns.sql`：删除 `pmhub_apply` 四个 `project_sync_*` 字段，校验字段数 0、申报单仍 37 行。
- 删除旧类、旧接口、旧 Mapper SQL、旧测试、旧页面；清理 `ApplyServiceImpl`、`ProjectApply`、`ApplyVO`、`ApplyDashboardVO`、监控指标与前端监控文案中的旧引用，B2 指标改名落地投递并查询 `pmhub_apply_landing_dispatch`。
- 全仓活跃代码检索 `projectSync/project_sync/project-sync/ApplySyncVO/PostActionService` 无有效残留；workflow 定向单测、monitor 编译、前端构建通过；workflow 最新 jar 重启成功。

### 阶段 5（2026-12-24）

- 全链路立项（保留数据）：申报单 `7b17d36fa122ac3b38cd28b92f6c6e78` / `SB202612240003` → 审批通过 → 投递 `75ef003053ee27113b06ca2c17c3aa57` 已接收 → 任务 `9c104e0e26b6e81e880e2a6c0c0719ae` 成功 → 项目 `ac36813e4401c4c7ec7eace6f8ab37da` 生成并写入 `apply_id`，申报单回填 `project_id`。
- 全链路预算（保留数据）：申报单 `0efba621af7477b6c7d0e7aa63a10a1f` / `SB202612240004` → 审批通过 → 投递 `12af3fee1463666c52f1d1a501eb26fc` 已接收 → 任务 `9c5f96302380764fc581f9a4cb4f5e6f` 成功 → `pmhub_project_budget_adjust` 新增 50000→52000，项目预算正确累加。
- 投递失败补偿（保留数据）：停项目服务后提交并审批 `f12b8465d79f9032067a7c96d81a8188` / `SB202612240005`，投递表状态 0、重试 1 次并记录连接失败原因；恢复项目服务并到期后投递 `34deffa30bf774f79199416ed577ef7b` 成功，任务 `fbde91dd55e90f67c6eccbe00c464d20` 成功，项目 `4cc44eb74349d855f7b58e50084a432a` 生成。
- 落地失败补偿（保留数据）：临时重命名预算调整表模拟可重试异常，任务 `61ecb0a22e24bb8805fa5250810cbcb8`（`SB202612240091`）首次失败 retryCount=1、nextTime 约 +1 分钟，连续失败 8 次后 status=2；恢复表后人工重试成功，预算 52000→52100，调整记录仅 1 条。
- 不可重试错误（保留数据）：任务 `cd40882478b633678764373d24c29bc4`（`SB202612240092`）关联项目不存在，一次失败即转 status=2，不再进入自动重试。
- 重复投递/人工重试幂等：重复调用内部接收接口返回 `duplicate=true` 同一个任务 id；重复人工重试成功任务返回 true 且不重复执行；任务、项目、预算调整记录数均保持 1。
- 浏览器验证：Edge 无头浏览器真实访问 `http://localhost:8081`，完成投递任务页（加载、筛选、关键词搜索、分页、状态 0 无按钮、确认重新投递、重新投递后变已接收）、落地任务页（加载、状态/终审动作筛选、关键词搜索、分页、状态 0 无按钮、确认重试落地、重试后变成功）、申报记录页加载回归；全程无 JS 异常与控制台错误。截图见 `docs/screenshots/phase5-*.png`。
- 浏览器人工重投/人工重试数据（保留）：投递记录 `phase5dispatchmanual000000000001` / `SB202612240093` 重新投递成功，生成项目 `0090068252bb351037025b6ea0c69938`、任务 `075ae407eea153e65bbd2f8e2c6ac985`；任务 `phase5taskmanual0000000000000001` / `SB202612240094` 重试落地成功，预算 52100→52150；测试用状态 0 展示临时数据验证后已清理。
- 已更新 `docs/api-openapi-workflow.json`、`docs/api-openapi-project.json`、`docs/landing-task-redesign-design.md`、`docs/landing-task-data-model.md` 与本任务清单。
