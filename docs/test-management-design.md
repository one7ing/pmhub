# PMHub 测试管理设计文档

- 依据：`docs/ones-test-management-research.md`（ONES 实测调研）+ 已确认口径
- 日期：2026-12-18
- 读者：产品、前端、后端、测试
- 范围：测试管理父菜单下的 **概览 / 用例 / 计划 / 测试** 四个子菜单；不保留配置中心；多团队共用用例库；关联工作项与缺陷对接项目管理的工作项；报告实时聚合（不留痕）；导入导出复用现有异步框架

## 0. 设计口径速览

| 项 | 口径 |
| --- | --- |
| 菜单 | 测试管理（父）→ 概览 `/test/overview`、用例 `/test/cases`、计划 `/test/plans`、测试 `/test/reports` |
| 配置中心 | 不建。用例属性/属性配置/用例库权限 → 用例库设置；计划属性/执行配置/项目默认配置/计划权限 → 计划设置；报告模板/报告权限 → 测试 |
| 用例库 | 团队级共享（`tc_library`），不再归属单个项目；模块、用例挂 `library_id`；计划跨库选用例 |
| 工作项/缺陷 | 数据源 = 项目管理的 `pmhub_project_task`（`workItemType`：`REQUIREMENT` 需求 / `TASK` 任务 / `BUG` 缺陷）；缺陷 = `BUG`；优先级取 `taskPriority`（0 最高 … 4 最低）；状态取 `status`（0 未开始 / 1 进行中 / 2 已完成 / 3 已逾期） |
| 报告 | 实时聚合（每次详情请求按关联计划、关联工作项现算），不存快照 |
| 丢弃 | 关联 Wiki 页面、附件/文件、需求跟踪组件、关联迭代、代码/流水线集成配置、缺陷属性分布图表组件、opml 导入（可后置）、AI 助手 |
| 导入导出 | 复用 `AsyncTaskService` + `TaskImportAsyncExecutor` / `TaskExportAsyncExecutor` 模式 + EasyExcel |

---

## 1. 总体架构

```
pmhub-web（React 18 + Vite + Tailwind）
  src/pages/test/
    Overview.jsx          概览
    Cases.jsx             用例库列表
    CaseLibrary.jsx       用例库详情（模块树 + 用例列表 + 右侧详情 + 弹窗）
    CaseLibrarySettings.jsx  用例库设置（信息/用例属性/属性配置/权限/回收站/删除）
    Plans.jsx             测试计划列表
    PlanDetail.jsx        计划详情（用例列表 + 进度 + 执行入口）
    PlanExecute.jsx       用例执行页
    PlanSettings.jsx      计划设置（信息/执行配置/权限/更多）
    Reports.jsx           测试报告列表
    ReportDetail.jsx      报告详情（组件渲染）
    ReportTemplates.jsx   报告模板列表
    ReportTemplateEdit.jsx 模板编辑（组件拖拽）
    shared.jsx            枚举、色彩、DistributionBar 等

pmhub-modules/pmhub-project（/project/test/*）
  controller: TestOverviewController, TestLibraryController, TestCasePropertyController,
              TestCaseController, TestPlanController, TestReportController, TestReportTemplateController
  service:    TestLibraryServiceImpl, TestCasePropertyServiceImpl, TestCaseServiceImpl,
              TestPlanServiceImpl, TestExecutionServiceImpl, TestReportServiceImpl,
              TestReportTemplateServiceImpl, TestWorkItemLinkServiceImpl,
              TestAccessGuard（用例库级判权） + 复用 ProjectAccessGuard（计划/报告项目级判权）
  async:      CaseImportAsyncExecutor, CaseExportAsyncExecutor, PlanCaseExportAsyncExecutor,
              ReportExportAsyncExecutor（复用 AsyncTaskService 任务表与进度查询）

数据库 pmhub-project：tc_*（见第 4 节）
外部依赖：pmhub_project_task（工作项/缺陷）、pmhub_project（项目）、sys_user/sys_role（成员/角色）
```

---

## 2. 菜单与路由

```
左侧菜单
测试管理
 ├─ 概览        /test/overview
 ├─ 用例        /test/cases
 │                /test/cases/:libId
 │                /test/cases/:libId/settings/:tab（info | property | propertyConfig | permission | recycle | delete）
 ├─ 计划        /test/plans
 │                /test/plans/:id
 │                /test/plans/:id/settings/:tab（info | exec | permission | more）
 │                /test/plans/:id/execute/:planCaseId
 └─ 测试        /test/reports
                  /test/reports/templates
                  /test/reports/templates/:id/edit
                  /test/reports/:id
```

---

## 3. 前端页面设计

> 线框图用文本示意布局与区块，不追求像素；颜色、字号沿用 PMHub 现有设计系统（`text-ink-*`、`brand-500`、`Tag`、`DataTable`、`PageHeader` 等现有组件）。

### 3.1 概览 `/test/overview`（新增）

```
测试管理 / 概览
┌───────────────────────────────────────────────┬───────────────────────────────────────────────┐
│ 测试计划         [我负责的] [未完成的]            │ 用例库                         [+ 新建用例库]    │
│ [+ 新建测试计划]                                 │                                               │
│ ┌────────────┬────────┬───────┬───────┬────────┐│ ┌────────────────────┬───────┬────────────┐ │
│ │ 计划名称    │ 负责人  │ 状态  │ 通过率 │ 已测用例││ │ 用例库名称 ★        │ 用例数 │ 更新时间   │ │
│ ├────────────┼────────┼───────┼───────┼────────┤│ ├────────────────────┼───────┼────────────┤ │
│ │ 登录回归    │ 周滔、  │ 进行中│ 85.0% │ 17/20  ││ │ ★ 核心回归用例库    │  128  │ 12-18      │ │
│ │ 冒烟测试    │ 李雷    │ 未开始│  0.0% │  0/12  ││ │ ☆ 问答检索用例库    │   36  │ 12-17      │ │
│ └────────────┴────────┴───────┴───────┴────────┘│ └────────────────────┴───────┴────────────┘ │
│ 空态：暂无测试计划 → 点右上角新建                  │ 点名称进入用例库详情；点 ★ 收藏（仅自己）       │
└───────────────────────────────────────────────┴───────────────────────────────────────────────┘
```

- **测试计划卡片**：页签「我负责的 / 未完成的」；列：计划名称（可点进计划详情）、负责人（多人顿号/标签）、状态徽标、通过率、已测用例 `x/y`；按顶栏当前选中项目过滤。
- **用例库卡片**：团队共享用例库（不按项目过滤）；列：名称（带星标）、用例数量、更新时间；点名称进 `/test/cases/:libId`。
- 弹窗：`新建测试计划`（同 3.3 列表页弹窗）、`新建用例库`（同 3.2 列表页弹窗）。

### 3.2 用例 `/test/cases`（用例库列表）

```
测试管理 / 用例                                     [搜索用例库________]  [+ 新建用例库]
┌───────────────────────────────────────────────────────────────────────────────────────┐
│ 用例库名称                          │ 用例数量 │ 更新时间        │ 操作                   │
├───────────────────────────────────────────────────────────────────────────────────────┤
│ ★ 核心回归用例库                    │   128    │ 2026-12-18 10:20│ 设置                   │
│ ☆ 问答检索用例库                    │    36    │ 2026-12-17 16:05│ 设置                   │
└───────────────────────────────────────────────────────────────────────────────────────┘
```

- 点击名称 → 用例库详情；★ 点击切换收藏；「设置」→ 用例库设置（信息页签）。
- **新建用例库弹窗**：

```
┌──────────── 新建用例库 ────────────┐
│ 用例库名称*  [________________ ] 0/32 │
│ 用例属性配置* [ 默认配置 ▾        ]  │
│                  [取消]  [确定]      │
└────────────────────────────────────┘
```

- 权限：登录可看列表；无创建权限时不显示「新建用例库」。

### 3.3 用例库详情 `/test/cases/:libId`

