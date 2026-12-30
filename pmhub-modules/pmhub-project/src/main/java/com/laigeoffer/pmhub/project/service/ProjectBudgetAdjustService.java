package com.laigeoffer.pmhub.project.service;

import com.laigeoffer.pmhub.project.domain.dto.ProjectBudgetAdjustDTO;
import com.laigeoffer.pmhub.project.domain.vo.project.ProjectBudgetAdjustVO;

/**
 * 项目预算调整服务。
 *
 * @author pmhub
 */
public interface ProjectBudgetAdjustService {

    /**
     * 按预算申报单对关联项目追加预算。
     * <p>
     * 幂等：同一 applyId 重复调用直接返回已有调整记录，不重复累加。
     *
     * @param dto 调整入参
     * @return 调整结果（前后金额与记录 id）
     */
    ProjectBudgetAdjustVO adjust(ProjectBudgetAdjustDTO dto);

    /**
     * 按预算申报单 id 查询落地记录，供申报详情展示。
     *
     * @param applyId 预算申报单 id
     * @return 调整记录，不存在返回 null
     */
    ProjectBudgetAdjustVO getByApplyId(String applyId);
}