-- 2026-11-27 企业化改造：清除学院/校园组织语境，统一为公司部门与项目角色
-- 仅更新当前演示数据，不修改表结构；执行前请确认库名为 pmhub-system / pmhub-project / pmhub-workflow

SET NAMES utf8mb4;
START TRANSACTION;

-- 1. 组织架构
UPDATE `pmhub-system`.sys_dept SET dept_name = '博识智行科技有限公司' WHERE dept_id = 100;
UPDATE `pmhub-system`.sys_dept SET dept_name = '技术研发中心' WHERE dept_id = 300;
UPDATE `pmhub-system`.sys_dept SET dept_name = '平台研发部' WHERE dept_id = 301;
UPDATE `pmhub-system`.sys_dept SET dept_name = '数据平台部' WHERE dept_id = 302;
UPDATE `pmhub-system`.sys_dept SET dept_name = '智能应用部' WHERE dept_id = 303;
UPDATE `pmhub-system`.sys_dept SET dept_name = '研发管理部' WHERE dept_id = 304;
UPDATE `pmhub-system`.sys_dept SET dept_name = '项目管理部' WHERE dept_id = 305;
UPDATE `pmhub-system`.sys_dept SET dept_name = '产品创新部' WHERE dept_id = 306;
UPDATE `pmhub-system`.sys_dept SET dept_name = '客户成功部' WHERE dept_id = 307;

-- 2. 岗位与角色名称
UPDATE `pmhub-system`.sys_post SET post_name = '公司管理层' WHERE post_id = 1;
UPDATE `pmhub-system`.sys_post SET post_name = '部门负责人' WHERE post_id = 2;
UPDATE `pmhub-system`.sys_post SET post_name = '团队主管' WHERE post_id = 3;
UPDATE `pmhub-system`.sys_post SET post_name = '项目经理' WHERE post_id = 4;
UPDATE `pmhub-system`.sys_post SET post_name = '项目管理员' WHERE post_id = 5;
UPDATE `pmhub-system`.sys_post SET post_name = '项目成员' WHERE post_id = 6;
UPDATE `pmhub-system`.sys_role SET role_name = '项目经理' WHERE role_id = 115;
UPDATE `pmhub-system`.sys_role SET role_name = '部门负责人' WHERE role_id = 116;
UPDATE `pmhub-system`.sys_role SET role_name = '管理层' WHERE role_id = 117;
UPDATE `pmhub-system`.sys_role SET role_name = '项目成员' WHERE role_id = 118;

-- 3. 菜单中的驾驶舱命名
UPDATE `pmhub-system`.sys_menu SET menu_name = '统计分析', path = 'analytics' WHERE menu_id = 2170;

-- 4. 审批节点定义
UPDATE `pmhub-workflow`.pmhub_approval_flow_node SET node_name = '项目经理审核' WHERE node_code = 'COUNSELOR';
UPDATE `pmhub-workflow`.pmhub_approval_flow_node SET node_name = '部门负责人审核' WHERE node_code = 'COLLEGE';
UPDATE `pmhub-workflow`.pmhub_approval_flow_node SET node_name = '管理层审批' WHERE node_code = 'SCHOOL';
UPDATE `pmhub-workflow`.pmhub_approval_node SET node_name = '项目经理审核' WHERE node_name = '辅导员审核';
UPDATE `pmhub-workflow`.pmhub_approval_node SET node_name = '部门负责人审核' WHERE node_name = '学院审核';
UPDATE `pmhub-workflow`.pmhub_approval_node SET node_name = '管理层审批' WHERE node_name = '学校审核';

