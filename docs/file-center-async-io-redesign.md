# PMHub 文件中心与异步导入导出重构设计

- 日期：2026-12-16
- 状态：方案已讨论，待按阶段实施
- 适用范围：PMHub 项目材料、任务交付物、申报附件、Excel 导入导出、异步任务中心

## 1. 背景与目标

当前上传、下载、导入导出能力分散在 `pmhub-project`、`pmhub-workflow`、`pmhub-system` 三个服务中，主要问题包括：

- 项目文件版本按“项目 + 材料类型”串联，连续上传多个不同文件会被错误展示为同一文件的多个版本。
- 上传大小限制、异常文案、文件大小单位、下载文件名编码不一致。
- 同名物理文件可能互相覆盖；二进制下载失败时，前端可能把 JSON 错误响应保存成坏文件。
- 任务模板、交付物模板依赖服务器本地静态文件，文件缺失后接口 500。
- 任务导入失败时只有通用 500，无法返回成功条数、失败行和具体原因。
- 导出请求同步占用 Web 线程，数据量增大后容易超时；前端缺少统一任务状态反馈。

本次重构目标：

1. 存储层抽象为本地文件存储接口，统一文件 key、大小、类型和下载响应规则。
2. 各业务库使用同构文件表和统一前后端契约，但权限、事务、版本逻辑仍归属于业务服务。
3. 项目文件严格按项目成员鉴权；只有 `pmhub_project_member` 中的项目成员可以查看和下载。
4. 导入导出全部异步化，任务表放在业务库，前端使用统一任务组件和轮询逻辑。
5. 前端提供统一上传、文件列表、导入导出任务交互，替换各页面分散实现。
6. 旧文件和导入导出测试数据不做迁移，确认后通过清理脚本删除。

## 2. 已确认的关键决策

| 决策项 | 结论 |
|---|---|
| 存储方式 | 一期只实现本地磁盘，但后端抽象 `FileStorage`，为以后扩展 MinIO/OSS 留口。 |
| 文件表位置 | 采用“统一模型、业务库落表”：project、workflow 各自维护同构文件表，不建跨服务中央文件表。 |
| 文件权限 | 项目文件按项目成员实时判定，不使用部门/角色/用户 ACL 快照；申报附件按申报单参与权限判定。 |
| 异步任务 | 任务表和执行器放在实际处理业务的服务中；前端任务中心组件和接口契约统一。 |
| 通用上传 | 前端只维护一套上传 API 封装和 UI 组件；后端按业务服务提供同构接口，不强行做跨库单入口。 |
| 历史数据 | 旧文件、旧附件、旧任务导入导出测试数据不迁移，提供清理 SQL 和磁盘清理说明。 |
| Excel 技术 | 继续使用项目已引入的 EasyExcel/POI；异步导出采用流式写，导入采用流式读和分批入库。 |

> 说明：“统一文件表”在本方案中指统一字段模型、状态语义、存储规则、接口响应和前端组件；由于 project 与 workflow 分库，不物理合并为一张跨库表。

## 3. 当前技术栈

### 3.1 后端

- Java 17、Spring Boot / Spring Cloud Alibaba、Nacos 注册与配置中心。
- Spring Cloud Gateway，统一入口端口 `6880`。
- `pmhub-auth` 认证服务 `6800`。
- `pmhub-system` 系统服务 `6801`。
- `pmhub-project` 项目/任务/台账服务 `6806`。
- `pmhub-workflow` 审批/申报服务 `6808`。
- MyBatis-Plus + XML Mapper、MySQL 8、Redis。
- 已有 `pmhub-api-system`、`pmhub-api-workflow` Feign 模块；本方案一期不新增跨服务文件 Feign 调用。
- Excel：RuoYi 风格 `ExcelUtil` 与 `@Excel` 注解；`pmhub-base-core` 已引入 EasyExcel 依赖。

### 3.2 前端