```
测试管理 / 用例 /  [ 用例库：核心回归用例库 ▾ ]      [ 用例 ] [ 用例库设置 ]
┌───────────────┬───────────────────────────────────────────────────────────────────────────────┐
│ 功能模块    ＋ │ 所有用例                                    [导入用例▾] [导出用例▾] [+ 新建用例]     │
│ ▾ 所有用例(128)│ ┌──────────────────────────────────────────────────────────┬──────────────────┐ │
│ │ ├ 登录 (12)  │ │ [关联测试计划][移动][复制][删除]   布局:详情▾ 显示:子模块▾ 排序:优先级▾ 筛选🔍 │ │
│ │ ├ 权限 (20)  │ │ ☐  编号   用例名称                    优先级 │ T1  ⧉ ⟳ ＋  ◀ 1/1 ▶            │ │
│ │ └ 报表 (15)  │ │ ☐  T1    管理员账号密码登录            P0    │ 管理员账号密码登录              │ │
│  无所属模块 (5)│ │ ☐  T2    密码错误提示与锁定            P1    │ 维护人：周滔   优先级：P0      │ │
│               │ │ ☐  T3    登录失败 5 次锁定              P1    │ ──────────────────────────── │ │
│               │ │ 共 128 条，已选择 0 条                              │ 前置条件：已存在 admin 账号     │ │
│               │ │                                                    │ ──────────────────────────── │ │
│               │ │                                                    │ 操作步骤         [+ 新建步骤]  │ │
│               │ │                                                    │ ┌──┬────────┬──────┬───┐ │ │
│               │ │                                                    │ │# │步骤描述│预期结果│⠿ ✕│ │ │
│               │ │                                                    │ └──┴────────┴──────┴───┘ │ │
│               │ │                                                    │ 备注（富文本）                │ │
│               │ │                                                    │ ──────────────────────────── │ │
│               │ │                                                    │ 属性：所属模块 · 用例类型 ·    │ │
│               │ │                                                    │ 创建时间 · 更新时间           │ │
│               │ │                                                    │ ──────────────────────────── │ │
│               │ │                                                    │ 关联工作项 (2) │ 关联缺陷 (1)  │ │
│               │ │                                                    │ PM-12 需求 进行中              │ │
│               │ │                                                    │ PM-18 缺陷 未开始 优先级：较高  │ │
└───────────────┴──────────────────────────────────────────────────────────┴──────────────────┘
```

- **顶部**：用例库下拉切换（也可从列表进入）；页签「用例 / 用例库设置」。
- **左栏功能模块树**：所有用例(n)、无所属模块(n)；节点 hover 出现 `＋`（新建子模块）、`⋯`（重命名/删除）；标题旁 `＋` 新建一级模块、排序图标；拖拽或上移/下移调整排序；最多 12 层；有子模块或子用例的模块不允许删除。
- **主区工具栏**：
  - `导入用例 ▾`：导入表格文件（.xlsx，复用异步框架，弹进度/结果）
  - `导出用例 ▾`：导出选中用例 / 导出全部用例（复用异步框架）
  - `+ 新建用例`
  - 批量按钮：`关联测试计划`（弹选择计划，需选项目→计划）、`移动`（选目标模块）、`复制`（选目标模块/库）、`删除`（二次确认）
  - 右侧：布局（详情 / 表格，本地记忆）、显示（显示子模块用例）、排序（优先级）、筛选（优先级 / 用例类型 / 维护人）、搜索（编号/名称）
  - 计数条 `共 N 条用例，已选择 M 条用例。`
- **右侧详情面板**（点列表行选中后展示，布局切到「表格」时改为弹窗查看）：
  - 头部：用例编号（如 `T1`，实际沿用 `TC-001` 库内编号）+ 图标：复制、刷新、新建、上一条 / 下一条（`1/128`）
  - 标题、维护人、优先级、前置条件、操作步骤表、备注（富文本）、属性、关联工作项/缺陷（只读标签，hover 可看类型/状态/优先级）
- **新建 / 编辑用例弹窗**：

```
┌──────────────────────────── 新建用例 ──────────────────────────────────────┐
│ 用例名称* [ 管理员账号密码登录                              ]   属性                     │
│ 维护人*   [ 周滔 ▾ ]                                              所属用例库* [ 核心回归用例库 ▾ ] │
│ 优先级*   [ P0 ▾ ]   用例类型* [ 功能 ▾ ]                          所属模块*   [ 登录与权限 ▾ ]   │
│ 前置条件  [ ______________________________________________ ]      关联工作项  [ + 选择 ] (2)     │
│ 操作步骤                                         [+ 新建操作步骤]  关联缺陷    [ + 选择 ] (1)     │
│ ┌────┬────────────────────────┬────────────────────────┬──────┐                           │
│ │ 1  │ 打开登录页              │ 页面正常加载            │ ⠿ ✕ │  ← 拖拽排序、删除             │
│ │ 2  │ 输入账号密码点击登录     │ 进入工作台              │ ⠿ ✕ │                           │
│ └────┴────────────────────────┴────────────────────────┴──────┘                           │
│ 备注（富文本）：[ 正文 ▾  B  I  U  🔗  •  1.  🖼 ]   [________________________]            │
│ 关联工作项 (2)：需求 PM-12、缺陷 PM-18                                              [展开]  │
│                                            [ ] 继续创建下一个     [取消]  [确定]             │
└────────────────────────────────────────────────────────────────────────────┘
```

- **关联工作项 / 关联缺陷选择器弹窗**（数据源 = 项目管理工作项）：

```
┌──────────── 选择工作项 ──────────────────────────────────────────────┐
│ 项目：[ PMHub ▾ ]   类型：[ 全部 ▾ ]   [搜索编号/名称________]          │
│ ┌───────────────────────────────────────────────────────────────┐  │
│ │ ☑ PM-12  登录需求              [需求]  进行中  优先级：普通       │  │
│ │ ☐ PM-15  权限模块任务           [任务]  未开始  优先级：较低       │  │
│ │ ☑ PM-18  登录接口 500          [缺陷]  未开始  优先级：较高       │  │
│ └───────────────────────────────────────────────────────────────┘  │
│                                                [取消]  [确定(2)]      │
└────────────────────────────────────────────────────────────────────┘
```

- 「关联缺陷」选择器同上，但类型固定筛选为 `BUG`；数据源复用项目管理工作项列表接口。

### 3.4 用例库设置 `/test/cases/:libId/settings/:tab`

```
[ 用例库信息 ] [ 用例属性 ] [ 属性配置 ] [ 权限配置 ] [ 回收站 ] [ 删除用例库 ]
```

```
① 用例库信息
   用例库名称*    [ 核心回归用例库                ]
   用例属性配置*  [ 默认配置 ▾ ]
                                          [更新信息]

② 用例属性（收编自 ONES 配置中心；系统属性不可删、可编辑选项/必填）
                                            [+ 新建属性]
   ┌────────────────┬──────────┬────────────────┬────────┬────────┐
   │ 属性名称        │ 属性类型  │ 使用到的配置    │ 是否必填│ 操作    │
   │ 用例名称        │ 单行文本  │ 默认配置        │ 是     │ 编辑    │
   │ 优先级          │ 单选菜单  │ 默认配置        │ 是     │ 编辑    │
   │ 用例类型        │ 单选菜单  │ 默认配置        │ 是     │ 编辑    │
   │ 维护人          │ 单选成员  │ 默认配置        │ 是     │ 编辑    │
   │ 自定义：模块标签 │ 多选菜单  │ 默认配置        │ 否     │ 编辑 删除│
   └────────────────┴──────────┴────────────────┴────────┴────────┘

③ 属性配置
   [+ 新建属性配置]
   ┌────────────┬──────────────────┬──────────┬──────────────┐
   │ 配置名称    │ 使用到的用例库     │ 属性数量 │ 操作          │
   │ 默认配置    │ 核心回归用例库     │ 11       │ 编辑 复制     │
   │ 精简配置    │ —                │ 6        │ 编辑 复制 删除│
   └────────────┴──────────────────┴──────────┴──────────────┘

④ 权限配置（5 块：查看用例库 / 创建用例 / 编辑用例 / 删除用例 / 管理功能模块）
   ┌────────────────────────────────────────────────────────────────┐
   │ 查看用例库  允许成员查看用例库中的功能模块和用例信息                │
   │ 已授权：[ 角色：测试管理员 × ] [ 成员：周滔 × ]  [搜索成员/角色][+添加]│
   └────────────────────────────────────────────────────────────────┘

⑤ 回收站
   [放回原处][彻底删除] [搜索 ID、用例名称、所属模块、删除人____]        [清空回收站]
   ┌──────┬──────────────┬──────────┬────────┬──────────────────┐
   │ ID   │ 用例名称      │ 所属模块  │ 删除人 │ 删除时间           │
   │ TC-9 │ 登录失败提示  │ 登录     │ 周滔   │ 2026-12-18 10:00  │
   └──────┴──────────────┴──────────┴────────┴──────────────────┘

⑥ 删除用例库
   红色危险区：说明「删除后用例库内模块、用例与回收站记录一并删除；已加入测试计划的用例快照、已生成的报告不受影响」
   [删除用例库] → 二次确认弹窗
```

- 属性详情弹窗（新建/编辑属性）：属性名称、属性类型（单行文本/多行文本/富文本/单选成员/单选菜单/多选菜单/时间/数字）、选项管理（单选/多选菜单：可增删改排序）、是否必填、启用开关。
- 属性配置弹窗：配置名称 + 勾选属性（系统属性固定包含）+ 说明「配置变化会在已应用配置的用例库立即生效」。