-- 5. 项目归属部门：每个项目落到不同部门，统计图才有业务分布
UPDATE `pmhub-project`.pmhub_project SET college_id = 300, college_name = '技术研发中心' WHERE id = 'p-1001';
UPDATE `pmhub-project`.pmhub_project SET college_id = 102, college_name = '产品中心' WHERE id = 'p-1002';
UPDATE `pmhub-project`.pmhub_project SET college_id = 300, college_name = '技术研发中心' WHERE id = 'p-1003';
UPDATE `pmhub-project`.pmhub_project SET college_id = 104, college_name = '运维中心' WHERE id = 'p-1004';
UPDATE `pmhub-project`.pmhub_project SET college_id = 300, college_name = '技术研发中心' WHERE id = 'p-1005';
UPDATE `pmhub-project`.pmhub_project SET college_id = 105, college_name = '交付中心' WHERE id = 'p-1006';
UPDATE `pmhub-project`.pmhub_project SET college_id = 103, college_name = '市场中心' WHERE id = 'p-1007';
UPDATE `pmhub-project`.pmhub_project SET college_id = 105, college_name = '交付中心' WHERE id = 'p-1008';
UPDATE `pmhub-project`.pmhub_project SET college_name = '技术研发中心' WHERE college_name = '大数据与智能工程学院';
UPDATE `pmhub-project`.pmhub_project SET college_id = 300, college_name = '技术研发中心' WHERE college_id IS NULL AND archived = 0 AND published = 0;

-- 6. 项目名称企业化（仅改名，不动项目主键与关联）
UPDATE `pmhub-project`.pmhub_project SET project_name = '企业智能问答平台（一期）' WHERE id = 'p-1001';
UPDATE `pmhub-project`.pmhub_project SET project_name = '设备资产智能台账与预警系统' WHERE id = 'p-1005';
UPDATE `pmhub-project`.pmhub_project SET project_name = '农业环境监测与预警平台' WHERE id = '37364c555a8fbdc646c0e76327df1f7b';
UPDATE `pmhub-project`.pmhub_project SET project_name = '区域教育资源数字化平台' WHERE id = '755790879c7195766eda5ddaf95a8b3a';
UPDATE `pmhub-project`.pmhub_project SET project_name = '客户成功专项：流失预警模型' WHERE id = '2518b9bda9333568a51ca531bb1bff8e';
UPDATE `pmhub-project`.pmhub_project SET project_name = '立项补偿机制演练' WHERE id = '72fad7a594c97df784fc761b6366712f';
UPDATE `pmhub-project`.pmhub_project SET project_name = '博识智行项目管理平台' WHERE id = 'ac46293612a3b458697bbeee34732142';
UPDATE `pmhub-project`.pmhub_project SET project_name = '前端联调验证项目' WHERE id = 'c0762bbcff9fba041d85f9d926203c74';
UPDATE `pmhub-project`.pmhub_project SET project_name = '数据迁移校验项目' WHERE id = 'efccbc4c1f6517ec786f60576b5e308e';
UPDATE `pmhub-project`.pmhub_project SET project_name = '组织名称校验项目' WHERE id = 'd4ff99b76a48ec85a3a6e58ba4f65de8';
UPDATE `pmhub-project`.pmhub_project SET project_name = '导出回归验证项目' WHERE id = '31be4bb2333958373748f8a6e72c1b33';
UPDATE `pmhub-project`.pmhub_project SET project_name = '监控验证项目 A' WHERE id = '76d6541ecefb1b51aeee0acc11b67d0e';
UPDATE `pmhub-project`.pmhub_project SET project_name = '监控验证项目 B' WHERE id = '5b0225635cbfd28aaa912aee1a08634e';
UPDATE `pmhub-project`.pmhub_project SET project_name = '监控验证项目 C' WHERE id = 'fd0fbdd8979a68485e2d9006e889c48a';
UPDATE `pmhub-project`.pmhub_project SET project_name = '智能项目管理平台' WHERE id = 'e8b0b14d9f02b4081ca67a8f8b37ed35';