- React 18、Vite 5、Tailwind CSS 3、zustand、react-router 6。
- 请求层为 `src/lib/http.js` 中自封装的 fetch；`axios` 虽在依赖中，但当前源码未使用。
- 文件下载工具：`src/lib/download.js`。
- 后端字段适配：`src/lib/backendAdapter.js`。
- 暂无前端 Excel 解析/生成库，也无统一上传进度、导入错误报告和异步任务组件。

### 3.3 文件存储

- 当前根目录由 Nacos 配置 `pmhub.profile` 控制，Windows 开发环境实际为 `C:\data\uploadPath`。
- 现有路径按“业务目录 / 用户名 / 日期 / 原始文件名”组织，存在同名覆盖风险。
- 新路径改为按“业务类型 / 年月 / UUID 文件名”组织，原始文件名只存数据库，不参与物理路径。

## 4. 总体结构

```text
浏览器
  ├─ FileUpload / FileList / TaskCenter 通用组件
  ├─ src/api/file.js
  └─ src/api/asyncTask.js
           │
           ▼
Gateway /dev-api
           │
 ┌─────────┴──────────────────────┐
 │ pmhub-project                  │ pmhub-workflow
 │ 项目文件、任务交付物、异步任务    │ 申报附件、申报导出任务
 │ ProjectMemberGuard             │ ApplyAccessGuard
 │ FileStorage（本地实现）          │ FileStorage（本地实现）
 └────────────────────────────────┴──────────────────────┘
           │
           ▼
 本地磁盘 ${pmhub.file.root}
```

一期不把文件元数据集中到 system：

- 项目文件列表、项目成员校验、项目动态、任务状态可以在 project 服务本地事务内完成。
- 申报附件先传后绑、审批权限判断留在 workflow。
- 系统管理类导出仍由 system 服务实现同一套异步任务契约。
- `FileStorage` 只负责物理读写，不负责业务权限和业务版本。

## 5. 文件存储设计

### 5.1 存储接口

在 `pmhub-base-core` 中增加文件存储抽象，避免各服务继续直接拼接磁盘路径：

```java
public interface FileStorage {

    StoredFile store(StoreFileRequest request) throws IOException;

    InputStream load(String storageKey) throws IOException;

    boolean exists(String storageKey);

    void delete(String storageKey);
}
```

建议请求与返回对象：

- `StoreFileRequest`：输入流、原始文件名、扩展名、业务目录、文件大小、contentType。
- `StoredFile`：`storageKey`、`storedName`、`sizeBytes`、`contentType`、`md5`。

一期提供 `LocalFileStorage`：

- 根目录：`pmhub.file.root`，默认复用 `${pmhub.profile:/data/uploadPath}`。
- 存储 key：`{service}/{bizType小写}/{yyyyMM}/{uuid}.{ext}`。
- 示例：`project/project_material/202612/8f34c7d2caa842fb91c2d76a77.xlsx`。
- 原始文件名仅用于下载响应头和页面展示，不参与物理命名。
- 下载时使用 RFC 5987 编码中文文件名，避免不同浏览器文件名乱码。

### 5.2 上传限制与校验

Nacos 共享配置显式增加：

```yaml
spring:
  servlet:
    multipart:
      max-file-size: 50MB
      max-request-size: 100MB

pmhub:
  file:
    root: ${pmhub.profile:/data/uploadPath}
    temp-expire-hours: 24
    allowed-ext:
      default: doc,docx,xls,xlsx,ppt,pptx,pdf,png,jpg,jpeg,gif,zip,txt,csv
```

校验规则：

1. 空文件拒绝。
2. 扩展名不在白名单拒绝，并返回明确的“不支持的文件类型”。
3. 超过大小限制返回“文件大小超过 50MB”，不能再固定提示 50MB 但实际按 1MB 拦截。
4. 存储失败时不写文件元数据；如已产生临时物理文件，尝试删除。
5. 前端上传前执行相同的大小和扩展名校验，但以后端校验为准。

