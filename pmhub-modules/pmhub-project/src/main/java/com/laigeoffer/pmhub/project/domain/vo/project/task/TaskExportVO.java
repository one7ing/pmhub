package com.laigeoffer.pmhub.project.domain.vo.project.task;


import com.alibaba.excel.annotation.ExcelIgnore;
import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.format.DateTimeFormat;
import com.laigeoffer.pmhub.base.core.annotation.Excel;

import java.util.Date;

/**
 * @author canghe
 * @date 2022-12-22 09:20
 */
public class TaskExportVO {

    @Excel(name = "任务名称")
    @ExcelProperty(value = "任务名称", index = 0)
    private String taskName;

    @Excel(name = "所属项目")
    @ExcelProperty(value = "所属项目", index = 1)
    private String projectName;

    @Excel(name = "所处阶段")
    @ExcelProperty(value = "所处阶段", index = 2)
    private String stageName;

    @Excel(name = "执行人")
    @ExcelProperty(value = "执行人", index = 3)
    private String executor;

    @ExcelIgnore
    private Integer status;

    @ExcelIgnore
    private Integer executeStatus;

    @ExcelIgnore
    private Integer taskPriority;

    @Excel(name = "执行状态")
    @ExcelProperty(value = "执行状态", index = 4)
    private String executeStatusName;

    @Excel(name = "任务状态")
    @ExcelProperty(value = "任务状态", index = 5)
    private String statusName;

    @Excel(name = "优先级")
    @ExcelProperty(value = "优先级", index = 6)
    private String taskPriorityName;

    @Excel(name = "创建人")
    @ExcelProperty(value = "创建人", index = 7)
    private String createdBy;

    @Excel(name = "创建时间", width = 30, dateFormat = "yyyy-MM-dd HH:mm:ss", type = Excel.Type.EXPORT)
    @ExcelProperty(value = "创建时间", index = 8)
    @DateTimeFormat("yyyy-MM-dd HH:mm:ss")
    private Date createdTime;

    @ExcelIgnore
    private Long userId;

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }





    public String getTaskName() {
        return taskName;
    }

    public void setTaskName(String taskName) {
        this.taskName = taskName;
    }

    public String getProjectName() {
        return projectName;
    }

    public void setProjectName(String projectName) {
        this.projectName = projectName;
    }

    public String getStageName() {
        return stageName;
    }

    public void setStageName(String stageName) {
        this.stageName = stageName;
    }

    public String getExecutor() {
        return executor;
    }

    public void setExecutor(String executor) {
        this.executor = executor;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public Integer getExecuteStatus() {
        return executeStatus;
    }

    public void setExecuteStatus(Integer executeStatus) {
        this.executeStatus = executeStatus;
    }

    public Integer getTaskPriority() {
        return taskPriority;
    }

    public void setTaskPriority(Integer taskPriority) {
        this.taskPriority = taskPriority;
    }

    public String getExecuteStatusName() {
        return executeStatusName;
    }

    public void setExecuteStatusName(String executeStatusName) {
        this.executeStatusName = executeStatusName;
    }

    public String getStatusName() {
        return statusName;
    }

    public void setStatusName(String statusName) {
        this.statusName = statusName;
    }

    public String getTaskPriorityName() {
        return taskPriorityName;
    }

    public void setTaskPriorityName(String taskPriorityName) {
        this.taskPriorityName = taskPriorityName;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public Date getCreatedTime() {
        return createdTime;
    }

    public void setCreatedTime(Date createdTime) {
        this.createdTime = createdTime;
    }
}
