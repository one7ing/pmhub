-- =====================================================================
-- P1：专家评审菜单
-- 挂在「项目执行」(2130) 下，和项目台账并列
-- =====================================================================

USE `pmhub-system`;

INSERT INTO `sys_menu` (`menu_id`, `menu_name`, `parent_id`, `order_num`, `path`, `component`, `query`,
                        `is_frame`, `is_cache`, `menu_type`, `visible`, `status`, `perms`, `icon`,
                        `create_by`, `create_time`, `remark`)
VALUES (2136, '专家评审', 2130, 2, 'review', 'pmhub-project/review/index', NULL,
        1, 0, 'C', '0', '0', 'project:review:list', 'star',
        'admin', NOW(), '指派专家、专家打分、排名公示');

-- 授权：管理员、辅导员、学院领导、学校领导
INSERT INTO `sys_role_menu` (`role_id`, `menu_id`) VALUES (1, 2136);
INSERT INTO `sys_role_menu` (`role_id`, `menu_id`) VALUES (115, 2136);
INSERT INTO `sys_role_menu` (`role_id`, `menu_id`) VALUES (116, 2136);
INSERT INTO `sys_role_menu` (`role_id`, `menu_id`) VALUES (117, 2136);