### 3.5 计划 `/test/plans`

```
测试管理 / 计划    [全部] [未开始] [进行中] [已完成]                          [+ 新建测试计划]
┌────────────────────────────────────────────────────────────────────────────────────────────┐
│ 计划名称     │ 负责人     │ 状态   │ 通过率 │ 已测用例 │ 结果分布       │ 测试阶段 │ 关联项目 │ 操作 │
│ 登录回归     │ 周滔、李雷 │ 进行中 │ 85.0%  │ 17/20   │ [███▇▅▃▁] 20 │ 系统测试 │ PMHub   │ 执行 │
│ 冒烟测试     │ 周滔      │ 未开始 │  0.0%  │ 0/12    │ 暂无用例       │ 冒烟测试 │ PMHub   │ 执行 │
└────────────────────────────────────────────────────────────────────────────────────────────┘
排序：[状态▾]   分组：[无▾]   筛选：[状态/阶段/负责人]    [搜索计划名称________]
```

- 行点击进入计划详情；操作列：执行（进详情）、删除（二次确认，说明「删除计划内执行记录，不影响用例库与已生成报告」）。
- **新建 / 编辑计划弹窗**：

```
┌──────────── 新建测试计划 ────────────────────────┐
│ 测试计划名称* [_____________________________]      │
│ 测试计划负责人* [ 选择成员（多选）：周滔 × 李雷 × ]  │
│ 测试阶段*      [ 系统测试 ▾ ]                      │
│ 关联项目*      [ PMHub ▾ ]                        │
│ 备注           [_____________________________]      │
│ 查看和编辑权限：默认 [角色：测试管理员][计划负责人][项目成员]  │
│                 [搜索成员/角色/部门 +添加]           │
│                            [取消]  [确定]          │
└───────────────────────────────────────────────────┘
```

### 3.6 计划详情 `/test/plans/:id`（用例）

```
测试管理 / 计划 / [ 测试计划：登录回归 ▾ ]    [ 用例 ] [ 测试计划设置 ]
┌───────────────────────────────────────────────────────────────────────────────────────────────┐
│ 状态：[ 进行中 ▾ ]                          [导出用例▾] [查看测试报告(2)▾] [+ 添加关联用例]          │
├───────────────┬───────────────────────────────────────────────────────────────────────────────┤
│ 功能模块       │ 所有用例                                          通过 85.0%   已测 17/20 ████████░░ │
│ 所有用例 (20)  │ [更改执行人][更改执行结果][更多▾]          显示:子模块▾ 排序:优先级▾ 筛选🔍   │
│ 来自所有用例库  │ ┌───────────────────────────────────────────────────────────────────────────┐ │
│  ├ 登录 (6)    │ │ ☑ │编号│ 用例名称       │维护人│优先级│类型│ 执行人 │ 执行结果  │ 最后执行时间     │ │
│  └ 权限 (8)    │ │ ☑ │T1 │ 管理员账号密码登录│周滔 │ P0  │功能│ 周滔  │ [●通过]  │ 2026-12-18 11:03│ │
│                │ │ ☐ │T2 │ 密码错误提示     │周滔 │ P1  │功能│ 周滔  │ [未执行]  │ —               │ │
│                │ └───────────────────────────────────────────────────────────────────────────┘ │
└───────────────┴───────────────────────────────────────────────────────────────────────────────┘
```

- 顶部：状态切换（未开始/进行中/已完成）、导出用例（选中/全部，复用异步导出）、查看测试报告(N)（下拉列出已关联报告 + 「新建测试报告」）、添加关联用例。
- 左树：按用例库分组的模块树（来自所有共享用例库；勾选库/模块筛选右侧用例）。
- 汇总行：通过率 = 通过 / 已执行（沿用现有口径）；进度条按 `已测/总数`。
- 批量：「更改执行人」（选成员）、「更改执行结果」（选结果，等同批量设置，不写备注）、「更多 ▾」（关联其他测试计划 / 移出计划）；未勾选禁用。
- 行点击：点「执行结果」徽标或行进入执行页 `/test/plans/:id/execute/:planCaseId`。
- **添加关联用例弹窗**：

```
┌──────────── 添加关联用例 ─────────────────────────────────────────────┐
│ [搜索模块______]        可选用例（已选 2 条）  [筛选] [搜索用例______]   │
│ ▾ 核心回归用例库 (128)  ┌────────────────────────────────────────────┐ │
│   ├ 登录 (12)           │ ☑ TC-001 管理员账号密码登录      P0 功能      │ │
│   └ 权限 (20)           │ ☐ TC-002 密码错误提示与锁定      P1 功能      │ │
│ ▸ 问答检索用例库 (36)   │ ☑ Q-007  检索接口超时重试        P1 接口      │ │
│                        └────────────────────────────────────────────┘ │
│                                                       [取消] [确定(2)] │
└───────────────────────────────────────────────────────────────────────┘
```

- 确定后弹结果：「批量操作已完成！成功处理 N 条，失败 0 条」，已存在计划内的用例自动跳过并计数。

### 3.7 用例执行页 `/test/plans/:id/execute/:planCaseId`

```
测试管理 / 计划 / 登录回归 / 执行
┌────────────────────────────────────────────────────────────────────────────────────────────────┐
│ ◀ 返回   所在测试计划：登录回归          没有上一条用例  ◀ 1 / 20 ▶        [保存] [保存并下一条]      │
├───────────────────────────────────────────────────────────────────────┬─────────────────────────┤
│ TC-001 管理员账号密码登录                                     [编辑用例]│ 执行结果                  │
│ 优先级 P0 · 功能 · 创建 12-01 · 更新 12-18 · 核心回归用例库 · 登录与权限  │ [通过] [失败] [阻塞] [跳过] │
│ ───────────────────────────────────────────────────────────────────── │   最后执行时间：          │
│ [ 用例执行 ] [ 执行结果关联工作项(1) ] [ 用例关联工作项(2) ]                │   2026-12-18 11:03:43    │
│ ───────────────────────────────────────────────────────────────────── │ ─────────────────────── │
│ 前置条件：已存在 admin/123456 账号                                      │ 执行结果备注（*必填）      │
│ ───────────────────────────────────────────────────────────────────── │ ┌─────────────────────┐ │
│ 按步骤执行 (2)                                                          │ │ 添加执行结果备注…     │ │
│ ┌──┬──────────────────┬──────────────┬──────────────┬────────────┐   │ │                     │ │
│ │# │ 步骤描述           │ 预期结果      │ 实际结果（*）  │ 步骤结果     │   │ └─────────────────────┘ │
│ │1 │ 打开登录页         │ 页面正常加载   │ [页面正常__]   │ [通过 ▾]     │   │                         │
│ │2 │ 输入账号密码点击登录│ 进入工作台     │ [进入工作台_]  │ [通过 ▾]     │   │ 关联缺陷 / 工作项         │
│ └──┴──────────────────┴──────────────┴──────────────┴────────────┘   │ [+ 关联已有] [+ 提缺陷]   │
│ 备注：…                                                                │ PM-18 登录接口 500 缺陷   │
│                                                                       │      未开始 · 优先级较高   │
└───────────────────────────────────────────────────────────────────────┴─────────────────────────┘
```

- 顶栏：返回计划详情；上一条 / 下一条（跨用例切换，未保存修改提示确认）；`保存` 留在当前页并刷新「最后执行时间」；`保存并下一条` 保存后跳到下一条用例。
- 左侧页签：
  - **用例执行**：前置条件、按步骤执行表（步骤来自加入计划时的快照）、备注（只读）
  - **执行结果关联工作项**：本次执行结果关联的工作项/缺陷（支持解除关联）；「+ 关联已有」走工作项选择器（项目=计划关联项目）；「+ 提缺陷」弹窗见下
  - **用例关联工作项**：只读，来自用例本身的关联工作项（`tc_work_item_link` biz_type=CASE）
- 右侧执行面板：执行结果胶囊（通过/失败/阻塞/跳过）；最后执行时间；执行结果备注（按执行配置矩阵显隐 `*必填` 与校验）；关联缺陷计数与列表（失败时按配置校验「至少关联 1 个缺陷」）；无「附件」。
- **提缺陷弹窗**：标题\*、优先级（默认普通，选项同工作项：最高/较高/普通/较低/最低）、处理人（项目成员，可空）、描述；确定后调用后端在计划关联项目创建 `workItemType=BUG` 的工作项并关联到当前执行结果，返回编号（如 `PM-23`）。
- 保存校验（按合并后的执行配置，见 5.3）：未选执行结果不能保存；矩阵必填项为空给出具体提示（如「失败时请填写执行结果备注」「失败时请至少关联一个缺陷」）。