网关如需要调整请求体缓存，同步配置 `spring.codec.max-in-memory-size`；正常 multipart 转发不应被网关缓存到内存。

## 6. 通用文件表模型

### 6.1 表落在业务库

- `pmhub-project`：重建项目文件表，表名沿用 `pmhub_project_file`，避免无意义改名；该表同时承载项目材料、任务交付物、封面、异步导出产物等文件记录。
- `pmhub-workflow`：重建申报附件表 `pmhub_apply_file`。
- 两张表核心字段保持一致；业务特有字段允许保留。

由于旧数据是测试数据且不迁移，阶段 0 提供独立 SQL 脚本：

- 清理旧表数据或 DROP 后按新 DDL 重建。
- 清理 `pmhub_project_log` 中指向旧上传文件的动态。
- 磁盘文件由人工确认后清理，SQL 不操作文件系统。

### 6.2 project 库建议 DDL

```sql
CREATE TABLE pmhub_project_file (
  id                VARCHAR(64)  NOT NULL COMMENT '文件ID',
  biz_type          VARCHAR(40)  NOT NULL COMMENT '业务类型：PROJECT_MATERIAL/TASK_DELIVERABLE/PROJECT_COVER/ASYNC_RESULT/TEMPLATE',
  project_id        VARCHAR(64)  NULL COMMENT '项目ID；异步个人产物可为空',
  task_id           VARCHAR(64)  NULL COMMENT '任务ID；任务交付物时填写',
  biz_id            VARCHAR(64)  NULL COMMENT '通用业务ID，非项目类文件可填任务或任务记录ID',
  field_key         VARCHAR(64)  NULL COMMENT '字段标识：cover/deliverable/attachment/result 等',
  category          VARCHAR(32)  NOT NULL DEFAULT 'other' COMMENT '材料分类：process/mid/final/other',
  group_id          VARCHAR(64)  NOT NULL COMMENT '文件族ID；同一逻辑文件的多个版本共享',
  version_no        INT          NOT NULL DEFAULT 1 COMMENT '文件族内版本号',
  is_latest         TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '是否最新版本：1是 0历史',
  original_name     VARCHAR(255) NOT NULL COMMENT '原始文件名',
  stored_name       VARCHAR(255) NOT NULL COMMENT '物理存储文件名',
  storage_key       VARCHAR(500) NOT NULL COMMENT '相对存储根目录的key',
  file_url          VARCHAR(500) NOT NULL COMMENT '访问地址，统一为下载接口地址',
  size_bytes        BIGINT       NOT NULL DEFAULT 0 COMMENT '文件大小，单位字节',
  content_type      VARCHAR(128) NULL COMMENT 'MIME类型',
  extension         VARCHAR(32)  NULL COMMENT '扩展名，不含点',
  md5               VARCHAR(64)  NULL COMMENT '文件摘要，一期仅记录',
  audit_status      TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '材料审核状态：0未审核 1通过 2驳回',
  uploader_id       BIGINT       NOT NULL COMMENT '上传人用户ID',
  uploader_name     VARCHAR(64)  NULL COMMENT '上传人姓名',
  deleted           TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '逻辑删除：0否 1是',
  deleted_time      DATETIME     NULL COMMENT '删除时间',
  created_by        VARCHAR(64)  NULL COMMENT '创建人',
  created_time      DATETIME     NULL COMMENT '创建时间',
  updated_by        VARCHAR(64)  NULL COMMENT '更新人',
  updated_time      DATETIME     NULL COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_project_latest (project_id, biz_type, category, is_latest, deleted),
  KEY idx_group_version (group_id, version_no),
  KEY idx_task (task_id),
  KEY idx_biz (biz_type, biz_id),
  KEY idx_uploader (uploader_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='项目/任务通用文件表';
```

### 6.3 workflow 库建议 DDL

