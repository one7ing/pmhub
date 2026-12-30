package com.laigeoffer.pmhub.project.domain.vo.project.task;


import com.alibaba.excel.annotation.ExcelProperty;
import com.laigeoffer.pmhub.base.core.annotation.Excel;

/**
 * 任务导入 Excel 模型。
 *
 * @author canghe
 * @date 2022-12-26 14:58
 */
public class TaskExcelVO {
    @Excel(name = "项目编码(必填)", prompt = "填写项目设置中的项目编码，例如 MH2026")
    @ExcelProperty(value = "项目编码(必填)", index = 0)
    private String projectCode;

    @Excel(name = "任务名称(必填)", prompt = "不能为空，长度不超过 100 个字符")
    @ExcelProperty(value = "任务名称(必填)", index = 1)
    private String taskName;

    @Excel(name = "优先级(必填)", combo = {"0", "1", "2", "3", "4"}, prompt = "0=最高，1=较高，2=普通，3=较低，4=最低")
    @ExcelProperty(value = "优先级(必填)", index = 2)
    private String taskPriority;

    @Excel(name = "执行人(必填)", prompt = "填写系统登录账号，且必须是该项目成员")
    @ExcelProperty(value = "执行人(必填)", index = 3)
    private String username;

    @Excel(name = "开始时间", prompt = "格式：yyyy-MM-dd 或 yyyy-MM-dd HH:mm:ss")
    @ExcelProperty(value = "开始时间", index = 4)
    private String beginTime;

    @Excel(name = "结束时间", prompt = "格式：yyyy-MM-dd 或 yyyy-MM-dd HH:mm:ss")
    @ExcelProperty(value = "结束时间", index = 5)
    private String endTime;

    @Excel(name = "截止时间", prompt = "格式：yyyy-MM-dd 或 yyyy-MM-dd HH:mm:ss")
    @ExcelProperty(value = "截止时间", index = 6)
    private String closeTime;

    public String getProjectCode() {
        return projectCode;
    }

    public void setProjectCode(String projectCode) {
        this.projectCode = projectCode;
    }

    public String getTaskName() {
        return taskName;
    }

    public void setTaskName(String taskName) {
        this.taskName = taskName;
    }

    public String getTaskPriority() {
        return taskPriority;
    }

    public void setTaskPriority(String taskPriority) {
        this.taskPriority = taskPriority;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getBeginTime() {
        return beginTime;
    }

    public void setBeginTime(String beginTime) {
        this.beginTime = beginTime;
    }

    public String getEndTime() {
        return endTime;
    }

    public void setEndTime(String endTime) {
        this.endTime = endTime;
    }

    public String getCloseTime() {
        return closeTime;
    }

    public void setCloseTime(String closeTime) {
        this.closeTime = closeTime;
    }
}
