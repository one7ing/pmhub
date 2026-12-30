-- ============================================================
-- 2026-10-22 项目管理菜单授权补齐
-- ============================================================
-- 背景：
--   「项目管理」这一层菜单（2001 / 2002）和 project:manage:list 权限点，
--   原来只挂在 common、tiyanjuese 两个演示角色上。
--   实际的业务角色（counselor / college_leader / school_leader / student）
--   一条记录都没有，结果就是：
--     1) 侧边栏根本不显示「项目管理」；
--     2) 就算手输地址，/project/list 也会被 PreAuthorizeAspect 拦成 403。
--   这里把这四个角色补上目录 + 页面 + 只读类按钮权限。
--
-- 只补"能看"的部分，不补增删改：
--   项目在这个系统里由「申报 → 三级审批 → 立项」产生，
--   学生不应该在项目管理里手工新建/删除项目，那是绕过审批。
-- ============================================================

USE `pmhub-system`;

INSERT IGNORE INTO `sys_role_menu` (`role_id`, `menu_id`)
SELECT r.`role_id`, m.`menu_id`
FROM `sys_role` r
JOIN `sys_menu` m
  ON m.`menu_id` IN (
      2001, -- 项目管理（目录）
      2002, -- 我的项目（页面）
      2016, -- 详情
      2030, -- 首页统计
      2031, -- 与我有关的项目
      2033, -- 查询所有项目
      2034, -- 进行中的项目
      2036, -- 项目列表 project:manage:list
      2041, -- 概况-任务每日新增趋势
      2042, -- 项目详情-任务列表
      2044, -- 文件列表
      2047, -- 首页-我的任务
      2048, -- 概况-任务概况
      2050, -- 任务详情
      2055, -- 我的任务列表
      2056, -- 查询子任务
      2058, -- 任务动态
      2060, -- 项目阶段列表
      2066, -- 成员列表
      2067, -- 搜索成员
      2068, -- 已加入项目成员
      2069, -- 项目动态
      2070, -- 收藏项目
      2071, -- 取消收藏项目
      2115  -- 项目详情 project:manage:detail
  )
WHERE r.`role_key` IN ('counselor', 'college_leader', 'school_leader', 'student');

-- 校验：四个角色应该各有 25 条
-- SELECT r.role_key, count(1) FROM sys_role_menu rm JOIN sys_role r ON r.role_id = rm.role_id
--  WHERE r.role_key IN ('counselor','college_leader','school_leader','student')
--    AND rm.menu_id IN (2001,2002,2016,2030,2031,2033,2034,2036,2041,2042,2044,2047,2048,2050,2055,2056,2058,2060,2066,2067,2068,2069,2070,2071,2115)
--  GROUP BY r.role_key;