### 3.8 计划设置 `/test/plans/:id/settings/:tab`

```
[ 测试计划信息 ] [ 执行配置 ] [ 权限配置 ] [ 更多 ]

① 测试计划信息
   测试计划名称* [ 登录回归 ]   测试计划负责人* [ 周滔 × 李雷 × ]
   测试阶段*     [ 系统测试 ▾ ]  关联项目 [ PMHub ▾ ]
   备注 [__________________]                               [更新信息]

② 执行配置
   说明：设置执行时需要提交的表单属性；勾选不同执行结果需要的必填项。
   ┌────────────────────┬──────┬──────┬──────┬──────┐
   │ 属性                │ 通过 │ 失败 │ 阻塞 │ 跳过 │
   ├────────────────────┼──────┼──────┼──────┼──────┤
   │ 步骤实际结果         │ ☐   │ ☑必填│ ☐   │ ☐   │
   │ 执行结果备注         │ ☐   │ ☑必填│ ☑必填│ ☐   │
   │ 至少关联 1 个缺陷    │ ☐   │ ☑必填│ ☐   │ ☐   │
   └────────────────────┴──────┴──────┴──────┴──────┘
   [ ] 同时更新为项目默认执行配置                         [更新信息]

③ 权限配置
   查看和编辑：允许成员查看和编辑测试计划
   已授权：[ 角色：测试管理员 × ][ 计划负责人 × ][ 项目成员 × ]  [搜索成员/角色/部门 +添加]

④ 更多
   危险区：删除测试计划（计划内执行记录一并删除，不影响用例库与已生成报告） → 二次确认
```

### 3.9 测试（报告）`/test/reports`

```
测试管理 / 测试                                                  [搜索报告名称____] [报告模板] [+ 新建测试报告]
┌──────────────────────────────────────────────────────────────────────────────────────────────┐
│ 报告名称            │ 创建人 │ 关联项目 │ 关联测试计划       │ 测试人员 │ 创建时间        │ 操作 │
│ 12 月回归测试报告    │ 周滔   │ PMHub   │ 登录回归、冒烟测试  │ 周滔    │ 2026-12-18 11:10│ 删除 │
└──────────────────────────────────────────────────────────────────────────────────────────────┘
                                                       排序方式：[创建时间 ▾]
```

- 「报告模板」入口 → 模板列表（3.11）；行点击进入报告详情（3.10）。

**新建测试报告（两步向导弹窗，收集自 ONES）**：

```
┌──── 新建测试报告 ── ① 输入名称和选择模板 ─────────────────────────────────────┐
│ 测试报告名称* [ 12 月回归测试报告                                ]              │
│ 选择模板*                                                                      │
│ ┌──────────────────┐   ┌──────────────────┐   ┌──────────────────┐            │
│ │ ● 默认模板        │   │ ○ 精简模板        │   │ ＋ 去管理报告模板  │            │
│ │ 概览·分布·缺陷列表 │   │ 概览·结果分布     │   │                  │            │
│ └──────────────────┘   └──────────────────┘   └──────────────────┘            │
│                                                           [取消]  [下一步]      │
└────────────────────────────────────────────────────────────────────────────────┘
┌──── 新建测试报告 ── ② 选择关联测试计划 ───────────────────────────────────────┐
│ 选择关联的项目 [ PMHub ▾ ]        测试计划列表（已选 2 条） [搜索计划________]     │
│ ┌──────────────────────┐  ┌───────────────────────────────────────────────┐   │
│ │ ▾ PMHub              │  │ ☑ 登录回归  负责人：周滔  进行中  系统测试      │   │
│ │   ├ 登录回归          │  │ ☑ 冒烟测试  负责人：周滔  未开始  冒烟测试      │   │
│ │   ├ 冒烟测试          │  │ ☐ 12 月迭代 负责人：李雷  已完成  回归测试      │   │
│ │   └ 12 月迭代         │  └───────────────────────────────────────────────┘   │
│ └──────────────────────┘                                                       │
│                                                       [上一步]  [完成]         │
└────────────────────────────────────────────────────────────────────────────────┘
```

- 第一步：名称必填；模板卡片单选（默认选中「默认模板」）；「管理报告模板」跳模板列表。
- 第二步：项目下拉切换（列表展示该项目下所有未删除计划，表格列：多选、计划名称、负责人、当前状态、测试阶段）；也可附带上「测试人员、起止日期、总结」（可选，生成后在详情页仍可改）。

### 3.10 报告详情 `/test/reports/:id`

```
测试管理 / 测试 / 12 月回归测试报告
┌────────────────────────────────────────────────────────────────────────────────────────────────┐
│ ◀   报告名称：[ 12 月回归测试报告        ]                      [编辑组件]  [导出文档]              │
├────────────────────────────────────────────────────────────────────────────────────────────────┤
│ ┌─ 概览 ─────────────────────────────────────────────────────────────────────────────────────┐ │
│ │ 测试人员：周滔    开始/结束：2026-12-01 ~ 2026-12-18    关联项目：PMHub                         │ │
│ │ 执行情况                                                                                     │ │
│ │ ┌────────────┬───────┬────────┬───────────────────────────────────┬───────┬────────────────┐ │ │
│ │ │ 关联测试计划│ 通过率 │已测用例│ 测试用例结果分布                    │ 缺陷数 │ 缺陷优先级分布   │ │ │
│ │ │ 登录回归    │ 85.0% │ 17/20  │ 通过17 失败2 阻塞1 跳过0 未执行0     │  3    │ 最高1 较高1 普通1│ │ │
│ │ │ 冒烟测试    │ 0.0%  │ 0/12   │ 通过0 失败0 阻塞0 跳过0 未执行12     │  0    │ —              │ │ │
│ │ └────────────┴───────┴────────┴───────────────────────────────────┴───────┴────────────────┘ │ │
│ │ 总结（富文本，可编辑后点「保存总结」）：定期回归结论……                                             │ │
│ └──────────────────────────────────────────────────────────────────────────────────────────┘ │
│ ┌─ 测试用例结果分布 ──────────┐   ┌─ 测试用例所属模块分布 ────────┐                              │
│ │        ◔ 环形图              │   │        ◔ 环形图               │                              │
│ │  总共统计 32 条数据           │   │  总共统计 32 条数据            │                              │
│ └─────────────────────────────┘   └──────────────────────────────┘                              │
│ ┌─ 缺陷优先级分布 ────────────┐   ┌─ 关联缺陷列表（共 3 个） ─────────────────────────────────┐  │
│ │        ◔ 环形图              │   │ PM-18 登录接口 500      较高   未开始   登录回归  缺陷       │  │
│ │  总共统计 3 条数据            │   │ PM-21 报表导出失败      最高   已完成   登录回归  缺陷       │  │
│ └─────────────────────────────┘   └──────────────────────────────────────────────────────────┘  │
└────────────────────────────────────────────────────────────────────────────────────────────────┘
```

- 顶部：名称输入框失焦/回车即 `POST report/rename`；「编辑组件」跳该模板的模板编辑页 `/test/reports/templates/:templateId/edit`；「导出文档」调异步导出（Word `.docx`），完成后下载。
- 组件按模板 `components` 顺序渲染；组件类型：`OVERVIEW`（概览）、`CASE_RESULT_DIST`（测试用例结果分布）、`CASE_MODULE_DIST`（测试用例所属模块分布）、`DEFECT_PRIORITY_DIST`（缺陷优先级分布）、`DEFECT_LIST`（关联缺陷列表）、`RICH_TEXT`（自定义富文本，如「总结」）。
- 所有数字每次打开实时计算（不存快照）；数据为空显示「暂无数据 / 暂无缺陷列表」。
- 关联缺陷行可点跳到项目工作项（只读展示编号、名称、优先级、状态、计划名称、类型）。

### 3.11 报告模板列表 & 编辑

```
测试管理 / 测试 / 报告模板                                         [+ 新建模板]
┌──────────────────────────────────────────────────────────────────────────────┐
│ 模板名称            │ 默认 │ 组件数 │ 更新时间        │ 操作                     │
│ 默认模板（内置）     │ 是   │  6     │ —              │ 复制 编辑                │
│ 精简模板            │ 否   │  2     │ 2026-12-18 10:00│ 编辑 删除                │
└──────────────────────────────────────────────────────────────────────────────┘
```