-- 7. 申报单同步改名与部门快照
UPDATE `pmhub-workflow`.pmhub_apply SET project_name = '农业环境监测与预警平台' WHERE project_name = '智慧农业环境监测系统';
UPDATE `pmhub-workflow`.pmhub_apply SET project_name = '区域教育资源数字化平台' WHERE project_name = '乡村教育数字化资源平台';
UPDATE `pmhub-workflow`.pmhub_apply SET project_name = '客户成功专项：流失预警模型' WHERE project_name = '辅导员专项：学业预警模型';
UPDATE `pmhub-workflow`.pmhub_apply SET project_name = '立项补偿机制演练' WHERE project_name = '故障演练：立项补偿验证';
UPDATE `pmhub-workflow`.pmhub_apply SET project_name = '博识智行项目管理平台' WHERE project_name = '长江师范项目管理平台';
UPDATE `pmhub-workflow`.pmhub_apply SET project_name = '前端联调验证项目' WHERE project_name = '前端联调测试项目';
UPDATE `pmhub-workflow`.pmhub_apply SET project_name = '数据迁移校验项目' WHERE project_name = '非法迁移测试2';
UPDATE `pmhub-workflow`.pmhub_apply SET project_name = '组织名称校验项目' WHERE project_name = '学院名兜底验证';
UPDATE `pmhub-workflow`.pmhub_apply SET project_name = '导出回归验证项目' WHERE project_name = 'E2E 冒烟测试项目-导出回归';
UPDATE `pmhub-workflow`.pmhub_apply SET project_name = '监控验证项目 A' WHERE project_name = '【监控验证】甲 校园数据看板';
UPDATE `pmhub-workflow`.pmhub_apply SET project_name = '监控验证项目 B' WHERE project_name = '【监控验证】乙 校园数据看板';
UPDATE `pmhub-workflow`.pmhub_apply SET project_name = '员工闲置物品流转平台' WHERE project_name = '校园二手交易小程序';
UPDATE `pmhub-workflow`.pmhub_apply SET project_name = '联调验证申报单 A' WHERE project_name = '联调临时申报单';
UPDATE `pmhub-workflow`.pmhub_apply SET project_name = '联调验证申报单 B' WHERE project_name = '联调临时申报单2';
UPDATE `pmhub-workflow`.pmhub_apply SET project_name = '联调验证申报单 C' WHERE project_name = '联调临时申报单3';
UPDATE `pmhub-workflow`.pmhub_apply SET project_name = '通知通道验证' WHERE project_name = '邮件发送测试';
UPDATE `pmhub-workflow`.pmhub_apply SET project_name = '数据迁移校验' WHERE project_name = '非法迁移测试';
UPDATE `pmhub-workflow`.pmhub_apply SET project_name = '年度研发管理平台建设' WHERE project_name = '1';
UPDATE `pmhub-workflow`.pmhub_apply SET college_name = '技术研发中心' WHERE college_id = 300;
UPDATE `pmhub-workflow`.pmhub_apply SET college_name = '技术研发中心' WHERE college_name = '大数据与智能工程学院';
UPDATE `pmhub-workflow`.pmhub_apply SET college_id = 300, college_name = '技术研发中心' WHERE college_id IS NULL;
UPDATE `pmhub-workflow`.pmhub_apply SET college_name = '研发中心' WHERE college_id = 101;

-- 8. 项目/申报中的姓名快照企业化
UPDATE `pmhub-project`.pmhub_project SET leader_name = '张明' WHERE leader_name = '张同学';
UPDATE `pmhub-project`.pmhub_project SET leader_name = '李静' WHERE leader_name = '李辅导员';
UPDATE `pmhub-project`.pmhub_project SET advisor_name = '王宏' WHERE advisor_name = '王院长';
UPDATE `pmhub-project`.pmhub_project SET advisor_name = '李静' WHERE advisor_name = '李辅导员';
UPDATE `pmhub-workflow`.pmhub_apply SET leader_name = '张明' WHERE leader_name = '张同学';
UPDATE `pmhub-workflow`.pmhub_apply SET leader_name = '李静' WHERE leader_name = '李辅导员';
UPDATE `pmhub-workflow`.pmhub_apply SET advisor_name = '王宏' WHERE advisor_name = '王院长';
UPDATE `pmhub-workflow`.pmhub_apply SET advisor_name = '李静' WHERE advisor_name = '李辅导员';

