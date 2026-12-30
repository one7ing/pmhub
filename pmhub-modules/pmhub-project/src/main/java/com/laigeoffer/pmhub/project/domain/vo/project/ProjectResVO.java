package com.laigeoffer.pmhub.project.domain.vo.project;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.laigeoffer.pmhub.project.domain.ProjectStage;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

/**
 * @author canghe
 * @date 2022-12-15 15:53
 */
public class ProjectResVO {
    /**
     * 项目id
     */
    private String projectId;
    /**
     * 项目编码
     */
    private String projectCode;
    /**
     * 项目名
     */
    private String projectName;
    /**
     * 项目预算（元），预算申报关联项目下拉展示当前预算用
     */
    private BigDecimal budget;
    /**
     * 阶段代码
     */
    private Integer stageCode;
    /**
     * 阶段名
     */
    private String stageName;
    /**
     * 状态
     */
    private Integer status;
    private String statusName;
    /**
     * 发布状态
     */
    private Integer published;
    private String publishedName;
    /**
     * 进度
     */
    private BigDecimal projectProcess;
    /**
     * 工作项总数，列表页展示用
     */
    private Integer taskCount;
    /**
     * 工作项完成率（0-100）
     */
    private Integer finishRate;
    /**
     * 项目阶段，详情页概览展示用
     */
    private List<ProjectStage> stages;
    /**
     * 用户id
     */
    private Long userId;
    private String nickName;
    /**
     * 开始时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date closeBeginTime;
    /**
     * 结束时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date closeEndTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createdTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date updatedTime;
    /**
     * 描述
     */
    private String description;
    /**
     * 封面
     */
    private String cover;
    private Boolean collected;
    /**
     * 是否开启前缀
     */
    private Integer openPrefix;
    private String prefix;
    /**
     * 是否开启前缀
     */
    private Integer autoUpdateProcess;
    /**
     * 是否开启任务私有
     */
    private Integer openTaskPrivate;
    /**
     * 是否开启消息提醒
     */
    private Integer msgNotify;

    private Integer notifyDay;

    /**
     * 申报单号：只有走「申报 → 审批 → 立项」链路的项目才有，
     * 手工建的空项目这里是 null，一眼能看出来源。
     */
    private String applyNo;
    /**
     * 所属学院
     */
    private String collegeName;
    /**
     * 项目负责人
     */
    private String leaderName;
    /**
     * 执行阶段：1 在研 / 2 中期已过 / 3 已结题 / 4 已终止。
     * <p>
     * 和 status 不是一回事：status 是开源协作模块的「未开始/进行中/已归档」，
     * 这里是我们自己的项目生命周期，列表上给用户看的是这个。
     */
    private Integer runStage;
    private String runStageName;
    /**
     * 项目是否已逾期：未结项、未终止且结束时间早于当前时间
     */
    private Boolean overdue;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date planMidTime;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date planFinishTime;

    public String getProjectId() {
        return projectId;
    }

    public void setProjectId(String projectId) {
        this.projectId = projectId;
    }

    public String getProjectCode() {
        return projectCode;
    }

    public void setProjectCode(String projectCode) {
        this.projectCode = projectCode;
    }

    public String getProjectName() {
        return projectName;
    }

    public void setProjectName(String projectName) {
        this.projectName = projectName;
    }

    public BigDecimal getBudget() {
        return budget;
    }

    public void setBudget(BigDecimal budget) {
        this.budget = budget;
    }

    public Integer getStageCode() {
        return stageCode;
    }

    public void setStageCode(Integer stageCode) {
        this.stageCode = stageCode;
    }

    public String getStageName() {
        return stageName;
    }

