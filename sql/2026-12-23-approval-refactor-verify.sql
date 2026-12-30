-- =====================================================================
-- 审批申报重构 M0 阶段一・校验 SQL（只读）
-- 用法：mysql -e "source C:/pmhub/sql/2026-12-23-approval-refactor-verify.sql"
-- 期望：所有检查行 status = PASS
-- =====================================================================
USE `pmhub-workflow`;

-- 1. 备份表存在且为迁移前基线行数（apply 27 / node 63 / flow 2 / flow_node 6）
SELECT 'backup_rows' AS check_name,
       CONCAT('apply=', (SELECT COUNT(*) FROM pmhub_apply_bak_20261223),
              ',node=', (SELECT COUNT(*) FROM pmhub_approval_node_bak_20261223),
              ',flow=', (SELECT COUNT(*) FROM pmhub_approval_flow_bak_20261223),
              ',flow_node=', (SELECT COUNT(*) FROM pmhub_approval_flow_node_bak_20261223)) AS actual_value,
       IF((SELECT COUNT(*) FROM pmhub_apply_bak_20261223) = 27
          AND (SELECT COUNT(*) FROM pmhub_approval_node_bak_20261223) = 63
          AND (SELECT COUNT(*) FROM pmhub_approval_flow_bak_20261223) = 2
          AND (SELECT COUNT(*) FROM pmhub_approval_flow_node_bak_20261223) = 6, 'PASS', 'FAIL') AS status;

-- 2. 新增字段齐全
SELECT 'required_columns' AS check_name,
       COUNT(*) AS missing_count,
       IF(COUNT(*) = 0, 'PASS', 'FAIL') AS status
FROM (
    SELECT 'pmhub_approval_flow' t, 'form_schema' c UNION ALL
    SELECT 'pmhub_approval_flow', 'post_action' UNION ALL
    SELECT 'pmhub_approval_flow', 'post_config' UNION ALL
    SELECT 'pmhub_approval_flow', 'built_in' UNION ALL
    SELECT 'pmhub_approval_flow_node', 'approver_type' UNION ALL
    SELECT 'pmhub_approval_flow_node', 'approver_ids' UNION ALL
    SELECT 'pmhub_approval_flow_node', 'multi_mode' UNION ALL
    SELECT 'pmhub_apply', 'type_code' UNION ALL
    SELECT 'pmhub_apply', 'title' UNION ALL
    SELECT 'pmhub_apply', 'form_data' UNION ALL
    SELECT 'pmhub_apply', 'form_schema_snapshot' UNION ALL
    SELECT 'pmhub_apply', 'biz_project_id' UNION ALL
    SELECT 'pmhub_apply', 'biz_project_name' UNION ALL
    SELECT 'pmhub_approval_node', 'multi_mode' UNION ALL
    SELECT 'pmhub_approval_node', 'approver_order'
) req
LEFT JOIN information_schema.COLUMNS col
       ON col.TABLE_SCHEMA = 'pmhub-workflow'
      AND col.TABLE_NAME = req.t
      AND col.COLUMN_NAME = req.c
WHERE col.COLUMN_NAME IS NULL;

-- 3. 新增索引齐全
SELECT 'required_indexes' AS check_name,
       COUNT(*) AS missing_count,
       IF(COUNT(*) = 0, 'PASS', 'FAIL') AS status
FROM (
    SELECT 'pmhub_apply' t, 'idx_type_status' i UNION ALL
    SELECT 'pmhub_apply', 'idx_biz_project' UNION ALL
    SELECT 'pmhub_approval_node', 'idx_round_node'
) req
LEFT JOIN information_schema.STATISTICS idx
       ON idx.TABLE_SCHEMA = 'pmhub-workflow'
      AND idx.TABLE_NAME = req.t
      AND idx.INDEX_NAME = req.i
WHERE idx.INDEX_NAME IS NULL;

-- 4. 内置流程完整：PROJECT_APPLY / BUDGET_APPLY 启用，PROJECT_CHANGE 停用
SELECT 'builtin_flows' AS check_name,
       (SELECT COUNT(*) FROM pmhub_approval_flow
        WHERE flow_key = 'PROJECT_APPLY' AND status = 0 AND built_in = 1
          AND post_action = 'CREATE_PROJECT' AND JSON_LENGTH(form_schema) > 0) AS project_apply_ok,
       (SELECT COUNT(*) FROM pmhub_approval_flow
        WHERE flow_key = 'BUDGET_APPLY' AND status = 0 AND built_in = 1
          AND post_action = 'UPDATE_PROJECT_BUDGET' AND JSON_LENGTH(form_schema) > 0) AS budget_apply_ok,
       (SELECT COUNT(*) FROM pmhub_approval_flow WHERE flow_key = 'PROJECT_CHANGE' AND status = 1) AS project_change_disabled,
       IF((SELECT COUNT(*) FROM pmhub_approval_flow
           WHERE flow_key = 'PROJECT_APPLY' AND status = 0 AND built_in = 1
             AND post_action = 'CREATE_PROJECT' AND JSON_LENGTH(form_schema) > 0) = 1
          AND (SELECT COUNT(*) FROM pmhub_approval_flow
               WHERE flow_key = 'BUDGET_APPLY' AND status = 0 AND built_in = 1
                 AND post_action = 'UPDATE_PROJECT_BUDGET' AND JSON_LENGTH(form_schema) > 0) = 1
          AND (SELECT COUNT(*) FROM pmhub_approval_flow WHERE flow_key = 'PROJECT_CHANGE' AND status = 1) = 1,
          'PASS', 'FAIL') AS status;

