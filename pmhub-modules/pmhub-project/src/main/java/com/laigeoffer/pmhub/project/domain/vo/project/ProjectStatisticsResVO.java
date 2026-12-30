package com.laigeoffer.pmhub.project.domain.vo.project;

import com.laigeoffer.pmhub.project.domain.vo.project.task.TaskStatisticsVO;

import java.util.List;

/**
 * @author canghe
 * @date 2022-12-14 14:16
 */
public class ProjectStatisticsResVO {
    /**
     * 项目数
     */
    private Long projectNum;
    /**
     * 任务数
     */
    private Long taskNum;
    /**
     * 今日任务数
     */
    private Long todayTaskNum;
    /**
     * 已逾期任务数
     *
     * @deprecated 工作项已不再维护截止时间，统一使用项目级 {@link #overdueProjectNum}
     */
    @Deprecated
    private Long overdueTaskNum;
    /**
     * 近 3 天到期项目数
     */
    private Long dueSoonProjectNum;
    /**
     * 已逾期项目数
     */
    private Long overdueProjectNum;
    /**
     * 项目排行
     */
    private List<ProjectRankVO> projectRankVOList;
    /**
     * 任务统计
     */
    private List<TaskStatisticsVO> taskStatisticsVOList;

    public Long getProjectNum() {
        return projectNum;
    }

    public void setProjectNum(Long projectNum) {
        this.projectNum = projectNum;
    }

    public Long getTaskNum() {
        return taskNum;
    }

    public void setTaskNum(Long taskNum) {
        this.taskNum = taskNum;
    }

    public Long getTodayTaskNum() {
        return todayTaskNum;
    }

    public void setTodayTaskNum(Long todayTaskNum) {
        this.todayTaskNum = todayTaskNum;
    }

    /**
     * @deprecated 工作项逾期统计已下线，仅保留字段兼容旧响应
     */
    @Deprecated
    public Long getOverdueTaskNum() {
        return overdueTaskNum;
    }

    /**
     * @deprecated 工作项逾期统计已下线，仅保留字段兼容旧响应
     */
    @Deprecated
    public void setOverdueTaskNum(Long overdueTaskNum) {
        this.overdueTaskNum = overdueTaskNum;
    }

    public Long getDueSoonProjectNum() {
        return dueSoonProjectNum;
    }

    public void setDueSoonProjectNum(Long dueSoonProjectNum) {
        this.dueSoonProjectNum = dueSoonProjectNum;
    }

    public Long getOverdueProjectNum() {
        return overdueProjectNum;
    }

    public void setOverdueProjectNum(Long overdueProjectNum) {
        this.overdueProjectNum = overdueProjectNum;
    }

    public List<ProjectRankVO> getProjectRankVOList() {
        return projectRankVOList;
    }

    public void setProjectRankVOList(List<ProjectRankVO> projectRankVOList) {
        this.projectRankVOList = projectRankVOList;
    }

    public List<TaskStatisticsVO> getTaskStatisticsVOList() {
        return taskStatisticsVOList;
    }

    public void setTaskStatisticsVOList(List<TaskStatisticsVO> taskStatisticsVOList) {
        this.taskStatisticsVOList = taskStatisticsVOList;
    }
}
