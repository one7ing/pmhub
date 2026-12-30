-- ============================================================
-- 审批流配置化
-- 目的：把原来写死在 ApprovalNodeEnum 里的「辅导员 → 学院 → 学校」
--       三行硬编码，搬到两张配置表里，前端可以增删节点、改顺序、换角色。
-- 兼容：node_code 沿用 COUNSELOR / COLLEGE / SCHOOL，
--       所以 pmhub_apply.current_node 和 pmhub_approval_node.node_code
--       里的历史值一个都不用改。
-- ============================================================

USE `pmhub-workflow`;

-- ------------------------------------------------------------
-- 1. 审批流（一张单子当前只有一个生效的定义，key 固定 PROJECT_APPLY）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `pmhub_approval_flow`
(
    `id`           bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `flow_key`     varchar(32)  NOT NULL COMMENT '流程标识，业务里按它取配置',
    `flow_name`    varchar(64)  NOT NULL COMMENT '流程名称',
    `status`       tinyint      NOT NULL DEFAULT '0' COMMENT '状态：0 启用 1 停用',
    `remark`       varchar(500)          DEFAULT NULL COMMENT '备注',
    `created_by`   varchar(64)           DEFAULT NULL,
    `created_time` datetime              DEFAULT NULL,
    `updated_by`   varchar(64)           DEFAULT NULL,
    `updated_time` datetime              DEFAULT NULL,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_flow_key` (`flow_key`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci COMMENT ='审批流定义';

-- ------------------------------------------------------------
-- 2. 审批节点
--    seq          决定顺序，配置时按前端列表顺序重排，保证从 1 连续
--    role_key     这一级由哪个角色审，对应 sys_role.role_key
--    pick_mode    0 = 申请人必须自己选人（如辅导员）
--                 1 = 系统按角色自动指派（如学院、学校）
--    dept_scope   0 = 候选人限定在本学院；1 = 全校范围（学校级用）
--    enabled      0 启用 1 停用；停用后新提交的单子不再有这个节点
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `pmhub_approval_flow_node`
(
    `id`         bigint      NOT NULL AUTO_INCREMENT COMMENT '主键',
    `flow_id`    bigint      NOT NULL COMMENT '所属流程',
    `seq`        int         NOT NULL COMMENT '第几级，从 1 开始',
    `node_code`  varchar(24) NOT NULL COMMENT '节点编码，写进 apply.current_node 和节点流水',
    `node_name`  varchar(32) NOT NULL COMMENT '节点名称，展示用',
    `role_key`   varchar(32) NOT NULL COMMENT '审批角色标识，对应 sys_role.role_key',
    `pick_mode`  tinyint     NOT NULL DEFAULT '1' COMMENT '0 申请人指定 1 自动指派',
    `dept_scope` tinyint     NOT NULL DEFAULT '0' COMMENT '0 本学院 1 全校',
    `enabled`    tinyint     NOT NULL DEFAULT '0' COMMENT '0 启用 1 停用',
    `remark`     varchar(200)         DEFAULT NULL COMMENT '备注',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_flow_seq` (`flow_id`, `seq`),
    UNIQUE KEY `uk_flow_node` (`flow_id`, `node_code`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci COMMENT ='审批流节点';

-- ------------------------------------------------------------
-- 3. 初始化：把原来的三级硬编码搬进来
-- ------------------------------------------------------------
INSERT INTO `pmhub_approval_flow` (`flow_key`, `flow_name`, `status`, `remark`, `created_by`, `created_time`)
VALUES ('PROJECT_APPLY', '项目申报审批流', 0, '初始化时按原来的三级审批生成', 'system', now())
ON DUPLICATE KEY UPDATE `flow_name` = VALUES(`flow_name`);

INSERT INTO `pmhub_approval_flow_node` (`flow_id`, `seq`, `node_code`, `node_name`, `role_key`, `pick_mode`,
                                        `dept_scope`, `enabled`, `remark`)
SELECT f.id, 1, 'COUNSELOR', '辅导员审核', 'counselor', 0, 0, 0, '学生自己选本学院辅导员'
FROM `pmhub_approval_flow` f
WHERE f.flow_key = 'PROJECT_APPLY'
ON DUPLICATE KEY UPDATE `node_name` = VALUES(`node_name`);

INSERT INTO `pmhub_approval_flow_node` (`flow_id`, `seq`, `node_code`, `node_name`, `role_key`, `pick_mode`,
                                        `dept_scope`, `enabled`, `remark`)
SELECT f.id, 2, 'COLLEGE', '学院审核', 'college_leader', 1, 0, 0, '按角色在本学院内自动指派'
FROM `pmhub_approval_flow` f
WHERE f.flow_key = 'PROJECT_APPLY'
ON DUPLICATE KEY UPDATE `node_name` = VALUES(`node_name`);

INSERT INTO `pmhub_approval_flow_node` (`flow_id`, `seq`, `node_code`, `node_name`, `role_key`, `pick_mode`,
                                        `dept_scope`, `enabled`, `remark`)
SELECT f.id, 3, 'SCHOOL', '学校审核', 'school_leader', 1, 1, 0, '按角色在全校范围内自动指派'
FROM `pmhub_approval_flow` f
WHERE f.flow_key = 'PROJECT_APPLY'
ON DUPLICATE KEY UPDATE `node_name` = VALUES(`node_name`);

-- ------------------------------------------------------------
-- 4. 状态收敛
--    原来的 PENDING_COUNSELOR / PENDING_COLLEGE / PENDING_SCHOOL
--    把「级数」编进了状态名，导致加一级就得改枚举 + 加三条迁移。
--    现在统一成 PENDING，具体在哪一级由 current_node 决定。
--    迁移不丢信息：current_node 本来就记着此刻停在哪一级。
-- ------------------------------------------------------------
UPDATE `pmhub_apply`
SET `status` = 'PENDING'
WHERE `status` IN ('PENDING_COUNSELOR', 'PENDING_COLLEGE', 'PENDING_SCHOOL');

-- ------------------------------------------------------------
-- 5. 菜单：申报审批 → 审批流设置（只给 admin）
-- ------------------------------------------------------------
INSERT INTO `pmhub-system`.`sys_menu` (`menu_id`, `menu_name`, `parent_id`, `order_num`, `path`, `component`,
                                       `is_frame`, `is_cache`, `menu_type`, `visible`, `status`, `perms`,
                                       `icon`, `create_by`, `create_time`)
VALUES (2135, '审批流设置', 1061, 5, 'flow', 'apply/flow/index', 1, 0, 'C', '0', '0', '', 'edit',
        'admin', now())
ON DUPLICATE KEY UPDATE `component` = VALUES(`component`), `path` = VALUES(`path`);

INSERT INTO `pmhub-system`.`sys_role_menu` (`role_id`, `menu_id`)
SELECT 1, 2135
WHERE NOT EXISTS(SELECT 1 FROM `pmhub-system`.`sys_role_menu` WHERE `role_id` = 1 AND `menu_id` = 2135);

-- 校验：
-- SELECT * FROM pmhub_approval_flow;
-- SELECT seq, node_code, node_name, role_key, pick_mode, dept_scope, enabled FROM pmhub_approval_flow_node ORDER BY seq;
-- SELECT status, count(1) FROM pmhub_apply GROUP BY status;