-- 5. 节点模板配置合法：指定人员必须有 approver_ids、按角色必须 role_key 非空、multi_mode 合法
SELECT 'flow_node_config' AS check_name,
       COUNT(*) AS bad_count,
       IF(COUNT(*) = 0, 'PASS', 'FAIL') AS status
FROM pmhub_approval_flow_node
WHERE (approver_type NOT IN (1, 2))
   OR (multi_mode NOT IN (1, 2, 3))
   OR (approver_type = 1 AND (approver_ids IS NULL OR approver_ids = ''))
   OR (approver_type = 2 AND (role_key IS NULL OR role_key = ''));

-- 6. 预算申报默认三节点齐全（部门负责人或签、财务会签、总经理依次）
SELECT 'budget_nodes' AS check_name,
       COUNT(*) AS node_count,
       SUM(CASE WHEN seq = 1 AND approver_type = 2 AND role_key = 'dept_leader' AND multi_mode = 2 THEN 1 ELSE 0 END) AS dept_ok,
       SUM(CASE WHEN seq = 2 AND approver_type = 1 AND approver_ids = '8,1000' AND multi_mode = 1 THEN 1 ELSE 0 END) AS finance_ok,
       SUM(CASE WHEN seq = 3 AND approver_type = 1 AND approver_ids = '5,304' AND multi_mode = 3 THEN 1 ELSE 0 END) AS gm_ok,
       IF(COUNT(*) = 3
          AND SUM(CASE WHEN seq = 1 AND approver_type = 2 AND role_key = 'dept_leader' AND multi_mode = 2 THEN 1 ELSE 0 END) = 1
          AND SUM(CASE WHEN seq = 2 AND approver_type = 1 AND approver_ids = '8,1000' AND multi_mode = 1 THEN 1 ELSE 0 END) = 1
          AND SUM(CASE WHEN seq = 3 AND approver_type = 1 AND approver_ids = '5,304' AND multi_mode = 3 THEN 1 ELSE 0 END) = 1,
          'PASS', 'FAIL') AS status
FROM pmhub_approval_flow_node n
JOIN pmhub_approval_flow f ON f.id = n.flow_id
WHERE f.flow_key = 'BUDGET_APPLY';

-- 7. 存量申报单回填完整
SELECT 'apply_backfill' AS check_name,
       COUNT(*) AS bad_count,
       IF(COUNT(*) = 0, 'PASS', 'FAIL') AS status
FROM pmhub_apply
WHERE type_code IS NULL OR type_code = '' OR type_code <> 'PROJECT_APPLY'
   OR title IS NULL OR title = ''
   OR form_data IS NULL OR form_schema_snapshot IS NULL;

-- 8. 快照状态合法且与备份表旧状态映射一致
SELECT 'legacy_status_mapping' AS check_name,
       COUNT(*) AS bad_count,
       IF(COUNT(*) = 0, 'PASS', 'FAIL') AS status
FROM pmhub_approval_node n
JOIN pmhub_approval_node_bak_20261223 b ON b.id = n.id
LEFT JOIN pmhub_apply a ON a.id = n.apply_id
WHERE n.status <> CASE
        WHEN b.status = 0 THEN CASE
            WHEN a.status = 'PENDING' AND n.round = a.round AND n.node_code = a.current_node THEN 0
            WHEN a.status = 'PENDING' THEN 6
            ELSE 3
        END
        WHEN b.status = 1 THEN 1
        WHEN b.status = 2 THEN 2
        WHEN b.status = 3 THEN 4
        WHEN b.status = 4 THEN 3
        ELSE n.status
    END;

-- 9. 快照 approver_order 从 1 开始连续且无重复
SELECT 'approver_order_continuous' AS check_name,
       COUNT(*) AS bad_group_count,
       IF(COUNT(*) = 0, 'PASS', 'FAIL') AS status
FROM (
    SELECT apply_id, round, node_code
    FROM pmhub_approval_node
    GROUP BY apply_id, round, node_code
    HAVING COUNT(*) <> COUNT(DISTINCT approver_order)
        OR MIN(approver_order) <> 1
        OR MAX(approver_order) <> COUNT(*)
) t;

-- 10. 预算落地表存在且索引齐全
SELECT 'budget_adjust_table' AS check_name,
       COUNT(*) AS bad_count,
       IF(COUNT(*) = 0, 'PASS', 'FAIL') AS status
FROM (
    SELECT 1
) x
LEFT JOIN information_schema.TABLES t
       ON t.TABLE_SCHEMA = 'pmhub-project'
      AND t.TABLE_NAME = 'pmhub_project_budget_adjust'
LEFT JOIN information_schema.STATISTICS u
       ON u.TABLE_SCHEMA = 'pmhub-project'
      AND u.TABLE_NAME = 'pmhub_project_budget_adjust'
      AND u.INDEX_NAME = 'uk_apply'
      AND u.NON_UNIQUE = 0
WHERE t.TABLE_NAME IS NULL OR u.INDEX_NAME IS NULL;

-- 11. 阶段二清理脚本尚未执行：旧列 pick_mode / dept_scope 必须保留
SELECT 'stage2_not_executed' AS check_name,
       COUNT(*) AS retained_legacy_column_count,
       IF(COUNT(*) = 2, 'PASS', 'FAIL') AS status
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = 'pmhub-workflow'
  AND TABLE_NAME = 'pmhub_approval_flow_node'
  AND COLUMN_NAME IN ('pick_mode', 'dept_scope');