```sql
CREATE TABLE pmhub_apply_file (
  id                VARCHAR(64)  NOT NULL COMMENT '附件ID',
  biz_type          VARCHAR(40)  NOT NULL DEFAULT 'APPLY_ATTACHMENT' COMMENT '业务类型',
  apply_id          VARCHAR(64)  NULL COMMENT '申报单ID；先传后绑时为空',
  biz_id            VARCHAR(64)  NULL COMMENT '通用业务ID，一期与apply_id保持一致',
  field_key         VARCHAR(64)  NULL COMMENT '附件字段标识',
  category          VARCHAR(32)  NULL COMMENT '附件分类',
  group_id          VARCHAR(64)  NOT NULL COMMENT '文件族ID',
  version_no        INT          NOT NULL DEFAULT 1 COMMENT '版本号',
  is_latest         TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '是否最新',
  original_name     VARCHAR(255) NOT NULL COMMENT '原始文件名',
  stored_name       VARCHAR(255) NOT NULL COMMENT '物理存储文件名',
  storage_key       VARCHAR(500) NOT NULL COMMENT '存储key',
  url               VARCHAR(500) NOT NULL COMMENT '下载接口地址',
  size_bytes        BIGINT       NOT NULL DEFAULT 0 COMMENT '文件大小，单位字节',
  content_type      VARCHAR(128) NULL COMMENT 'MIME类型',
  extension         VARCHAR(32)  NULL COMMENT '扩展名',
  md5               VARCHAR(64)  NULL COMMENT '文件摘要',
  uploader_id       BIGINT       NOT NULL COMMENT '上传人ID',
  uploader_name     VARCHAR(64)  NULL COMMENT '上传人姓名',
  bind_status       TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '绑定状态：0临时未绑定 1已绑定',
  deleted           TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  deleted_time      DATETIME     NULL COMMENT '删除时间',
  created_by        VARCHAR(64)  NULL COMMENT '创建人',
  created_time      DATETIME     NULL COMMENT '创建时间',
  updated_by        VARCHAR(64)  NULL COMMENT '更新人',
  updated_time      DATETIME     NULL COMMENT '更新时间',
  PRIMARY KEY (id),
  KEY idx_apply (apply_id, deleted),
  KEY idx_group_version (group_id, version_no),
  KEY idx_uploader_status (uploader_id, bind_status),
  KEY idx_biz (biz_type, biz_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='申报通用附件表';
```

### 6.4 版本语义

版本只在“同一个文件族”内递增：

- 用户在文件列表中点击“上传新材料”：生成新的 `group_id`，`version_no=1`。
- 用户在某个已有文件上点击“上传新版本”：继承原 `group_id`，`version_no=当前最大版本+1`，并在同一事务内把旧版本 `is_latest` 置为 `0`。
- `category` 是材料分类，不是文件身份；不能再按 `(project_id, category)` 把所有文件串成同一版本链。
- 版本列表按 `group_id` 查询，不再按项目和材料类型查询全部文件。

## 7. 权限设计

### 7.1 项目成员判定

项目文件的查看、列表、下载、预览、版本列表统一使用项目成员校验。身份只从登录态获取，不允许前端传入 `userId`。

判定 SQL：

```sql
SELECT COUNT(1)
FROM pmhub_project_member
WHERE pt_id = #{projectId}
  AND type = 'project'
  AND user_id = #{userId};
```

同时要求：

- 项目存在且未逻辑删除。
- 任务文件先通过任务记录解析 `project_id`，再执行成员校验。
- 批量下载时所有文件必须属于当前用户可访问的项目；任一文件无权限则在响应提交前失败，并指出对应文件名。
- 下载、预览、列表、版本查询使用同一校验方法，避免接口口径分叉。

新增项目文件专用组件，例如 `ProjectFileAccessGuard`：