```
编辑模板页  /test/reports/templates/:id/edit
┌────────────────────────────────────────────────────────────────────────────────────────────────┐
│ 报告名称(模板名称)：[ 默认模板      ]                                             [取消] [保存]    │
├──────────────────┬─────────────────────────────────────────────────────────────────────────────┤
│ 组件库            │ 画布（拖拽排序）                                                              │
│ 提示：可将组件拖到 │ ┌────────────────────────────────────────────────────────────────────────┐ │
│ 右侧展示，自定义   │ │ ⠿ 概览                                                [▾ 折叠]        │ │
│ 组件可设定标题和   │ ├────────────────────────────────────────────────────────────────────────┤ │
│ 内容              │ │ ⠿ 测试用例结果分布                                     [▾]           │ │
│ 系统组件           │ ├────────────────────────────────────────────────────────────────────────┤ │
│  · 概览           │ │ ⠿ 测试用例所属模块分布                                  [▾]           │ │
│  · 测试用例结果分布│ ├────────────────────────────────────────────────────────────────────────┤ │
│  · 测试用例所属模块│ │ ⠿ 缺陷优先级分布                                       [▾]           │ │
│  · 缺陷优先级分布  │ ├────────────────────────────────────────────────────────────────────────┤ │
│  · 关联缺陷列表    │ │ ⠿ 关联缺陷列表                                          [▾]           │ │
│ 自定义组件         │ ├────────────────────────────────────────────────────────────────────────┤ │
│  · 富文本模板      │ │ ⠿ 总结（富文本模板）                                    [▾]           │ │
│                   │ │   标题：[ 总结 ]    [ 正文 ▾ B I U 🔗 • 1. 🖼 ]  定期回归结论……          │ │
│                   │ └────────────────────────────────────────────────────────────────────────┘ │
└──────────────────┴─────────────────────────────────────────────────────────────────────────────┘
```

- 组件库：5 个系统组件（对齐 ONES 去掉「缺陷属性分布图表」）+ 1 个自定义「富文本模板」；支持重复拖入或多个富文本组件。
- 模板删除：被报告引用时给出提示，仍允许删除（报告详情回退到内置默认模板渲染）。

---

## 4. 数据库设计（pmhub-project 库）

### 4.1 表清单

| 表 | 状态 | 说明 |
| --- | --- | --- |
| `tc_library` | 新增 | 团队级用例库 |
| `tc_library_favorite` | 新增 | 用例库星标收藏（按用户） |
| `tc_library_permission` | 新增 | 用例库 5 项权限授权 |
| `tc_case_property` | 新增 | 用例属性定义（系统 + 自定义） |
| `tc_case_property_config` | 新增 | 用例属性配置（复用模板） |
| `tc_case_property_value` | 新增 | 自定义属性值 |
| `tc_module` | 改造 | 加 `library_id`，去 `project_id`，启用 `parent_id` |
| `tc_case` | 改造 | 加 `library_id`、`deleted_by`、`deleted_time`；`remark` 改 `text`；去 `project_id` |
| `tc_case_step` | 不变 | 步骤（步骤描述、预期结果） |
| `tc_plan` | 改造 | 加 `owner_ids`/`owner_names`（负责人多选）；`project_id` 语义为「关联项目」 |
| `tc_plan_config` | 新增 | 执行配置（项目默认 / 计划级） |
| `tc_plan_permission` | 新增 | 计划查看和编辑权限追加授权 |
| `tc_plan_property` | 新增 | 计划属性定义（`prop_key='stage'` 系统行存测试阶段选项，其余为自定义属性：SELECT/TEXT/NUMBER、必填、启用、排序） |
| `tc_plan_property_value` | 新增 | 计划级自定义属性值（`plan_id + property_id` 唯一，保存时先删后插） |
| `tc_plan_case` | 改造 | 加 `result_remark`、`executed_by_id`、`executed_by_name`；`steps_json` 扩展步骤级 actual/result |
| `tc_work_item_link` | 新增 | 用例/执行结果 ↔ 项目工作项（含缺陷） |
| `tc_report` | 改造 | 加 `template_id`；`snapshot_json` 停止使用（后续清理脚本删除） |
| `tc_report_plan` | 不变 | 报告 ↔ 计划 |
| `tc_report_template` | 新增 | 报告模板（组件 JSON） |

> 说明：`tc_plan_case` 仍存「加入计划时的用例快照」（标题/优先级/类型/模块/步骤），这是为了执行记录稳定，与「报告不留痕」不冲突；报告按关联计划与 `tc_plan_case`、`tc_work_item_link`、`pmhub_project_task` 实时计算。

### 4.2 新增表关键字段

**tc_library**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | varchar(64) PK | UUID |
| name | varchar(120) NOT NULL | 用例库名称，团队内唯一（未删除） |
| property_config_id | varchar(64) NOT NULL | 用例属性配置 ID |
| deleted | tinyint(1) DEFAULT 0 | 软删 |
| created_by / created_time / updated_by / updated_time | | 审计 |

索引：`uk_name(name, deleted)`（业务层校验重名即可，可只建普通索引）。

**tc_library_favorite**：`id, library_id, user_id bigint, created_time`；`uk(library_id, user_id)`。

**tc_library_permission**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | varchar(64) PK | |
| library_id | varchar(64) | 用例库 |
| perm_code | varchar(32) | `VIEW` 查看用例库 / `CREATE` 创建用例 / `EDIT` 编辑用例 / `DELETE` 删除用例 / `MANAGE_MODULE` 管理功能模块 |
| subject_type | varchar(16) | `ROLE` 角色（`role_key`）/ `USER` 成员（`user_id`） |
| subject_id | varchar(64) | 角色 key 或用户 ID |
| subject_name | varchar(64) | 展示名快照 |
| created_by / created_time | | |

索引：`idx_library(perm_code, library_id)`、`idx_subject(subject_type, subject_id)`。

**tc_case_property**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | varchar(64) PK | |
| prop_key | varchar(64) | 唯一键；系统属性固定：`name` `priority` `caseType` `maintainer` `precondition` `remark` `caseNo` `library` `module` `createdTime` `updatedTime`；自定义：`c_xxx` |
| name | varchar(64) | 展示名 |
| prop_type | varchar(16) | `TEXT` / `LONGTEXT` / `RICHTEXT` / `USER` / `SELECT` / `MULTI_SELECT` / `DATETIME` / `NUMBER` / `SYSTEM` |
| options_json | text | 单选/多选菜单的选项 `[{value,label,color?}]`（优先级/用例类型也存这里，可编辑） |
| system_flag | tinyint(1) | 1 系统属性（不可删）/ 0 自定义 |
| required | tinyint(1) | 是否必填 |
| sort_no | int | 排序 |
| enabled | tinyint(1) | 启用 |
| deleted | tinyint(1) | 软删（仅自定义属性可删） |
| created_by / created_time / updated_by / updated_time | | |

**tc_case_property_config**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | varchar(64) PK | |
| name | varchar(64) | 配置名称 |
| property_ids_json | text | 包含的属性 ID 数组（顺序即展示顺序） |
| system_flag | tinyint(1) | 1 内置「默认配置」（不可删，可编辑） |
| deleted | tinyint(1) | |
| 审计字段 | | |

**tc_case_property_value**：`id, case_id, property_id, value_text text`；`idx_case(case_id)`。只有自定义属性写这张表；系统属性直接落 `tc_case` 的列。

**tc_plan_config**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | varchar(64) PK | |
| scope | varchar(16) | `PROJECT` 项目默认 / `PLAN` 计划级 |
| project_id | varchar(64) | scope=PROJECT 时必填 |
| plan_id | varchar(64) | scope=PLAN 时必填 |
| require_json | text | 必填矩阵，结构见 5.3 |
| updated_by / updated_time | | |

**tc_plan_permission**：`id, plan_id, subject_type(ROLE/USER), subject_id, subject_name, created_by, created_time`；`idx_plan(plan_id)`。权限级别固定为「查看和编辑」。

**tc_plan_property**：`id, prop_key, name, prop_type(TEXT/NUMBER/SELECT), options_json, system_flag, required, enabled, sort_no, deleted, created_by, created_time, updated_by, updated_time`；`idx_prop_key`、`idx_deleted_sort`。系统行 `prop_key='stage'` 的 `options_json` 存测试阶段选项（`[{value,label}]`，默认 UNIT/INTEGRATION/SYSTEM/RELEASE/REGRESSION 5 项）；自定义属性上限 30 个，保存配置仅管理员可操作，未提交项逻辑删除。接口：`GET/POST /project/test/plan/property/config`。

**tc_plan_property_value**：`id, plan_id, property_id, value_text, created_time, updated_time`；唯一键 `uk_plan_property(plan_id, property_id)`。`GET /plan/detail/{id}` 返回 `properties/propertyValues/stageOptions`，`POST /plan/save` 可选提交 `propertyValues`（新建时校验必填，编辑未提交时保留原值）；阶段字段保存时校验是否在配置选项内，并兼容历史已删除选项值。

