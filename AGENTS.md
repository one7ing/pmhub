# PmHub 项目开发规范（强制）

本文件是本仓库的编码与交付约定，适用于所有后续二开。新增或修改代码前先读本文件；与本文件冲突的临时指令，以用户当次明确要求为准。

## 1. 项目结构

- 后端：Spring Cloud Alibaba 微服务，父工程 `pom.xml`
  - `pmhub-gateway` 网关，端口 6880
  - `pmhub-auth` 认证，6800
  - `pmhub-modules/pmhub-system` 系统管理，6801
  - `pmhub-modules/pmhub-project` 项目/任务/台账，6806
  - `pmhub-modules/pmhub-workflow` 自研审批流/通知，6808
  - `pmhub-base` 公共基础模块
- 前端：`pmhub-web`，React 18 + Vite + Tailwind，开发端口 8081，统一走 `/dev-api` 代理到网关。
- 数据库：`pmhub-system`、`pmhub-project`、`pmhub-workflow`，当前共 44 张表。
- 测试管理是独立顶层应用（侧栏 `测试管理`，路由 `/test/cases`、`/test/plans`、`/test/reports`），不是项目管理的子菜单；后端接口前缀 `/project/test`，数据表 `tc_*` 在 `pmhub-project` 库，脚本 `sql/2026-11-27-test-module.sql`。
- 前端不再默认使用 mock：`.env.development` 中 `VITE_USE_MOCK=false`，真实接口经 `src/lib/backendAdapter.js` 转成页面契约。

## 2. 后端代码编写约束

1. 遵循单一职责，拆分清晰分层，不要超大方法；逻辑与外部依赖解耦，方便单元测试。
2. 语义化命名，提取常量；禁止魔法值；入参统一校验，处理空值、边界情况。
3. 公共方法写 JavaDoc 注释，只注释业务逻辑，必须给业务主逻辑用中文写上每一行的注释；代码简洁，不做过度设计。
4. 复用项目已有工具类/统一返回体，不要自己造一套返回和异常；引入额外新依赖需要用户确认。
5. 代码兼容现有项目规范，和现有代码风格保持一致。
6.严格按照任务清单每做完一个阶段对照打勾
### 后端交付输出要求

1. 完整实现代码，带必要导入；按模块拆分（Controller / Service / DTO / Mapper）。
2. 配套单元测试代码：覆盖正常场景、边界场景、非法参数、依赖异常；使用 Mock 模拟 DB/外部依赖；测试名称清晰。
3. 先做代码自查：列出风险点、假设、有没有遗漏边界。

### 禁止

- 不要写无关功能，不要擅自重构无关代码。
- 不要为通过编译而放宽校验、吞异常或绕过权限。
- 不要直接改运行中的 Nacos 配置、不要执行代码层面的线上部署。


## 4. 前端数据与接口约定

- 页面只依赖 `src/api/*`，不要在组件里直接 `fetch`。
- 后端字段与页面字段不一致时，统一在 `src/lib/backendAdapter.js` 做映射，不在页面里堆 `if`。
- 分页统一返回 `{ list, total }`；新增接口若后端返回 `rows`，在适配层转换。
- 状态枚举：页面展示用中文 `statusName`，请求筛选值按后端枚举转换。
- 新增页面动作必须真正调用后端接口，不允许只改本地 state 后提示成功。

## 5. 本地启动与验证

1. 中间件：MySQL 8、Nacos、Redis 已在本机运行；网关 6880。
2. 后端编译：`mvn -DskipTests package`；单模块：`mvn -o -pl pmhub-modules/pmhub-project -am -DskipTests package`。
3. 前端：`cd pmhub-web && npm run dev`，浏览器访问 `http://localhost:8081`，账号 `admin / 123456`。
4. 前端构建：`npm run build`。
5. 冒烟：`POST /auth/login` → `GET /system/user/getInfo` → `POST /project/list` → `POST /project/task/list` → `GET /workflow/apply/page`。
6. 复杂功能（新增/改版页面、交互流程、前后端联调、监控诊断、权限或数据写入链路）完成后，必须自行打开浏览器按真实用户路径点击验证，不能只以编译、构建或接口测试通过作为完成依据。验证后检查页面展示是否易懂、是否有报错或无意义技术信息。发现问题先修复并重新验证；受环境限制无法浏览器验证时，必须明确说明原因和未覆盖项。

## 6. 交付前检查

- [ ] 没有改动与本需求无关的文件。
- [ ] 后端能编译，前端能构建。
- [ ] 新增接口有入参校验与空值处理。
- [ ] 页面动作真实落库，失败时有提示。
- [ ] 复杂功能已按真实用户路径完成浏览器点击验证，并处理验证中发现的问题。
- [ ] 更新了受影响的文档/脚本。