```java
@Component
@RequiredArgsConstructor
public class ProjectFileAccessGuard {

    private final ProjectMapper projectMapper;
    private final ProjectMemberMapper memberMapper;

    public Project requireProject(String projectId) { ... }

    public void assertMember(String projectId, Long userId) {
        Project project = requireProject(projectId);
        Long count = memberMapper.selectCount(
            new LambdaQueryWrapper<ProjectMember>()
                .eq(ProjectMember::getPtId, project.getId())
                .eq(ProjectMember::getType, "project")
                .eq(ProjectMember::getUserId, userId)
        );
        if (count == null || count == 0) {
            throw new ServiceException("无权访问该项目文件");
        }
    }
}
```

### 7.2 写操作权限

一期建议口径：

- 查看、下载、上传、上传新版本、设为最新：项目成员均可。
- 删除文件：仅上传人或项目负责人可执行，避免普通成员互相删除材料。
- 项目负责人以 `pmhub_project_member.creator=1` 或 `pmhub_project.user_id` 判定。

如果业务希望“所有成员均可删除”，在开发前确认后调整；未确认前按更保守的“上传人/负责人可删”实现。

### 7.3 与现有 ProjectAccessGuard 的关系

现有 `ProjectAccessGuard` 服务于台账、成果、经费、报告等模块，包含学校领导、学院领导、辅导员等数据范围。本次文件权限按已确认口径**只认项目成员**，因此：

- 不直接复用 `assertViewable` 作为文件下载权限，避免院领导等数据范围自动获得附件下载权。
- 不修改台账等模块的既有权限口径。
- 如后续需要“学院领导可检查项目材料”，再作为独立需求增加显式授权，不与本次成员链路混在一起。
- 超级管理员默认也不自动获得业务文件下载权限；运维排查通过服务器文件和数据库审计，不提供越权下载入口。

> 待业务确认的边界：若项目导师未写入 `pmhub_project_member`，则一期不自动拥有文件权限。项目创建/负责人变更逻辑应保证负责人、导师等应参与人员写入成员表；否则需要在文件 Guard 中显式增加导师判定，不能默认扩大到所有管理角色。

### 7.4 申报附件权限

workflow 服务按申报单现有可见性实现：

- 申报人本人可上传、绑定、查看、下载自己的附件。
- 当前审批节点处理人可查看、下载审批所需附件。
- 审批管理员可按既有申报管理权限查看。
- 未绑定的临时附件仅上传人本人可下载或绑定。

## 8. 后端接口设计

### 8.1 项目文件接口

统一前缀：`/project/file`。

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/upload` | 上传文件；参数含 `projectId`、`bizType`、`taskId`、`category`、`groupId`。 |
| POST | `/list` | 按项目、分类、文件族、关键字分页查询当前文件。 |
| GET | `/versions` | 按 `groupId` 查询版本列表。 |
| POST | `/new-version` | 在指定文件族下上传新版本。 |
| POST | `/switch-latest` | 将指定版本设为最新。 |
| POST | `/rename` | 修改展示文件名。 |
| POST | `/delete` | 逻辑删除，仅上传人或负责人。 |
| GET | `/download/{fileId}` | 单文件下载，鉴权后流式输出。 |
| POST | `/batch-download` | 请求体传 fileIds，服务端鉴权并流式输出 zip。 |

上传成功返回统一结构：

```json
{
  "code": 200,
  "data": {
    "fileId": "xxx",
    "originalName": "需求文档.docx",
    "sizeBytes": 102400,
    "category": "process",
    "groupId": "yyy",
    "versionNo": 1,
    "url": "/project/file/download/xxx"
  }
}
```

批量下载改为 JSON 请求体，不再把大量 ID 拼在 query/form 字符串中。压缩包内同名文件自动追加序号；物理文件缺失时记录日志并跳过，但若所有文件均缺失则在写响应前返回业务错误。

### 8.2 申报附件接口

统一前缀：`/workflow/apply/file`。

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/upload` | 上传临时附件，返回 fileId。 |
| POST | `/bind` | 申报单保存时将 fileIds 绑定到 applyId。 |
| GET | `/list/{applyId}` | 查询申报单附件。 |
| GET | `/download/{fileId}` | 按申报单权限下载。 |
| POST | `/delete` | 删除未绑定附件或申报人本人附件。 |

