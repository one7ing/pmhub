# 组织、角色与权限体系重构任务清单

* 日期：2026-12-22
* 范围：`pmhub-system`（角色/部门/菜单/数据范围下发）、`pmhub-project`、`pmhub-workflow`、`pmhub-monitor`、`pmhub-web`
* 使用方式：每完成一项把 `[ ]` 改为 `[x]`；每个阶段完成代码自查、单测、构建和浏览器真实路径验收后，再进入下一阶段。
* 线上约束：线上只允许执行数据库 SQL 脚本，不部署代码；代码改动在本地开发验证。

## 0. 开工前确认（口径已定）

* [x] 角色保留 5 个：`admin`、`management`、`dept_leader`、`project_manager`、`member`，role_key 不变；`119 验收-测试角色`、`120 测试人员` 逻辑删除并清关联。
* [x] 数据范围改由系统管理服务按 `sys_role.data_scope` 计算下发（1 全部 / 2 自定义 / 3 本部门 / 4 本部门及以下 / 5 仅本人）；`project_manager`、`dept_leader` 为 3，`member` 为 5，`admin`/`management` 为 1。
* [x] 部门：`100 我是大牛有限公司` 不动；`101` → 综合管理部（李总）；`304` → 质量保障部（leader 待定）；`306` 挂 `102 产品中心`；`307` 挂 `105 交付中心`；旧称谓清空。
* [x] 负责人按真实账号回填：100 周滔、101 李总、102 周总、103 郑总、104 钱总、105 王总监、300 王宏、305 赵磊；其余留空待指定。
* [x] 测试管理、监控中心、提醒中心、申报审批、台账、预算、文件、通知等补齐权限点；前端侧边栏按 `permissions` 隐藏无权限菜单；部门管理页改为可展开/收起的树形表格。

***

## 阶段 1：角色、部门与权限点 SQL

### 1.1 脚本与部门调整

* [x] 新建 `sql/2026-12-22-org-role-permission.sql`（事务内、可重复执行）。
* [x] `101` 改名“综合管理部”，`304` 改名“质量保障部”，`306.parent_id=102`、`307.parent_id=105`，重算 `ancestors`；历史快照表同步 `101 → 综合管理部`。
* [x] 一级部门 `order_num` 重排：300=1、305=2、101=3、102=4、103=5、104=6、105=7、304=4。
* [x] 负责人按真实账号回填，`sys_dept` 旧称谓残留查询为 0。
* [x] 校验历史快照表无 `101` 旧名残留。

### 1.2 角色数据

* [x] 逻辑删除 119/120，清理 `sys_role_menu`、`sys_user_role`、`sys_role_dept`。
* [x] `sys_role.data_scope` 写回 1/1/3/3/5（admin/management/dept_leader/project_manager/member）。
* [x] 更新 5 个角色的 `role_sort`、`remark`。

### 1.3 权限点菜单

* [x] 新增测试管理菜单组 2300–2318：`test:overview:view`、`test:case:list/add/edit/delete/import/export`、`test:plan:list/add/edit/delete/execute`、`test:report:list/add/edit/delete/export`、`test:config:manage`。
* [x] 监控中心复用 2200/2201/2202（`monitor:view`、`monitor:logger:edit`）。
* [x] 新增 2320–2330、2137–2139：提醒中心 `workflow:notify:list/read`、申报 `workflow:apply:submit/approve`、审批流 `workflow:flow:manage`、发件箱/模板、`project:manage:cancelArchive`、预算经费 `project:expense:list/add/delete`。
* [x] 已有菜单补权限标识：121 `workflow:apply:list`、122 `workflow:apply:todo`、123 `workflow:apply:sync`、124 `workflow:notify:outbox`、2135 `workflow:flow:manage`、2155 `workflow:notify:template`。
* [x] 按职责矩阵重配 `sys_role_menu`：admin 172 条、project_manager 99、dept_leader 57、management 55、member 66（含 `*:*:*` 仅 admin）。
* [x] SQL 本地执行成功，角色、部门、菜单授权结果校验通过。

