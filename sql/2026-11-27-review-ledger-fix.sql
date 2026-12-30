-- 2026-11-27 评审指标企业化 + 项目台账基础信息补全
-- 仅数据层修正，可重复执行（幂等）。

-- 1) 评审指标：企业口径名称/说明，权重合计 100（按占比折算，满分统一 100 分制）
UPDATE `pmhub-project`.pmhub_review_item
SET item_name = '业务价值', weight = 30.00, sort_no = 1,
    item_desc = '是否对准真实业务痛点，效率或成本收益能否量化'
WHERE id = 'RI001';

UPDATE `pmhub-project`.pmhub_review_item
SET item_name = '方案可行性', weight = 30.00, sort_no = 2,
    item_desc = '技术路线、架构选型与实施计划是否可落地，风险是否有预案'
WHERE id = 'RI002';

UPDATE `pmhub-project`.pmhub_review_item
SET item_name = '交付质量与创新', weight = 25.00, sort_no = 3,
    item_desc = '交付物完整度与可复用性，是否有可推广的创新点'
WHERE id = 'RI003';

UPDATE `pmhub-project`.pmhub_review_item
SET item_name = '材料规范性', weight = 15.00, sort_no = 4,
    item_desc = '立项/变更/验收材料齐全，预算与工时记录口径一致'
WHERE id = 'RI004';

-- 2) 项目台账基础信息：补齐承担部门、项目类型、指导主管、项目预算
UPDATE `pmhub-project`.pmhub_project SET college_name='研发中心', category='研发类', advisor_name='张主管', budget=200000.00
WHERE id = 'e8b0b14d9f02b4081ca67a8f8b37ed35';

UPDATE `pmhub-project`.pmhub_project SET college_name='研发中心', category='研发类', advisor_name='张主管', budget=120000.00
WHERE id = 'p-1001';

UPDATE `pmhub-project`.pmhub_project SET college_name='研发中心', category='技改类', advisor_name='李总', budget=80000.00
WHERE id = 'p-1002';

UPDATE `pmhub-project`.pmhub_project SET college_name='研发中心', category='技改类', advisor_name='张主管', budget=60000.00
WHERE id = 'p-1003';

UPDATE `pmhub-project`.pmhub_project SET college_name='产品中心', category='运营类', advisor_name='周总', budget=45000.00
WHERE id = 'p-1004';

UPDATE `pmhub-project`.pmhub_project SET college_name='运维中心', category='技改类', advisor_name='钱总', budget=70000.00
WHERE id = 'p-1005';

UPDATE `pmhub-project`.pmhub_project SET college_name='交付中心', category='运营类', advisor_name='王总监', budget=50000.00
WHERE id = 'p-1006';

UPDATE `pmhub-project`.pmhub_project SET college_name='市场中心', category='研发类', advisor_name='郑总', budget=55000.00
WHERE id = 'p-1007';

UPDATE `pmhub-project`.pmhub_project SET college_name='交付中心', category='运营类', advisor_name='王总监', budget=30000.00
WHERE id = 'p-1008';

-- 3) 项目简介：补写真实简介，并清理残留的校园口径
UPDATE `pmhub-project`.pmhub_project
SET description = '面向研发与交付团队的项目全生命周期管理平台，覆盖立项申报、任务排期、成果验收与预算执行，目标是把跨部门协同与过程留痕收敛到同一套台账。'
WHERE id = 'e8b0b14d9f02b4081ca67a8f8b37ed35';

UPDATE `pmhub-project`.pmhub_project
SET description = '为客服与交付团队提供知识库与工单自动分派能力，因外部供应商合作终止，项目已于 2026 年 3 月按流程终止并完成结项归档。'
WHERE id = 'p-1006';

UPDATE `pmhub-project`.pmhub_project
SET description = '抽取业务知识要素构建运营素材图谱，为市场与运营人员提供素材检索与组合推荐，减少重复制图与文案返工。'
WHERE id = 'p-1007';

UPDATE `pmhub-project`.pmhub_project
SET description = '面向园区与办公场景的物资循环领用平台，上线以来完成 1.8 万件物资流转，累计碳积分 42 万分，支撑绿色办公考核。'
WHERE id = 'p-1008';