    public void setStageName(String stageName) {
        this.stageName = stageName;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public String getStatusName() {
        return statusName;
    }

    public void setStatusName(String statusName) {
        this.statusName = statusName;
    }

    public Integer getPublished() {
        return published;
    }

    public void setPublished(Integer published) {
        this.published = published;
    }

    public String getPublishedName() {
        return publishedName;
    }

    public void setPublishedName(String publishedName) {
        this.publishedName = publishedName;
    }

    public BigDecimal getProjectProcess() {
        return projectProcess;
    }

    public void setProjectProcess(BigDecimal projectProcess) {
        this.projectProcess = projectProcess;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getNickName() {
        return nickName;
    }

    public void setNickName(String nickName) {
        this.nickName = nickName;
    }

    public Date getCloseBeginTime() {
        return closeBeginTime;
    }

    public void setCloseBeginTime(Date closeBeginTime) {
        this.closeBeginTime = closeBeginTime;
    }

    public Date getCloseEndTime() {
        return closeEndTime;
    }

    public void setCloseEndTime(Date closeEndTime) {
        this.closeEndTime = closeEndTime;
    }

    public Date getCreatedTime() {
        return createdTime;
    }

    public void setCreatedTime(Date createdTime) {
        this.createdTime = createdTime;
    }

    public Date getUpdatedTime() {
        return updatedTime;
    }

    public void setUpdatedTime(Date updatedTime) {
        this.updatedTime = updatedTime;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getCover() {
        return cover;
    }

    public void setCover(String cover) {
        this.cover = cover;
    }

    public Boolean getCollected() {
        return collected;
    }

    public void setCollected(Boolean collected) {
        this.collected = collected;
    }

    public Integer getOpenPrefix() {
        return openPrefix;
    }

    public void setOpenPrefix(Integer openPrefix) {
        this.openPrefix = openPrefix;
    }

    public String getPrefix() {
        return prefix;
    }

    public void setPrefix(String prefix) {
        this.prefix = prefix;
    }

    public Integer getAutoUpdateProcess() {
        return autoUpdateProcess;
    }

    public void setAutoUpdateProcess(Integer autoUpdateProcess) {
        this.autoUpdateProcess = autoUpdateProcess;
    }

    public Integer getOpenTaskPrivate() {
        return openTaskPrivate;
    }

    public void setOpenTaskPrivate(Integer openTaskPrivate) {
        this.openTaskPrivate = openTaskPrivate;
    }

    public Integer getMsgNotify() {
        return msgNotify;
    }

    public void setMsgNotify(Integer msgNotify) {
        this.msgNotify = msgNotify;
    }

    public Integer getNotifyDay() {
        return notifyDay;
    }

    public void setNotifyDay(Integer notifyDay) {
        this.notifyDay = notifyDay;
    }

    public String getApplyNo() {
        return applyNo;
    }

    public void setApplyNo(String applyNo) {
        this.applyNo = applyNo;
    }

    public String getCollegeName() {
        return collegeName;
    }

    public void setCollegeName(String collegeName) {
        this.collegeName = collegeName;
    }

    public String getLeaderName() {
        return leaderName;
    }

    public void setLeaderName(String leaderName) {
        this.leaderName = leaderName;
    }

    public Integer getRunStage() {
        return runStage;
    }

    public void setRunStage(Integer runStage) {
        this.runStage = runStage;
    }

    public String getRunStageName() {
        return runStageName;
    }

    public void setRunStageName(String runStageName) {
        this.runStageName = runStageName;
    }

    public Boolean getOverdue() {
        return overdue;
    }

    public void setOverdue(Boolean overdue) {
        this.overdue = overdue;
    }

    public Date getPlanMidTime() {
        return planMidTime;
    }

    public void setPlanMidTime(Date planMidTime) {
        this.planMidTime = planMidTime;
    }

    public Integer getTaskCount() {
        return taskCount;
    }

    public void setTaskCount(Integer taskCount) {
        this.taskCount = taskCount;
    }

    public Integer getFinishRate() {
        return finishRate;
    }

    public void setFinishRate(Integer finishRate) {
        this.finishRate = finishRate;
    }

    public List<ProjectStage> getStages() {
        return stages;
    }

    public void setStages(List<ProjectStage> stages) {
        this.stages = stages;
    }

    public Date getPlanFinishTime() {
        return planFinishTime;
    }

    public void setPlanFinishTime(Date planFinishTime) {
        this.planFinishTime = planFinishTime;
    }

    /** 所属部门 id（部门筛选与展示用） */
    private Long collegeId;
    /** 实际结项时间 */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date finishTime;

    public Long getCollegeId() {
        return collegeId;
    }

    public void setCollegeId(Long collegeId) {
        this.collegeId = collegeId;
    }

    public Date getFinishTime() {
        return finishTime;
    }

    public void setFinishTime(Date finishTime) {
        this.finishTime = finishTime;
    }
}