***

## 阶段 2：系统管理服务统一下发数据范围（后端）

### 2.1 登录态与范围计算

* [x] `LoginUser` 增加 `dataScope`、`scopeDeptIds`；`UserDataScope` 承载计算结果。
* [x] `SysPermissionService.resolveDataScope`：超管/userId=1 → 1；多角色取最大范围；2 读 `sys_role_dept`；3 取用户部门；4 取本部门及子部门；5/空 → 仅本人。
* [x] `SysUserController.info/getInfoByUserId/getInfo/edit` 统一由 `buildLoginUser` 填充并返回数据范围；`SysRoleController` 在角色编辑/数据范围/停用/删除后刷新在线用户 token。

### 2.2 业务模块去 role_key 判断

* [x] `ProjectScopeResolver`、`ProjectScope` 改读 `LoginUser.dataScope/scopeDeptIds`，支持部门集合范围。
* [x] `ApplyScopeResolver`、`ApplyScope` 同步改造；`checkReadable/checkEditable` 改用数据范围判断。
* [x] 项目/工作项/台账/预警/费用/通知 Mapper 与 XML 的 COLLEGE 范围改为 `college_id IN (...)`，空集合兜底 `1=0` 或仅本人/成员。
* [x] `ApprovalFlowServiceImpl` 保持节点配置驱动；全仓仅保留 `RoleKeys.ADMIN` 超管兜底。
* [x] 搜索确认业务模块不再出现 `RoleKeys.MANAGEMENT/DEPT_LEADER/PROJECT_MANAGER/MEMBER` 判断。

### 2.3 单元测试

* [x] 新增/更新 `ProjectScopeResolverTest`、`ApplyScopeResolverTest`、`SysPermissionServiceTest`、`ExpenseServiceImplTest`，覆盖超管、多角色最大范围、2/3/4/5 范围与 role_key 无关性。
* [x] 相关单测运行通过。

***

## 阶段 3：后端权限点补齐

* [x] 测试管理全部控制器补齐 `@RequiresPermissions("test:...")`（用例/计划/报告/概览/属性/库/模板）。
* [x] 提醒中心（Notify/Outbox/Template）补齐 `workflow:notify:list/read/outbox/template`。
* [x] 申报与审批流补齐 `workflow:apply:submit/approve`、`workflow:flow:manage`。
* [x] 项目文件、支出、台账、通知控制器补齐 `project:file:*`、`project:expense:*`、`project:ledger:list`、`project:notify:*`。
* [x] 监控中心沿用 `monitor:view`/`monitor:logger:edit`；修复 `SysLogininforController` 拼写 `monitor:logininfor:unlock`。
* [x] `SysDept` + `SysDeptMapper.xml` 增加 `userCount` 直属成员数查询。
* [x] 后端编译、打包通过。

***

## 阶段 4：前端改造

### 4.1 侧边栏按权限隐藏

* [x] `nav.js` 全部菜单模块补 `perm`，工作台不限制，任务中心/文件管理中心 `adminOnly`。
* [x] `Sidebar.jsx` 按 `permissions`/`roles` 过滤，子项全无权时隐藏父分组，admin 或 `*:*:*` 全显。
* [x] `adminOnly` 与新权限过滤兼容。

### 4.2 角色管理页

* [x] `Roles.jsx` 数据范围文案统一为 1–5：1 全部数据、2 自定义部门、3 本部门、4 本部门及以下、5 仅本人（列表、角色弹窗、数据范围弹窗三处）。
* [x] 页面核对 5 个保留角色名称/数据范围/说明正确展示（管理端保存链路沿用既有接口，未改动）。

### 4.3 部门管理页（可展开部门树）

