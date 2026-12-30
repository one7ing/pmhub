# 系统配置清理、文件上传保留与审计日志闭环任务清单

* 日期：2026-12-23
* 范围：`pmhub-web`（系统配置页、接口封装）、`pmhub-base-security`（操作日志切面）、`pmhub-system`（操作日志/登录日志控制器、参数服务）、`pmhub-auth` / `pmhub-project` / `pmhub-workflow` / `pmhub-monitor`（依赖基础安全模块的服务重建与验证）、`pmhub-system` 数据库
* 使用方式：每完成一项把 `[ ]` 改为 `[x]`；每阶段完成后进行自查、构建和验证，再进入下一阶段。
* 线上约束：线上只允许执行数据库 SQL 脚本，不部署代码；代码改动仅在本地开发和验证。

## 0. 口径（已确认）

* [x] 文件工具改名为“文件上传”，只保留单文件/批量上传；移除页面内的下载已有文件、下载资源及原始 URL/路径回显；提示并可直接前往“系统管理 → 文件管理中心 → 系统文件”查看上传结果。
* [x] 参数配置保留页签，删除无实际消费的 `sys.account.captchaEnabled`、`sys.index.skinName`、`sys.index.sideTheme`；`sys.user.initPassword`、`sys.account.registerUser` 保留（分别被用户导入和内部注册接口使用）。
* [x] 删除系统配置中的“字典管理”“岗位管理”“通知公告”页签及对应前端接口调用；后端控制器与数据表按方案暂留兼容。
* [x] 清理旧菜单 104 岗位、105 字典、107 公告、108 日志以及对应按钮 1020–1029、1035–1038；保留 106 并改为“系统配置”，将 500 操作日志、501 登录日志挂到 106 下，保留 1030–1034、1039–1045 按钮权限。
* [x] 系统配置页签按权限过滤：参数配置/文件上传使用 `system:config:list`，操作日志使用 `monitor:operlog:list`，登录日志使用 `monitor:logininfor:list`。
* [x] 修复操作日志闭环：`LogAspect` 异步调用 `LogFeignService.saveLog`，`SysOperlogController` 提供 `@InnerAuth POST /system/monitor/operlog` 入库端点。
* [x] 登录日志保留并修复列表权限注解为 `monitor:logininfor:list`；解锁按钮仅对失败记录展示。

***

## 阶段 1：任务清单与验收标准

* [x] 新建任务清单文档并写明各阶段验收标准。
* [x] 自查当前范围没有包含“删除后端字典/岗位/公告控制器和数据表”，避免扩大改动。

***

## 阶段 2：前端系统配置页与接口精简

### 2.1 系统配置页签

* [x] `SystemSettings.jsx` 移除字典管理、岗位管理、通知公告三个页签及对应面板/弹窗代码。
* [x] 系统配置仅保留：参数配置、操作日志、登录日志、文件上传四个页签。
* [x] 页签按登录权限过滤；无任何页签权限时显示无权限提示。

### 2.2 文件上传页签

* [x] “文件工具”改为“文件上传”，保留单文件上传、批量上传。
* [x] 移除“下载已有文件”“下载资源”输入框和按钮。
* [x] 移除上传结果中的 URL、资源路径、内部存储文件名等调试信息，仅展示本次上传文件名和成功提示。
* [x] 页面提供明确提示“请到「系统管理 → 文件管理中心 → 系统文件」查看和下载”；按反馈删除额外“查看已上传文件”卡片，仅保留上传卡片和提示。
* [x] `api/systemFile.js` 只保留上传接口；移除下载接口封装。

### 2.3 前端接口清理

* [x] `api/systemAdmin.js` 移除字典、岗位、公告相关 API 导出（确认无其他页面引用）。
* [x] `api/auth.js` 移除未被引用的字典查询 API。
* [x] `npm run build` 通过，无未使用 import 或编译错误。

**阶段 2 验收标准：**

