-- 2026-11-27 提醒数据对齐 + 角色说明企业化
-- 仅数据层修正，不涉及代码部署。可重复执行（幂等）。

-- 1) 提醒中心：标题/正文按任务真实进度与截止重算，避免“3天后/逾期4天”等写死文案
UPDATE `pmhub-project`.pmhub_project_task_notify n
  JOIN `pmhub-project`.pmhub_project_task t ON t.id = n.task_id
  LEFT JOIN `pmhub-system`.sys_user u ON u.user_id = t.user_id
SET n.title   = CONCAT('「', t.task_name, '」将在 ', DATEDIFF(t.close_time, CURDATE()), ' 天后到期'),
    n.content = CONCAT('任务当前进度 ', ROUND(t.task_process), '%，负责人', IFNULL(u.nick_name, '—'), '，请及时跟进。')
WHERE n.id = 'n1';

UPDATE `pmhub-project`.pmhub_project_task_notify n
  JOIN `pmhub-project`.pmhub_project_task t ON t.id = n.task_id
SET n.title   = CONCAT('「', t.task_name, '」已逾期 ', DATEDIFF(CURDATE(), t.close_time), ' 天'),
    n.content = CONCAT('任务截止 ', DATE_FORMAT(t.close_time, '%Y-%m-%d'), '，当前进度 ', ROUND(t.task_process), '%。')
WHERE n.id = 'n2';

-- 2) 中期材料提醒：项目名改用真实项目名（原写死为旧项目名）
UPDATE `pmhub-project`.pmhub_project_task_notify n
  JOIN `pmhub-project`.pmhub_project p ON p.id = n.project_id
SET n.content = CONCAT('项目「', p.project_name, '」的中期检查材料已提交，等待审核。')
WHERE n.id = 'n4';

-- 3) 角色说明企业化（role_key 保留供后端审批 scope 解析，仅改展示文案）
UPDATE `pmhub-system`.sys_role SET remark = '负责项目立项、排期与成果验收的项目负责人角色' WHERE role_id = 115;
UPDATE `pmhub-system`.sys_role SET remark = '部门内项目与申报的初审角色' WHERE role_id = 116;
UPDATE `pmhub-system`.sys_role SET remark = '公司级申报与重大变更的终审角色' WHERE role_id = 117;
UPDATE `pmhub-system`.sys_role SET remark = '参与任务执行、工时填报与成果登记的项目成员角色' WHERE role_id = 118;
UPDATE `pmhub-system`.sys_role SET remark = '基础查看与个人事务角色' WHERE role_id = 2;