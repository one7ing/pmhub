package com.laigeoffer.pmhub.project.domain.vo.project;

/**
 * @author canghe
 * @date 2022-12-09 17:18
 */
public class ProjectReqVO {
    /**
     * 页码
     */
    private Integer pageNum;
    /**
     * 页数
     */
    private Integer pageSize;
    /**
     * recycle collect archive my
     */

    private String type;
    /**
     * 项目id
     */
    private String projectId;
    /**
     * 关键词
     */
    private String keyword;
    /**
     * 阶段编码
     */
    private Integer stageCode;
    /**
     * 状态
     */
    private Integer status;
    /**
     * 是否发布
     */
    private Integer published;
    /**
     * 开始时间
     */
    private String closeBeginTime;
    /**
     * 结束时间
     */
    private String closeEndTime;
    /**
     * 执行阶段：1 进行中(含历史 2) / 3 已结项 / 9 已终止
     */
    private Integer runStage;
    /**
     * 负责人姓名模糊筛选
     */
    private String leaderName;
    /**
     * 所属部门筛选
     */
    private Long collegeId;
    /**
     * 排序字段：createdTime(默认) / closeEndTime / runStage / projectName
     */
    private String sortField;
    /**
     * 排序方向：desc(默认) / asc
     */
    private String sortOrder;
    /**
     * 到期状态筛选：overdue 已逾期 / dueSoon 近 3 天到期
     */
    private String deadlineStatus;

    public String getLeaderName() {
        return leaderName;
    }

    public void setLeaderName(String leaderName) {
        this.leaderName = leaderName;
    }

    public Long getCollegeId() {
        return collegeId;
    }

    public void setCollegeId(Long collegeId) {
        this.collegeId = collegeId;
    }

    public String getSortField() {
        return sortField;
    }

    public void setSortField(String sortField) {
        this.sortField = sortField;
    }

    public String getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(String sortOrder) {
        this.sortOrder = sortOrder;
    }

    public String getDeadlineStatus() {
        return deadlineStatus;
    }

    public void setDeadlineStatus(String deadlineStatus) {
        this.deadlineStatus = deadlineStatus;
    }

    public Integer getRunStage() {
        return runStage;
    }

    public void setRunStage(Integer runStage) {
        this.runStage = runStage;
    }

    public Integer getPageNum() {
        return pageNum;
    }

    public void setPageNum(Integer pageNum) {
        this.pageNum = pageNum;
    }

    public Integer getPageSize() {
        return pageSize;
    }

    public void setPageSize(Integer pageSize) {
        this.pageSize = pageSize;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getProjectId() {
        return projectId;
    }

    public void setProjectId(String projectId) {
        this.projectId = projectId;
    }

    public String getKeyword() {
        return keyword;
    }

    public void setKeyword(String keyword) {
        this.keyword = keyword;
    }

    public Integer getStageCode() {
        return stageCode;
    }

    public void setStageCode(Integer stageCode) {
        this.stageCode = stageCode;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public Integer getPublished() {
        return published;
    }

    public void setPublished(Integer published) {
        this.published = published;
    }

    public String getCloseBeginTime() {
        return closeBeginTime;
    }

    public void setCloseBeginTime(String closeBeginTime) {
        this.closeBeginTime = closeBeginTime;
    }

    public String getCloseEndTime() {
        return closeEndTime;
    }

    public void setCloseEndTime(String closeEndTime) {
        this.closeEndTime = closeEndTime;
    }

    }