**tc_work_item_link**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | varchar(64) PK | |
| biz_type | varchar(24) | `CASE`（用例关联工作项/缺陷） / `PLAN_CASE_RESULT`（执行结果关联工作项/缺陷） |
| biz_id | varchar(64) | `tc_case.id` 或 `tc_plan_case.id` |
| work_item_id | varchar(64) | `pmhub_project_task.id` |
| work_item_type | varchar(16) | 快照：`REQUIREMENT` / `TASK` / `BUG` |
| created_by / created_time | | |

索引：`uk_biz(biz_type, biz_id, work_item_id)`、`idx_work_item(work_item_id)`。

**tc_report_template**

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | varchar(64) PK | |
| name | varchar(120) | 模板名称 |
| is_default | tinyint(1) | 内置默认（不存库也兜底，可存） |
| components_json | longtext | 组件数组：`[{type,title,content,order}]`，`type` ∈ `OVERVIEW/CASE_RESULT_DIST/CASE_MODULE_DIST/DEFECT_PRIORITY_DIST/DEFECT_LIST/RICH_TEXT` |
| deleted | tinyint(1) | |
| 审计字段 | | |

### 4.3 改造表字段变更

**tc_module**（原列见 `sql/2026-11-27-test-module.sql`）
- 加：`library_id varchar(64) NOT NULL`
- 改：索引改为 `idx_library_module(library_id, parent_id, deleted, sort_no)`
- 删：`project_id`（迁移回填后 DROP）

**tc_case**
- 加：`library_id varchar(64) NOT NULL`、`deleted_by varchar(64)`、`deleted_time datetime`
- 改：`remark` 由 `varchar(2000)` 改 `text`；唯一键改为 `uk_library_no(library_id, case_no)`；索引 `idx_library_module(library_id, module_id, deleted)`
- 删：`project_id`（迁移后 DROP）

**tc_plan**
- 加：`owner_ids varchar(500)`（JSON 数组，如 `["u1","u2"]`）、`owner_names varchar(500)`（顿号分隔展示名）
- 保留：`owner_id/owner_name`（取第一个负责人，兼容旧数据与列表展示）
- `project_id` 语义改为「关联项目」，仍必填

**tc_plan_case**
- 加：`result_remark varchar(2000)`、`executed_by_id bigint`、`executed_by_name varchar(64)`
- `steps_json` 元素结构：`[{stepNo, action, expected, actual, result}]`，`result` ∈ `PASS/FAIL/BLOCKED/SKIPPED`（步骤级，可为空表示未评）

**tc_report**
- 加：`template_id varchar(64)`（为空时按默认模板渲染）
- 停用：`snapshot_json`（代码不再读写；清理脚本中 DROP）

---

## 5. 后端设计

### 5.1 包结构与职责

```
com.laigeoffer.pmhub.project
├─ controller
│   ├─ TestOverviewController        /project/test/overview
│   ├─ TestLibraryController         /project/test/library/**（含权限、收藏、属性配置列表）
│   ├─ TestCasePropertyController    /project/test/property/**、/property-config/**
│   ├─ TestCaseController            /project/test/module/**、/case/**（含批量、回收站、导入导出）
│   ├─ TestPlanController            /project/test/plan/**（计划、用例、执行、配置、权限、导出、工作项关联/提缺陷）
│   ├─ TestReportController          /project/test/report/**
│   └─ TestReportTemplateController  /project/test/report-template/**
├─ service（接口 + impl）
│   ├─ TestLibraryService / Impl
│   ├─ TestCasePropertyService / Impl
│   ├─ TestCaseService / Impl
│   ├─ TestPlanService / Impl
│   ├─ TestExecutionService / Impl       执行页：保存结果、步骤、关联工作项、提缺陷、统计重算
│   ├─ TestReportService / Impl          实时聚合
│   ├─ TestReportTemplateService / Impl
│   ├─ TestWorkItemLinkService / Impl    工作项关联的增删查（校验项目归属）
│   └─ TestAccessGuard                   用例库级权限判断 + 计划/报告项目级判断
├─ domain / domain.dto / domain.vo       实体、入参 DTO、出参 VO
├─ mapper                                MyBatis-Plus BaseMapper
└─ async
    ├─ CaseImportAsyncExecutor
    ├─ CaseExportAsyncExecutor
    ├─ PlanCaseExportAsyncExecutor
    └─ ReportExportAsyncExecutor
```

### 5.2 关键业务规则

1. **用例编号**：库内递增 `TC-001`（沿用现有规则，按 `library_id` 取最大 `case_no` +1，事务内二次校验唯一）。
2. **步骤**：保存用例时整组重写（沿用现有做法）；拖拽只改前端顺序，保存时按顺序重写 `step_no`。
3. **加入计划即快照**：`addCases` 复制标题/优先级/类型/模块名/步骤到 `tc_plan_case`；重复加入按 `(plan_id, case_id)` 跳过。跨库选择时 `case_id` 仍指向原用例（用于溯源「查看原用例」）。
4. **执行结果与统计**：保存执行后重算计划冗余列：`case_total`、`case_executed = count(result<>'NOT_EXECUTED')`、`pass_rate = PASS / case_executed * 100`（保留 2 位）；结果分布每次聚合 `tc_plan_case` 得到（与现有 `DistributionBar` 一致）。
5. **执行配置合并**：`有效配置 = 计划级(scope=PLAN) ?? 项目默认(scope=PROJECT) ?? 系统内置默认`。系统内置默认：

```json
{
  "PASS":    {"stepActual": false, "remark": false, "needDefect": false},
  "FAIL":    {"stepActual": false, "remark": true,  "needDefect": false},
  "BLOCKED": {"stepActual": false, "remark": true,  "needDefect": false},
  "SKIPPED": {"stepActual": false, "remark": false, "needDefect": false}
}
```

   - `stepActual=true`：该结果下每个步骤的 `actual` 不能为空
   - `remark=true`：该结果下 `resultRemark` 不能为空（≤2000 字）
   - `needDefect=true`：该结果下该 `plan_case` 至少关联 1 个 `work_item_type='BUG'` 的 `PLAN_CASE_RESULT` 链接
6. **提缺陷**：在计划关联项目下新建工作项：`workItemType='BUG'`、`taskName=入参.title`、`taskPriority=入参.priority`（默认 2 普通）、`status=0`、`assignTo`、`description`、`projectId=plan.projectId`、`deleted=0`。**复用 `ProjectTaskService` 内的工作项创建入口/编号生成逻辑**（分配 `seq_no` 与 `identifier=项目标识序号`），避免与项目管理工作项编号冲突；创建成功后写入 `tc_work_item_link(PLAN_CASE_RESULT, planCaseId, 新工作项 id, 'BUG')`；失败则整个事务回滚。仅允许对 `plan_case` 所属计划的 `project_id` 创建。
7. **关联工作项校验**：选择/关联时校验工作项存在、`deleted=0`；默认只允许选择计划关联项目（或当前项目）下的工作项；解除关联只删 `tc_work_item_link`，不删工作项本身。
8. **报告实时聚合**（`GET report/detail/{id}` 每次计算）：

```
输入：report.id → tc_report（template_id, project_id, summary, tester_name, start/end）
     planIds = tc_report_plan.plan_id
plans     = tc_plan（deleted=0）逐条：pass_rate / case_executed / case_total / status
distribution = SELECT result, COUNT(*) FROM tc_plan_case WHERE plan_id IN planIds GROUP BY result
moduleDist   = SELECT module_name, COUNT(*) FROM tc_plan_case WHERE plan_id IN planIds GROUP BY module_name
defectLinks  = tc_work_item_link WHERE biz_type='PLAN_CASE_RESULT'
                 AND biz_id IN (SELECT id FROM tc_plan_case WHERE plan_id IN planIds)
                 AND work_item_type='BUG'
defects      = 关联 pmhub_project_task（deleted=0）按 work_item_id 去重：
               identifier, taskName, taskPriority, status, 所属 planName
defectCount  = defects.size()
defectPriorityDist = GROUP BY taskPriority（0..4 → 最高/较高/普通/较低/最低）
overview     = 测试人员/起止时间/关联项目名/计划数/合计用例数/合计已测/合计通过率(ΣPASS/Σ已执行)
渲染组件      = template.components（template 为空取默认模板）
```

   - 工作项优先级映射：`0 最高 / 1 较高 / 2 普通 / 3 较低 / 4 最低`；状态映射：`0 未开始 / 1 进行中 / 2 已完成 / 3 已逾期`。
   - 工作项被删除（`deleted=1`）时聚合时过滤掉，报告数字随之变化（不留痕口径）。
