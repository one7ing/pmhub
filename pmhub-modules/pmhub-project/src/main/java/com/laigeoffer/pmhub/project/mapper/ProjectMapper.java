package com.laigeoffer.pmhub.project.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.laigeoffer.pmhub.project.domain.vo.project.ProjectReqVO;
import com.laigeoffer.pmhub.project.domain.vo.project.ProjectResVO;
import com.laigeoffer.pmhub.project.domain.vo.project.ProjectVO;
import com.laigeoffer.pmhub.project.domain.Project;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;

/**
 * @author canghe
 * @date 2022-12-12 14:27
 */
public interface ProjectMapper extends BaseMapper<Project> {

    List<ProjectVO> queryMyProjectList(@Param("userId") Long userId);

    /**
     * 按 id 锁定项目行，供预算调整事务串行计算预算。
     *
     * @param id 项目 id
     * @return 项目实体，不存在返回 null
     */
    Project selectByIdForUpdate(@Param("id") String id);

    List<ProjectResVO> recycleProjectList();
    ProjectResVO detail(@Param("projectId") String projectId);

    /**
     * 我的项目列表。
     * <p>
     * 只按 SELF 取："我的项目"是个人视图，不跟着角色的数据范围放大，
     * 范围视图看台账。scopeType 保留成参数是为了 SQL 片段能复用。
     */
    List<ProjectResVO> selectMyProjectList(@Param("data") ProjectReqVO projectReqVO,
                                           @Param("userId") Long userId,
                                           @Param("scopeType") String scopeType);

    /**
     * 项目视图计数（全部/进行中/已结项/已终止），过滤条件同 {@link #selectMyProjectList} 但忽略 runStage。
     */
    List<java.util.Map<String, Object>> countStageCounts(@Param("data") ProjectReqVO projectReqVO,
                                                         @Param("userId") Long userId,
                                                         @Param("scopeType") String scopeType);
    List<ProjectResVO> selectMyCollectProjectList(@Param("data") ProjectReqVO projectReqVO, @Param("userId") Long userId);

    /**
     * 项目级到期统计：已逾期项目数、近 3 天到期项目数。
     * 复用我的项目数据范围与公共筛选条件，口径与项目列表 deadlineStatus 筛选保持一致。
     */
    java.util.Map<String, Object> countProjectDeadlineStats(@Param("data") ProjectReqVO projectReqVO,
                                                            @Param("userId") Long userId,
                                                            @Param("scopeType") String scopeType);

    /**
     * 项目台账汇总查询。
     * <p>
     * 行内直接带出已支出（子查询 SUM）与项目基本信息，工作项完成数由服务层批量补齐。
     *
     * @param keyword   项目名/编号模糊
     * @param runStage  视图筛选：1 进行中（含历史 2）、3 已结项、9 已终止、null 全部
     * @param scopeType ALL / COLLEGE / SELF，数据范围
     * @param userId    当前用户
     * @param scopeDeptIds COLLEGE 范围下生效部门集合
     */
    List<com.laigeoffer.pmhub.project.domain.vo.ledger.LedgerItemVO> selectLedger(
            @Param("keyword") String keyword,
            @Param("runStage") Integer runStage,
            @Param("leaderName") String leaderName,
            @Param("filterCollegeId") Long filterCollegeId,
            @Param("scopeType") String scopeType,
            @Param("userId") Long userId,
            @Param("scopeDeptIds") Collection<Long> scopeDeptIds);

    /**
     * 预算汇总：按项目聚合预算与已支出，供预算经费页 KPI 与汇总表使用。
     *
     * @param keyword          项目名/编号模糊
     * @param filterCollegeId  部门筛选，可空
     * @param scopeType        ALL / COLLEGE / SELF，数据范围
     * @param userId           当前用户
     * @param collegeId        当前用户所在部门，COLLEGE 范围用
     */
    List<com.laigeoffer.pmhub.project.domain.vo.budget.BudgetProjectVO> selectBudgetSummary(
            @Param("keyword") String keyword,
            @Param("filterCollegeId") Long filterCollegeId,
            @Param("scopeType") String scopeType,
            @Param("userId") Long userId,
            @Param("scopeDeptIds") Collection<Long> scopeDeptIds);
}