* [x] `Depts.jsx` 改为树形表格：组树排序、层级缩进、展开/收起箭头、叶子占位对齐、下级数量徽标。
* [x] 默认展开根节点和一级部门；工具栏“展开全部/收起全部”，搜索时禁用避免歧义。
* [x] 部门名称搜索：保留祖先路径、自动全展开、关键字高亮、显示命中统计。
* [x] 列：部门名称（树形）、负责人、排序、成员数、状态、操作（编辑/添加下级/删除）；根节点隐藏删除。
* [x] 弹窗：上级部门树形下拉排除自身及子孙、编辑时部门编号只读、新增不展示可编辑编号、增加排序字段、去掉写死 `parentId=100` 改取动态根节点、根节点禁止改上级、保存后自动展开父节点链路、删除失败 catch 交由请求层 toast。

***

## 阶段 5：构建、联调与浏览器验收

* [x] 后端编译 + 相关单测通过；前端 `npm run build` 成功。
* [x] SQL 脚本重新执行并重启 system(6801)/project(6806)/workflow(6808) 服务，网关/auth/web 在线。
* [x] 接口冒烟：admin `getInfo` 返回 `dataScope=1`、`*:*:*`、部门列表含 `userCount`；project_manager `dataScope=3/depts=101`；dept_leader `dataScope=3/depts=105`；management `dataScope=1`；member `dataScope=5`（仅本人）。
* [x] 接口鉴权：member/PM/dept_leader/management 调用 `/system/dept/list` 均返回 403 文案“没有权限，请联系管理员授权”。
* [x] 浏览器（admin）验收：
  * [x] 部门管理树默认两级展开、收起全部仅剩根节点、展开全部 14 个部门、搜索“质量”仅保留祖先路径 3 行。
  * [x] 编辑弹窗回显部门名称/负责人/排序/部门编号 304 只读/状态。
  * [x] 角色管理页展示 5 个角色及数据范围（全部数据/本部门/仅本人）与说明。
* [x] 浏览器（member 张明）验收：侧边栏仅显示工作台/项目管理/测试管理/申报审批/提醒中心，无监控中心与系统管理；申报审批仅“项目申报”一个子项直达页面。
* [ ] 浏览器补充验收：新增下级、编辑保存、删除被拒 toast；管理员修改角色数据范围/菜单权限保存；用户管理部门下拉与部门树一致。
* [ ] 浏览器补充验收：PM/部门负责人/管理层侧边栏与项目列表数据范围页面级核对（接口层已核对）。
* 已知风险/说明：
  * 任务中心后端暂无权限注解，侧栏已按 `adminOnly` 仅超管可见；如需接口级隔离后续补 `system:async-task:*` 权限点。
  * 测试设置菜单 2318 仅用于菜单权限树展示，前端无独立路由。
  * 304 质量保障部负责人暂无合适账号，待指定后再回填。

***

## 6. 用户账号与角色细化（2026-12-22 追加）

* [x] 新增脚本 `sql/2026-12-22-user-role-org-refinement.sql`，事务内可重复执行并已本地执行通过。
* [x] 现有 21 个账号按 `user_id` 原地改真实姓名拼音账号与昵称，历史业务数据不断；新增 8 个账号，共 29 个启用账号。
* [x] 清理全部 `student/counselor/college/school/leader/zhangzhuguan/wangyuanzhang/liuyinuo` 等测试账号名，旧账号登录返回“用户不存在”。
* [x] 新增 4 个角色：`pmo`（项目管理专员，全部数据）、`qa_admin`（测试管理员，本部门，含 `test:config:manage`）、`tester`（测试工程师，仅本人）、`finance`（财务专员，全部数据只读）。
* [x] `dept_leader` 数据范围调整为 `4 本部门及以下`；修复多角色合并数据范围逻辑（原按数字大小比较导致 4 被 3 覆盖，现按部门集合并集合并选最宽标签，补充单测）。
* [x] 新增 `308 财务部` 挂 100，一级部门顺序重排 300/305/101/308/102/103/104/105，全部 15 个部门负责人回填真实姓名。
* [x] 29 个账号重新分配部门与角色，列：admin 周滔、zhaolei 赵磊（management）、zhangwei 张伟（pmo）、chenjing 陈静（finance）、lijing 李静（dept_leader+qa_admin）、sunke/王嘉禾（tester）等。
* [x] 接口验证：29 个用户、9 个角色、15 个部门；各角色登录数据范围与权限点正确（wanghong scope=4 含 300~304，lijing 双角色 scope=4，chenjing 无申报权限，sunke 无测试配置权限）。