9. **权限**：
   - 用例库：管理员（`admin`/超管）与用例库创建人拥有全部权限；其他登录用户默认拥有 `VIEW`（团队共享），`CREATE/EDIT/DELETE/MANAGE_MODULE` 由 `tc_library_permission` 授权（`ROLE` 匹配 `sys_role.role_key`，`USER` 匹配用户 ID）。新用例库创建时自动写入「用例库创建人=全权限」。
   - 计划/报告：基线沿用 `ProjectAccessGuard`（项目成员/管理员可读写）；`tc_plan_permission` 可追加非项目成员的「查看和编辑」授权。报告：项目成员/管理员可看可改，删除仅管理员/创建人。
   - 报告模板：所有登录用户可查看、使用；新建/编辑/删除仅管理员。
10. **导入导出**（复用 `AsyncTaskService` 与现有 Executor 模式）：
    - 导入模板列（xlsx，首行表头）：`模块路径 | 用例名称* | 优先级 | 用例类型 | 前置条件 | 备注 | 步骤序号 | 步骤描述 | 预期结果 | 维护人`
    - 一行=一个步骤；连续相同「模块路径+用例名称」的行归并为一条用例的多个步骤；模块路径用 `/` 分隔（如 `登录与权限/登录`），不存在则自动创建（层级校验 ≤12）；优先级默认 P2、类型默认 FUNC 并校验合法值；错误行写入错误文件（复用 `TaskImportErrorVO`），任务完成回传成功/失败数与错误文件 ID。
    - 导出列在导入列基础上加 `编号 | 关联工作项 | 关联缺陷`；支持「导出选中 / 导出全部 / 按当前筛选」。
    - 计划用例导出：`编号 | 用例名称 | 优先级 | 类型 | 执行人 | 执行结果 | 最后执行时间 | 实际结果 | 执行结果备注`。
    - 报告导出：`ReportExportAsyncExecutor` 生成 `.docx`（按模板组件顺序写标题/表格/统计段落），结果文件通过现有异步任务下载接口获取。

### 5.3 接口清单（前缀 `/project/test`）

**概览**

| 方法 | 路径 | 入参 | 出参 |
| --- | --- | --- | --- |
| GET | `/overview` | `projectId`（当前选中项目） | `myPlans[]`（我负责的）、`openPlans[]`（未完成）、`libraries[]`（共享用例库 + 用例数 + 是否收藏） |

**用例库**

| 方法 | 路径 | 入参 | 出参 |
| --- | --- | --- | --- |
| GET | `/library/list` | `keyword` | `[{id,name,caseCount,updatedTime,favorite}]` |
| GET | `/library/detail/{id}` | | 用例库信息 + `propertyConfig` |
| POST | `/library/save` | `{id?,name,propertyConfigId}` | `id` |
| POST | `/library/delete` | `id` | — |
| POST | `/library/favorite` | `{libraryId,favorite}` | — |
| GET | `/library/permission/list` | `libraryId` | `[{permCode,items:[{subjectType,subjectId,subjectName}]}]` |
| POST | `/library/permission/save` | `{libraryId,items:[{permCode,subjectType,subjectId,subjectName}]}` | — |

**用例属性 / 属性配置**

| 方法 | 路径 | 入参 | 出参 |
| --- | --- | --- | --- |
| GET | `/property/list` | — | `[{id,propKey,name,propType,options,required,systemFlag,sortNo,enabled,usedConfigNames[]}]` |
| POST | `/property/save` | `{id?,name,propType,options[],required,sortNo,enabled}` | `id` |
| POST | `/property/delete` | `id` | — |
| GET | `/property-config/list` | — | `[{id,name,propertyCount,usedLibraries[],systemFlag}]` |
| GET | `/property-config/detail/{id}` | — | 配置 + 属性列表 |
| POST | `/property-config/save` | `{id?,name,propertyIds[]}` | `id` |
| POST | `/property-config/copy` | `id` | 新 `id` |
| POST | `/property-config/delete` | `id` | — |

**模块 / 用例**

| 方法 | 路径 | 入参 | 出参 |
| --- | --- | --- | --- |
| GET | `/module/tree` | `libraryId` | 模块树（含 `caseCount`，另给 `totalCount`、`unassignedCount`） |
| POST | `/module/save` | `{id?,libraryId,parentId?,name,sortNo?}` | `id` |
| POST | `/module/delete` | `id` | — |
| POST | `/module/move` | `{id,parentId?,sortNo}` | — |
| GET | `/case/page` | `libraryId,moduleId?,includeSub,priority?,caseType?,keyword?,sort?,pageNum,pageSize` | `{rows:[{id,caseNo,title,priority,caseType,moduleId,moduleName,maintainerName,enabled,updatedTime}],total}` |
| GET | `/case/detail/{id}` | — | 用例 + 步骤 + 自定义属性 + `workItems[]` + `defects[]` |
| POST | `/case/save` | `{id?,libraryId,moduleId,title,priority,caseType,precondition,remark,maintainerId?,steps[],workItemIds[]}` | `{id,caseNo}` |
| POST | `/case/copy` | `id` | 新 `id` |
| POST | `/case/delete` | `id` | —（软删，写 `deleted_by/deleted_time`） |
| POST | `/case/toggle` | `id,enabled` | — |
| POST | `/case/batch` | `{action: MOVE|COPY|DELETE|LINK_PLAN, ids[], moduleId?, libraryId?, planId?}` | `{success,failed,skipped}` |
| GET | `/case/recycle/page` | `libraryId,keyword?,pageNum,pageSize` | 回收站分页 |
| POST | `/case/recycle/restore` | `ids[]` | — |
| POST | `/case/recycle/purge` | `ids[]` | — |
| POST | `/case/recycle/clear` | `libraryId` | — |
| GET | `/case/import/template` | — | xlsx 模板文件流 |
| POST | `/case/import` | `multipart(file), libraryId, moduleId?` | `taskId`（复用异步任务查询进度） |
| POST | `/case/export` | `{libraryId, ids?, moduleId?, includeSub?}` | `taskId` |

**计划与执行**

| 方法 | 路径 | 入参 | 出参 |
| --- | --- | --- | --- |
| GET | `/plan/page` | `projectId,status?,keyword?,sort?,pageNum,pageSize` | `{rows,total}`（行含 `distribution`） |
| GET | `/plan/detail/{planId}` | — | `plan`（含 `ownerIds/ownerNames,dates,stats,config`） + `cases[]`（含步骤快照）+ `reports[]` |
| POST | `/plan/save` | `{id?,projectId,name,ownerIds[],stage,remark?,permissionItems[]?}` | `id` |
| POST | `/plan/status` | `{planId,status}` | — |
| POST | `/plan/delete` | `planId` | — |
| POST | `/plan/addCases` | `{planId, caseIds[]}` | `{added,skipped}` |
| POST | `/plan/removeCase` | `planCaseId` | — |
| POST | `/plan/case/batch` | `{planId, planCaseIds[], action: SET_EXECUTOR|SET_RESULT|REMOVE|LINK_PLAN, executorId?, result?, targetPlanId?}` | `{success,failed}` |
| GET | `/plan/case/detail/{planCaseId}` | — | `planCase`（含步骤）+ `caseLinks[]` + `resultLinks[]` + `config`（合并后矩阵）+ `prevId/nextId` |
| POST | `/plan/execute` | `{planCaseId, result, resultRemark?, steps:[{stepNo,actual,result}]}` | `{planCase, planStats}`（按 5.2 规则校验） |
| POST | `/plan/executeAll` | `planId` | `{count}` |
| POST | `/plan/case/workItem/add` | `{planCaseId, workItemIds[]}` | 最新 `resultLinks[]` |
| POST | `/plan/case/workItem/remove` | `linkId` | — |
| POST | `/plan/case/defect` | `{planCaseId, title, priority?, assignTo?, description?}` | 新工作项摘要 `{workItemId, identifier, taskName, priority, status}` |
| GET | `/plan/config` | `planId` | `{matrix, projectDefault, source}` |
| POST | `/plan/config` | `{scope: PLAN|PROJECT, planId?, projectId?, matrix, applyToProjectDefault?}` | — |
| GET | `/plan/permission/list` | `planId` | `[{subjectType,subjectId,subjectName}]` |
| POST | `/plan/permission/save` | `{planId, items[]}` | — |
| POST | `/plan/exportCases` | `{planId, planCaseIds?}` | `taskId` |
| GET | `/plan/reports` | `planId` | 已关联报告列表 `[{id,name}]` |

**报告与模板**

