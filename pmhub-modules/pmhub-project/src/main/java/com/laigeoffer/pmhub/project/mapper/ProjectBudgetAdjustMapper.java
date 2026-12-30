package com.laigeoffer.pmhub.project.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.laigeoffer.pmhub.project.domain.ProjectBudgetAdjust;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 项目预算调整记录 Mapper。
 *
 * @author pmhub
 */
public interface ProjectBudgetAdjustMapper extends BaseMapper<ProjectBudgetAdjust> {

    /**
     * 按申报单 id 查询调整记录，加行锁读取最新已提交数据，用于并发幂等二次确认。
     *
     * @param applyId 预算申报单 id
     * @return 调整记录，不存在返回 null
     */
    @Select("select id, project_id as projectId, apply_id as applyId, apply_no as applyNo, "
            + "amount, before_budget as beforeBudget, after_budget as afterBudget, "
            + "adjust_mode as adjustMode, created_by as createdBy, created_time as createdTime "
            + "from pmhub_project_budget_adjust where apply_id = #{applyId} for update")
    ProjectBudgetAdjust selectByApplyIdForUpdate(@Param("applyId") String applyId);
}