* 浏览器打开 `/system/settings` 只看到 4 个页签；页签切换正常。
* 文件上传页签无任何下载输入框/按钮；单文件与批量上传均可落库并生成 `sys_file_record` 的 `SYSTEM` 记录；页面提示和跳转文件管理中心可用。
* `npm run build` 成功。

***

## 阶段 3：后端闭环与权限修复

### 3.1 操作日志落库闭环

* [x] `SysOperlogController` 新增 `@InnerAuth` + `@PostMapping` 入库端点，调用 `ISysOperLogService.insertOperlog` 并返回 `R<Boolean>`。
* [x] `LogAspect` 接入 `LogFeignService`，异步调用 `saveLog(operLog, SecurityConstants.INNER)`；失败只记录应用日志，不影响主业务。
* [x] `pmhub-base-security` 引入 `pmhub-api-system` 依赖后编译通过；各服务启动能创建 `LogFeignService`。
* [x] 新增/更新 `SysOperlogControllerTest` 覆盖内部保存成功和空日志参数场景。

### 3.2 登录日志权限修复

* [x] `SysLogininforController.list` 的 `@RequiresPermissions` 改为 `monitor:logininfor:list`。
* [x] 前端登录日志“解锁”按钮仅对失败记录展示；操作列固定在表格右侧，成功记录提供“删除”，失败记录提供“解锁 + 删除”。
* [x] 登录日志补齐客户端字段：记录登录/退出时解析 User-Agent 写入浏览器、操作系统，按 IP 写入登录地点（内网 IP 显示“内网IP”，查询失败兜底“未知”）；历史空值通过 `sql/2026-12-23-login-log-client-fields.sql` 补齐为“内网IP/未知”。

### 3.3 参数配置清理

* [x] 移除 `ISysConfigService.selectCaptchaEnabled` 及实现（确认无调用方）。
* [x] 数据库删除 `sys.account.captchaEnabled`、`sys.index.skinName`、`sys.index.sideTheme` 三条参数。
* [x] 保留 `sys.user.initPassword` 与 `sys.account.registerUser`，并确认代码引用仍可运行。

**阶段 3 验收标准：**

* `pmhub-system` 及相关服务后端编译通过，单测通过。
* 调用一条带 `@Log` 的业务接口后，`sys_oper_log` 新增记录（`status=0`，含操作人、标题、请求 URL、方法）。
* admin 访问登录日志列表正常；无权限角色访问返回 403 文案；解锁接口权限正常。
* 参数配置页列表只剩 2 条有效参数。

***

## 阶段 4：数据库与菜单清理脚本

* [x] 新建 `sql/2026-12-23-system-settings-cleanup.sql`，使用事务，重复执行不报错。
* [x] 删除旧菜单和按钮：104、105、107、108、1020–1029、1035–1038，并同步删除 `sys_role_menu` 对应授权。
* [x] 106 更新为“系统配置”，`path=settings`、`component=system/settings/index`、`perms=system:config:list`。
* [x] 500、501 重新挂到 106 下，保留 `monitor:operlog:*`、`monitor:logininfor:*` 按钮权限 1039–1045。
* [x] 删除无效参数三条（captchaEnabled、skinName、sideTheme）。
* [x] 脚本本地执行并校验：菜单数量、旧权限残留为 0、参数数量为 2、`sys_role_menu` 无悬空授权。

**阶段 4 验收标准：**

* SQL 执行无错误；重复执行结果一致。
* `sys_config` 剩余 `sys.user.initPassword`、`sys.account.registerUser` 两条。
* 菜单与角色权限树中不再出现岗位/字典/公告及旧日志菜单；系统配置下可见参数、操作日志、登录日志权限点。

***

## 阶段 5：构建、重启与真实路径验收