### 8.3 异步任务接口

project 服务一期先实现，workflow/system 后续使用相同契约：

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/async-task/page` | 查询当前用户的导入导出任务。 |
| GET | `/async-task/{id}` | 查询任务状态、进度、结果文件。 |
| POST | `/task/export` | 创建任务导出，返回 taskId。 |
| POST | `/task/export-all` | 创建全部任务导出任务。 |
| POST | `/task/import` | 上传 Excel 并创建导入任务。 |
| GET | `/task/template` | 从 classpath 下载任务导入模板。 |

任务创建后立即返回，不在 HTTP 请求中同步生成 Excel。

## 9. 异步导入导出设计

### 9.1 任务表

project 库新增 `async_task`：

```sql
CREATE TABLE async_task (
  id              VARCHAR(64)  NOT NULL COMMENT '任务ID',
  task_type       VARCHAR(16)  NOT NULL COMMENT 'IMPORT/EXPORT',
  biz_type        VARCHAR(40)  NOT NULL COMMENT 'TASK_IMPORT/TASK_EXPORT/LEDGER_EXPORT 等',
  status          VARCHAR(16)  NOT NULL COMMENT 'PENDING/RUNNING/SUCCESS/PARTIAL/FAILED',
  params_json     LONGTEXT     NULL COMMENT '导出筛选条件或导入参数快照',
  source_file_id  VARCHAR(64)  NULL COMMENT '导入源文件ID',
  result_file_id  VARCHAR(64)  NULL COMMENT '导出文件或导入错误报告文件ID',
  total_count     INT          NOT NULL DEFAULT 0 COMMENT '总条数',
  success_count   INT          NOT NULL DEFAULT 0 COMMENT '成功条数',
  fail_count      INT          NOT NULL DEFAULT 0 COMMENT '失败条数',
  error_msg       VARCHAR(2000) NULL COMMENT '任务级失败原因',
  start_time      DATETIME     NULL COMMENT '开始时间',
  finish_time     DATETIME     NULL COMMENT '结束时间',
  create_by       VARCHAR(64)  NULL COMMENT '创建人',
  create_time     DATETIME     NULL COMMENT '创建时间',
  update_by       VARCHAR(64)  NULL COMMENT '更新人',
  update_time     DATETIME     NULL COMMENT '更新时间',
  deleted         TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (id),
  KEY idx_creator_status (create_by, status, create_time),
  KEY idx_biz_type (biz_type, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='异步导入导出任务';
```

状态机：

```text
PENDING → RUNNING → SUCCESS
                  ↘ PARTIAL   （导入完成，但存在失败行）
                  ↘ FAILED    （文件无法解析、模板错误、系统异常等任务级失败）
```

应用启动时将本服务残留的 `RUNNING` 任务更新为 `FAILED`，避免服务重启后前端无限轮询。

### 9.2 执行器

在业务服务内定义独立 IO 线程池，例如核心线程 2、最大线程 4、队列 50，线程名前缀 `pmhub-io-`。不使用无界队列的默认异步执行器。

防重复提交：同一用户、同一 `bizType`、相同参数指纹存在 `PENDING/RUNNING` 任务时，直接返回已有任务 ID。

### 9.3 导出流程

1. Controller 只做参数校验、权限范围计算和任务记录创建。
2. 后台任务分页查询数据，建议每批 2000 条，使用 EasyExcel 流式写入临时文件。
3. 写入完成后通过 `FileStorage` 保存为 `ASYNC_RESULT` 文件，并更新 `result_file_id`、状态和计数。
4. 导出查询必须沿用列表数据权限；任务导出不能因为异步执行而绕过项目成员限制。未指定项目时，只查询当前用户作为成员的项目数据。
5. 结果文件保留 7 天，由定时任务清理物理文件和过期记录。

### 9.4 导入流程

1. 前端上传 Excel，后端保存源文件并创建 `IMPORT` 任务，立即返回 taskId。
2. EasyExcel 流式读取，逐行执行校验：
   - 必填字段；
   - 项目编码存在且当前用户为成员；
   - 阶段、状态、枚举值合法；
   - 执行人、成员关系、日期格式合法；
   - 业务唯一键和父子任务关系合法。
3. 有效行按批次入库，建议每批 200 条；整批失败时降级为逐行处理，避免一条坏数据导致整批回滚。
4. 失败行生成错误报告 Excel：保留原始列并追加“错误原因”列。
5. 全部成功为 `SUCCESS`；存在成功和失败行为 `PARTIAL`；文件无法解析等任务级错误为 `FAILED`。
6. 错误报告作为 `result_file_id` 供前端下载，任务详情展示总数、成功数、失败数。

### 9.5 模板管理

任务导入模板和交付物模板放入服务 `src/main/resources/template/`，从 classpath 读取；不再依赖服务器上手工创建 `C:\data\uploadPath\template`。

如需允许管理员动态替换模板，再使用 `biz_type=TEMPLATE` 的文件记录和后台管理页面；一期不做动态模板管理。

## 10. 前端设计

### 10.1 API 层

新增 `src/api/file.js`，按业务服务映射接口：

```js
uploadProjectFile({ file, projectId, taskId, category, groupId, onProgress })
listProjectFiles(params)
downloadProjectFile(fileId)
batchDownloadProjectFiles(fileIds)
newProjectVersion(...)
switchProjectLatest(fileId)
deleteProjectFiles(fileIds)

uploadApplyFile(...)
bindApplyFiles(...)
downloadApplyFile(fileId)
```

新增 `src/api/asyncTask.js`：

```js
createExportTask(bizType, params)
createImportTask(bizType, file, onProgress)
getAsyncTask(id)
pageAsyncTasks(params)
```

页面组件不直接 `fetch`，字段转换继续放在 `backendAdapter.js`。

### 10.2 通用组件

建议目录：`src/components/file/`、`src/components/io-task/`。

- `FileUpload`：支持点击/拖拽、`accept`、大小前置校验、上传进度、错误提示、上传成功回调。
- `FileList`：按文件族展示当前版本，提供下载、预览、版本记录、上传新版本、删除。
- `ImportButton`：选择文件后创建导入任务并打开任务进度。
- `ExportButton`：按当前筛选条件创建导出任务。
- `TaskRecordDrawer`：展示任务状态、成功/失败数量、结果下载、错误报告下载；进行中任务每 2 秒轮询，终态停止，页面卸载清理定时器。

### 10.3 下载错误处理

`src/lib/http.js` 的 blob 分支不能只判断 `res.ok`：

1. 检查 `Content-Type`。
2. 如果响应是 `application/json`，读取文本并解析 `msg`，reject 给页面提示。
3. 只有真实文件流才调用 `downloadBlob`。
4. 单文件下载、批量下载均补 catch，避免未处理 Promise 异常。
5. 下载文件名优先使用 `Content-Disposition` 中的 `filename*`，解析失败再使用传入文件名。

### 10.4 页面接入顺序

1. `ProjectDetail.jsx`：项目材料上传、列表、版本、下载、批量下载、删除。
2. `Tasks.jsx`：任务导入、导出、模板、任务记录。
3. `Ledger.jsx`：台账异步导出。
4. `Apply.jsx`：申报附件先传后绑、下载和错误提示。
5. `system/Users.jsx`、`Roles.jsx`、`SystemSettings.jsx` 等：系统导出与通用上传接入。

## 11. 历史数据清理

旧文件不迁移。阶段 0 单独提供 `sql/2026-12-16-file-center-cleanup.sql`，内容需经确认后执行，建议包含：

```sql
-- 仅清理测试上传动态；如动态需要保留则不执行本段
DELETE FROM pmhub_project.pmhub_project_log
WHERE operate_type = 'uploadProjectFile';

-- 清理旧项目文件记录
DELETE FROM pmhub_project.pmhub_project_file;

-- 清理旧申报附件记录
DELETE FROM `pmhub-workflow`.pmhub_apply_file;
```

若采用 DROP + 新 DDL 重建，则脚本中明确列出：

```sql
DROP TABLE IF EXISTS pmhub_project.pmhub_project_file;
DROP TABLE IF EXISTS `pmhub-workflow`.pmhub_apply_file;
```

磁盘测试目录由人工确认后删除，例如：

```text
C:\data\uploadPath\project\{用户名}\{日期}\
C:\data\uploadPath\apply\{用户名}\{日期}\
```

SQL 不删除物理文件，避免误删仍需保留的附件。

## 12. 分阶段实施与验收

### 阶段 0：地基

- 新增文件存储配置、`FileStorage` 本地实现和异常提示。
- 产出文件表、异步任务表和清理 SQL。
- 实现项目成员文件鉴权组件。
- 后端单元测试：存储 key、文件名编码、大小/扩展名、成员通过/非成员/项目不存在、批量鉴权。

### 阶段 1：项目材料链路

- 重建 project 文件上传、列表、版本、下载、批量下载、删除接口。
- 前端 `FileUpload`、`FileList` 接入 `ProjectDetail.jsx`。
- 浏览器真实路径验收：
  - 连续上传多个不同文件，列表应显示为多份材料而不是同一版本链。
  - 对同一文件上传新版本，版本号和“最新”标记正确。
  - 下载、批量下载、中文文件名、空文件、超限文件、非法类型、无权限下载均有明确结果。
  - 非项目成员无法通过文件 ID 下载。

### 阶段 2：异步任务与任务导入导出

- 实现 `async_task`、线程池、任务查询和轮询接口。
- 改造任务导出全部、筛选导出、单条导出。
- 修复模板读取，实现导入校验、分批入库和错误报告。
- 前端接入 `Tasks.jsx` 和任务记录抽屉。
- 浏览器验收：全部成功、部分成功、全部失败、错误模板、空文件、重复提交、任务重启后状态。

### 阶段 3：申报附件与其他导出

- workflow 附件表、先传后绑、申报权限下载。
- 台账、申报列表、系统管理列表导出接入异步任务。
- 前端各页面替换旧上传/下载/导出调用。

### 阶段 4：清理与文档

- 删除无引用的旧上传 Executor、旧模板路径和废弃接口。
- 更新接口文档、部署配置和 SQL 执行说明。
- 按 `AGENTS.md` 要求完成后端编译、前端构建、单元测试和浏览器主流程验证。

## 13. 风险与注意事项

- **成员表数据完整性**：若负责人、导师未同步到 `pmhub_project_member`，严格成员口径会导致其无法下载文件；上线前需要核对项目创建和成员变更逻辑。
- **异步任务权限**：任务参数中保存筛选条件时，不能信任前端传入的项目范围；执行时必须重新按当前用户成员关系查询。
- **大文件与磁盘空间**：50MB 单文件上限仍需结合服务器磁盘容量和备份策略；异步导出临时文件需要定时清理。
- **事务边界**：文件元数据、项目动态、版本切换应在同一数据库事务中；物理文件删除放在事务提交后处理，避免数据库回滚但文件已删。
- **历史 URL**：旧 `file_url` 不做兼容迁移，前端同批发布；如存在外部系统收藏旧链接，需要提前告知。
- **SQL 执行约束**：线上只执行经确认的 SQL 脚本，不通过代码执行数据库变更，不做线上代码部署。

## 14. 待最终确认项

1. 删除文件是否采用“上传人或项目负责人可删”的保守口径。
2. 导师、学院领导是否完全不进入一期文件下载权限；若导师需要权限，是写入成员表还是在 Guard 中显式判断。
3. 异步结果文件保留天数是否采用 7 天。
4. 阶段 0 是否直接 DROP 重建旧文件表，还是先 DELETE 并保留旧表结构一个版本周期。