-- 9. 账号昵称去校园化
UPDATE `pmhub-system`.sys_user SET nick_name = '张明' WHERE user_id = 301;
UPDATE `pmhub-system`.sys_user SET nick_name = '李静' WHERE user_id = 302;
UPDATE `pmhub-system`.sys_user SET nick_name = '王宏' WHERE user_id = 303;
UPDATE `pmhub-system`.sys_user SET nick_name = '赵磊' WHERE user_id = 304;
UPDATE `pmhub-system`.sys_user SET nick_name = '李娜' WHERE user_id = 305;
UPDATE `pmhub-system`.sys_user SET nick_name = '王强' WHERE user_id = 306;
UPDATE `pmhub-system`.sys_user SET nick_name = '赵敏' WHERE user_id = 307;
UPDATE `pmhub-system`.sys_user SET nick_name = '孙悦' WHERE user_id = 308;

-- 10. 项目分类去教育化
UPDATE `pmhub-project`.pmhub_project SET category = '业务研究' WHERE category = '教育研究';
UPDATE `pmhub-project`.pmhub_project SET category = '创新项目' WHERE category = '创新训练';
UPDATE `pmhub-project`.pmhub_project SET category = '技术攻关' WHERE category = '技术创新';
UPDATE `pmhub-project`.pmhub_project SET category = '客户服务' WHERE category = '社会服务';
UPDATE `pmhub-project`.pmhub_project SET category = '孵化项目' WHERE category = '创业训练';
UPDATE `pmhub-workflow`.pmhub_apply SET category = '业务研究' WHERE category = '教育研究';
UPDATE `pmhub-workflow`.pmhub_apply SET category = '创新项目' WHERE category = '创新训练';
UPDATE `pmhub-workflow`.pmhub_apply SET category = '技术攻关' WHERE category = '技术创新';
UPDATE `pmhub-workflow`.pmhub_apply SET category = '客户服务' WHERE category = '社会服务';
UPDATE `pmhub-workflow`.pmhub_apply SET category = '孵化项目' WHERE category = '创业训练';

-- 11. 历史文本中的校园语义
UPDATE `pmhub-project`.pmhub_project_milestone
SET college_opinion = REPLACE(REPLACE(REPLACE(REPLACE(college_opinion, '学院', '部门'), '学校', '公司'), '辅导员', '项目经理'), '长江师范', '博识智行')
WHERE college_opinion LIKE '%学院%' OR college_opinion LIKE '%学校%' OR college_opinion LIKE '%辅导员%' OR college_opinion LIKE '%长江师范%';

UPDATE `pmhub-workflow`.pmhub_notify_message
SET title = REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(title, '学院', '部门'), '学校', '公司'), '辅导员', '项目经理'), '长江师范', '博识智行'), '学生', '员工'), '指导教师', '项目主管'),
    content = REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(content, '学院', '部门'), '学校', '公司'), '辅导员', '项目经理'), '长江师范', '博识智行'), '学生', '员工'), '指导教师', '项目主管')
WHERE title LIKE '%学院%' OR title LIKE '%学校%' OR title LIKE '%辅导员%' OR title LIKE '%长江师范%' OR title LIKE '%学生%' OR content LIKE '%学院%' OR content LIKE '%学校%' OR content LIKE '%辅导员%' OR content LIKE '%长江师范%' OR content LIKE '%学生%';

UPDATE `pmhub-workflow`.pmhub_notify_template
SET title_template = REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(title_template, '学院', '部门'), '学校', '公司'), '辅导员', '项目经理'), '长江师范', '博识智行'), '学生', '员工'), '指导教师', '项目主管'),
    content_template = REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(content_template, '学院', '部门'), '学校', '公司'), '辅导员', '项目经理'), '长江师范', '博识智行'), '学生', '员工'), '指导教师', '项目主管')
WHERE title_template LIKE '%学院%' OR title_template LIKE '%学校%' OR title_template LIKE '%辅导员%' OR title_template LIKE '%长江师范%' OR title_template LIKE '%学生%' OR content_template LIKE '%学院%' OR content_template LIKE '%学校%' OR content_template LIKE '%辅导员%' OR content_template LIKE '%长江师范%' OR content_template LIKE '%学生%';

COMMIT;