* [x] 后端全量/受影响模块打包成功（先停止占用 jar 的运行进程）。
* [x] 重启 system(6801)、auth(6800)、project(6806)、workflow(6808)；monitor 模块未启用运行，仅参与全量编译验证；确认 gateway(6880)、Nacos、MySQL、Redis、前端(8081)在线。
* [x] 执行参数缓存刷新，确认旧参数缓存键清理。
* [x] 接口冒烟：登录、`/system/config/list`、`/system/monitor/logininfor/list`、文件上传并查询 `/system/file-center/page`、触发一次带 `@Log` 的操作后查询 `/system/monitor/operlog/list`。
* [x] 浏览器（admin）验收 `/system/settings` 四个页签、文件上传提示与跳转、参数仅 2 条、操作日志新增记录、登录日志解锁按钮展示条件。
* [x] 浏览器（非 admin 角色）验收系统配置页签权限过滤和接口 403 提示。
* [x] 记录验证结论；发现问题先修复再复验。

**阶段 5 验收标准：**

* 服务全部在线，核心接口返回 200。
* 浏览器四页签展示正确；文件上传页无下载入口、上传后文件管理中心系统文件可见；操作日志产生真实入库记录；非超管无权限接口被拦截。

***

## 阶段 6：交付前检查

* [x] 无无关文件改动。
* [x] 后端编译、相关单测、前端构建通过。
* [x] 数据库脚本、文档已更新。
* [x] 任务清单所有阶段勾选完成，向用户汇报删除/保留/修复明细和验证结果。

**阶段 6 验收标准：**

* 清单无遗漏勾选项；交付说明包含改动文件、SQL 脚本、验证证据和遗留说明。
***

## 验证记录（2026-12-23）

* 前端构建：
pm run build 成功，入口资源 dist/assets/index-Cr3zpROJ.js。
* 后端构建：mvn -o -q -DskipTests package 成功；LogAspectTest（2 个用例）、SysOperlogControllerTest（2 个用例）通过。
* 数据库：sql/2026-12-23-system-settings-cleanup.sql 执行成功且重复执行无报错；sys_config 剩 2 条有效参数；菜单总数 149；岗位/字典/公告权限残留 0；sys_role_menu 悬空授权 0。
* 接口冒烟：admin 登录后参数列表 2 条；调用 DELETE /system/config/refreshCache 后 sys_oper_log 新增“参数管理/清空数据/admin”记录；文件上传成功后 /system/file-center/page 可见“系统文件”；member（zhouyuwei）调用参数/操作日志/登录日志接口均返回 code=403“没有权限，请联系管理员授权”。
* 浏览器（admin）：/system/settings 仅显示参数配置、操作日志、登录日志、文件上传四个页签；参数列表 2 条；文件上传页无下载输入框/按钮，显示“前往文件管理中心”提示并可跳转；文件管理中心系统文件计数正常；操作日志显示中文类型“清空数据”与记录。
* 浏览器（窄屏 589px 复验）：登录日志表格横向滚动时“操作”列固定在右侧可见，每行提供“删除”，失败记录额外显示“解锁”；文件上传页已删除“查看已上传文件”卡片，仅保留一个上传卡片和去向提示；前端重新构建成功。
* 浏览器（member zhouyuwei）：侧边栏无“系统管理”，直接访问 /system/settings 显示“当前账号没有系统配置的访问权限”。
* 测试上传产生的 2 条 系统配置上传验证.txt 台账及物理文件已清理，系统文件恢复为原 2 条。
* 登录日志客户端字段复验（2026-12-23）：`SysRecordLogServiceTest` 4 个用例通过；`pmhub-auth` 重新打包并重启（6800）；接口登录与退出后 `sys_logininfor` 分别写入 `内网IP / Chrome / Windows 10/11`、`内网IP / Edge / macOS`；历史 1243 条空字段记录已回填为 `内网IP / 未知 / 未知`，空值统计为 0；前端重新构建并在窄屏浏览器验证字段正常展示、固定操作列背景正常。

