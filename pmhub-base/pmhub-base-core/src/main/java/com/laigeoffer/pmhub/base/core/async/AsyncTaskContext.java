package com.laigeoffer.pmhub.base.core.async;

import com.laigeoffer.pmhub.base.core.progress.ProgressReporter;

import java.util.HashMap;
import java.util.Map;

/**
 * 异步任务执行上下文：提供给业务 Handler 的最小执行信息。
 *
 * @author pmhub
 */
public class AsyncTaskContext {

    private String taskId;
    private Long userId;
    private String username;
    private String projectId;
    private String bizType;
    private String taskName;
    private Map<String, Object> params = new HashMap<>();
    private ProgressReporter progressReporter;

    public String getTaskId() {
        return taskId;
    }

    public void setTaskId(String taskId) {
        this.taskId = taskId;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getProjectId() {
        return projectId;
    }

    public void setProjectId(String projectId) {
        this.projectId = projectId;
    }

    public String getBizType() {
        return bizType;
    }

    public void setBizType(String bizType) {
        this.bizType = bizType;
    }

    public String getTaskName() {
        return taskName;
    }

    public void setTaskName(String taskName) {
        this.taskName = taskName;
    }

    public Map<String, Object> getParams() {
        return params;
    }

    public void setParams(Map<String, Object> params) {
        this.params = params;
    }

    public ProgressReporter getProgressReporter() {
        return progressReporter;
    }

    public void setProgressReporter(ProgressReporter progressReporter) {
        this.progressReporter = progressReporter;
    }
}