| 方法 | 路径 | 入参 | 出参 |
| --- | --- | --- | --- |
| GET | `/report/page` | `projectId,keyword?,sort?,pageNum,pageSize` | `{rows:[{id,name,creatorName,planNames,planCount,testerName,createdTime}],total}` |
| GET | `/report/detail/{id}` | — | 实时聚合结果（见 5.2-8）：`{report, template, overview, plans[], distribution, moduleDistribution, defectPriorityDistribution, defects[]}` |
| POST | `/report/save` | `{id?,projectId,name,templateId,planIds[],testerName?,startDate?,endDate?,summary?}` | `id` |
| POST | `/report/summary` | `{id,summary}` | — |
| POST | `/report/rename` | `{id,name}` | — |
| POST | `/report/export` | `id` | `taskId` |
| POST | `/report/delete` | `id` | — |
| GET | `/report-template/list` | — | `[{id,name,isDefault,componentCount,updatedTime}]` |
| GET | `/report-template/detail/{id}` | — | `{id,name,components[]}` |
| POST | `/report-template/save` | `{id?,name,components[]}` | `id` |
| POST | `/report-template/copy` | `id` | 新 `id` |
| POST | `/report-template/delete` | `id` | — |

> 所有分页接口返回 `{ rows, total }`，前端经 `src/lib/backendAdapter.js` 统一转成 `{ list, total }`（遵循 AGENTS.md 第 4 条）；`src/api/test.js` 补齐对应函数。

---

## 6. 数据迁移（`sql/2026-12-18-test-module-align.sql`，幂等）

1. **建新表**：`tc_library`、`tc_library_favorite`、`tc_library_permission`、`tc_case_property`、`tc_case_property_config`、`tc_case_property_value`、`tc_plan_config`、`tc_plan_permission`、`tc_work_item_link`、`tc_report_template`（`CREATE TABLE IF NOT EXISTS`）。
2. **初始化系统属性与默认属性配置**：11 个系统属性（`name/priority/caseType/maintainer/precondition/remark/caseNo/library/module/createdTime/updatedTime`；其中 `priority` 选项 P0–P3、`caseType` 选项 功能/接口/性能/兼容）`INSERT IGNORE`；`tc_case_property_config` 插入「默认配置」（`system_flag=1`）。
3. **建库回填**：对 `tc_case`/`tc_module` 中出现的每个 `project_id`，用项目名生成一个用例库 `name = CONCAT(项目名,'-用例库')`（无项目名则 `项目ID-用例库`，`property_config_id=默认配置`）；`UPDATE tc_case/tc_module SET library_id = ... WHERE library_id IS NULL`。若两表都无数据，仅插入一条「默认用例库」。
4. **改 `tc_module`**：加 `library_id`、加新索引、删除 `project_id` 与旧索引（用 `information_schema` 判断存在再执行）。
5. **改 `tc_case`**：加 `library_id/deleted_by/deleted_time`，`MODIFY remark TEXT`，删除 `uk_project_no`、`idx_project_module`，加 `uk_library_no(library_id, case_no)`、`idx_library_module`，删除 `project_id`。
6. **改 `tc_plan`**：加 `owner_ids/owner_names`，用 `owner_id/owner_name` 回填单负责人；`tc_plan_case` 加 `result_remark/executed_by_id/executed_by_name`（旧 `steps_json` 无需改，读取时补默认 `actual=null,result=null`）。
7. **改 `tc_report`**：加 `template_id`（存量置默认模板 `id`）；`snapshot_json` 先保留列、代码停止读写（清理脚本阶段再 DROP）。
8. **初始化默认报告模板**：插入「默认模板」`components_json = [OVERVIEW, CASE_RESULT_DIST, CASE_MODULE_DIST, DEFECT_PRIORITY_DIST, DEFECT_LIST, RICH_TEXT(总结)]`。
9. **存量 `tc_work_item_link`**：不迁移（之前无关联数据）。
10. 线上只执行 SQL 脚本；代码随发布上线（遵循「线上只执行数据库 SQL」的约束）。

---

## 7. 实施顺序（建议按阶段，完成后对照勾选）

| 阶段 | 内容 | 涉及 |
| --- | --- | --- |
| P0 数据与底座 | 迁移 SQL、实体/Mapper/DTO、`TestAccessGuard`、系统属性初始化、默认模板；复用工作项列表接口 | SQL + domain + mapper |
| P1 用例 | 用例库列表与详情、设置（信息/用例属性/属性配置/权限/回收站/删除）、模块树、用例 CRUD/复制/批量/步骤拖拽/富文本/关联工作项与缺陷、导入导出（async） | 用例全模块 |
| P2 计划与执行 | 概览页；计划列表/新建/状态流转/权限/计划属性/执行配置；计划详情跨库加用例/批量/导出；执行页（结果、步骤、备注、关联工作项、提缺陷、保存并下一条） | 计划全模块 + 概览 |
| P3 测试报告 | 报告列表、两步新建、详情实时聚合（含缺陷数/缺陷优先级/关联缺陷列表）、模板列表与编辑、重命名、导出文档 | 报告全模块 |
| P4 联调验收 | `npm run build`、`mvn -DskipTests package`；浏览器按真实路径点击验证（见第 9 节） | 全模块 |

---

## 8. 假设、风险与边界

**假设**

- 用例库共享后默认「所有登录用户可查看」，写操作按权限配置/管理员；若需「默认不可见」改为默认无 `VIEW` 即可（配置化，不改代码结构）。
- 关联工作项选择器直接复用项目管理工作项列表接口（含编号、名称、类型、状态、优先级）；「提缺陷」复用 `ProjectTaskService` 的编号生成逻辑（`seq_no` + `identifier`）。
- 报告导出文档暂定 `.docx`，复用现有 POI/EasyExcel 依赖，不引入新依赖。
- 测试阶段默认 5 个选项，已支持在「计划设置 → 计划属性」中配置阶段选项（管理员可维护，至少保留 1 项、最多 20 项）并轻量维护计划级自定义属性（单行文本/数字/单选菜单，最多 30 个）。

**风险**

- **去 project_id 的结构变更**：`tc_case`/`tc_module` 的旧接口、旧前端同时切换；迁移脚本要先回填 `library_id` 再 DROP 列，务必先在备份库演练。
- **提缺陷写项目工作项表**：跨域写入需事务一致性（工作项 + 关联记录同一事务），失败整体回滚；编号生成需与项目侧并发安全（沿用现有 `seq_no` 生成方式）。
- **报告实时聚合**：历史报告数字会随计划执行变化（已确认不留痕）；关联工作项删除后报告缺陷数下降属预期。
- **权限放开**：共享用例库默认全员可见，若团队有敏感用例需在权限页收紧；管理员判定统一走现有角色工具类。
- **批量/导入性能**：一次批量 ≤ 200 条；导入走异步任务，单文件 ≤ 2000 行，超限提示拆分。

**边界**

- 不支持：附件/文件、关联 Wiki、需求跟踪、关联迭代、代码/流水线集成、缺陷自定义属性、opml 导入。
- 模块层级 ≤ 12；执行结果备注 ≤ 2000 字；模板组件数 ≤ 20。
- 步骤级结果只在执行页填写，不单独算通过率（通过率仍按用例级结果）。

---

## 9. 验收要点（本地验证）

1. **构建**：`mvn -o -pl pmhub-modules/pmhub-project -am -DskipTests package`；`cd pmhub-web && npm run build`。
2. **SQL**：在本地 `pmhub-project` 执行 `sql/2026-12-18-test-module-align.sql`，重复执行不报错；确认 `tc_library` 按项目生成、`tc_case.library_id` 已回填。
3. **浏览器路径（`admin / 123456`，`http://localhost:8081`）**：
   - 测试管理 → 概览：两张卡片有数据，新建计划/新建用例库可用
   - 用例：新建用例库 → 进详情 → 新建/重命名/移动模块 → 新建用例（步骤、富文本备注、关联工作项/缺陷）→ 批量移动/复制/删除 → 导入 xlsx（看异步任务成功/错误文件）→ 导出 → 回收站还原/彻底删除 → 设置里属性/属性配置/权限/信息
   - 计划：新建计划（负责人多选）→ 切换状态 → 从多个用例库添加关联用例 → 批量改执行人/执行结果 → 进执行页：选失败触发「备注必填」提示 → 填备注 → 关联已有缺陷 / 提缺陷（项目工作项里出现新 BUG）→ 保存并下一条 → 列表统计变化
   - 计划设置：执行配置矩阵保存并验证执行页校验；权限配置；计划属性
   - 测试：报告模板列表/编辑（拖拽排序、富文本模板）→ 新建报告两步向导 → 详情数字实时（改计划结果后刷新变化）→ 缺陷数/缺陷优先级分布/关联缺陷列表正确 → 重命名 → 导出文档 → 删除
4. 空态/失败提示：无权限、名称为空、模块超层级、导入非法行、执行必填未填、工作项已删除等场景均有可见提示，不出现技术报错原文。