***

## 7. 菜单管理权限点管理改造（方案 B，2026-12-22 追加）

* [x] 后端：`SysMenu` 增加 `roleCount`，`SysMenuMapper.xml` 列表查询补充授权角色数（启用且未删除角色去重计数），system 重新打包重启生效。
* [x] 前端 `pmhub-web/src/pages/system/Menus.jsx` 重写：去掉说明性文案；树形列表支持搜索（名称/路由/权限标识）、类型筛选、显示停用开关、展开全部/收起全部、统计节点数量。
* [x] 表格列：菜单名称（树缩进/展开箭头/类型图标）、类型、路由地址、权限标识（支持复制）、排序、状态、显示、授权角色数、操作（添加下级/编辑/删除）。
* [x] 新增/编辑弹窗按类型展示字段，支持修改上级并排除自身及子孙、按钮必填权限标识格式校验、保存保留原扩展字段；删除改为页面内确认弹窗并处理失败提示。
* [x] 清理历史孤立节点：新建并执行 `sql/2026-12-22-menu-cleanup.sql`，删除父级 109 已不存在的 3 个按钮（1046/1047/1048），`sys_menu` 由 172 调整为 169（目录 9、菜单 32、按钮 128），孤儿节点为 0。
* [x] 浏览器验收：默认隐藏停用节点（共 169 个节点）；打开“显示停用”显示停用节点；搜索“项目申报”保留祖先路径；“按钮”类型筛选正常；收起全部仅剩根节点；展开全部正常；编辑弹窗回显并保存成功；项目管理下新增临时菜单落库后搜索可见、页面确认删除成功且数据库清理干净。

***

## 8. 角色菜单权限树与角色状态切换性能优化（2026-12-22 追加）

* [x] 新增 `pmhub-web/src/components/MenuPermissionTree.jsx`，角色管理“菜单权限”弹窗改为可折叠菜单树：搜索、类型筛选、显示停用、展开/收起全部、类型图标、权限标识展示、父子级联勾选与半选状态。
* [x] 菜单权限保存：保留后端已有的部分勾选父节点，保存时自动补齐已选节点的祖先菜单 id；无改动保存财务专员角色 `sys_role_menu` 仍保持 43 条（2016 详情、2137 预算经费等原有配置未丢失）。
* [x] 性能定位：角色状态切换慢由 `RedisService.getCacheKv("login_tokens:*")` 逐 key `GET` 造成，`updateToken` 按用户重复扫描全部登录 token，7 个用户的角色一次切换约 2 秒以上。
* [x] 性能优化：`RedisService.getCacheKv` 改为 `multiGet` 批量读取；`TokenService` 新增 `updateTokens(List<LoginUser>)` 单次扫描分发刷新；`SysRoleController.refreshUserTokens` 汇总受影响用户后批量更新；前端角色状态切换改为本地更新行状态并禁用重复点击。
* [x] 实测：`dept_leader`（7 人）状态切换由约 2.0~2.2 秒降至约 0.45~0.6 秒，`project_manager`（9 人）约 0.46 秒，`member`（7 人）约 0.28~0.33 秒；浏览器验证停用/启用即时更新且不再额外触发列表请求。