package com.laigeoffer.pmhub.base.core.async.dto;

import com.laigeoffer.pmhub.base.core.progress.ProgressSnapshot;

import java.io.Serializable;
import java.util.Date;

/**
 * 任务中心聚合展示项（三服务统一返回结构）。
 *
 * @author pmhub
 */
public class AsyncTaskInnerItem implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;
    private String source;
    private String category;
    private String categoryName;
    private String bizType;
    private String taskName;
    private String status;
    private String statusName;
    private Integer totalCount;
    private Integer successCount;
    private Integer failCount;
    private String errorMessage;
    private Date createTime;
    private Date finishTime;
    private Date resultExpireTime;
    private Integer destroyed;
    private Boolean canDelete;
    private ProgressSnapshot progress;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getCategoryName() {
        return categoryName;
    }

    public void setCategoryName(String categoryName) {
        this.categoryName = categoryName;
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

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getStatusName() {
        return statusName;
    }

    public void setStatusName(String statusName) {
        this.statusName = statusName;
    }

    public Integer getTotalCount() {
        return totalCount;
    }

    public void setTotalCount(Integer totalCount) {
        this.totalCount = totalCount;
    }

    public Integer getSuccessCount() {
        return successCount;
    }

    public void setSuccessCount(Integer successCount) {
        this.successCount = successCount;
    }

    public Integer getFailCount() {
        return failCount;
    }

    public void setFailCount(Integer failCount) {
        this.failCount = failCount;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public Date getCreateTime() {
        return createTime;
    }

    public void setCreateTime(Date createTime) {
        this.createTime = createTime;
    }

    public Date getFinishTime() {
        return finishTime;
    }

    public void setFinishTime(Date finishTime) {
        this.finishTime = finishTime;
    }

    public Date getResultExpireTime() {
        return resultExpireTime;
    }

    public void setResultExpireTime(Date resultExpireTime) {
        this.resultExpireTime = resultExpireTime;
    }

    public Integer getDestroyed() {
        return destroyed;
    }

    public void setDestroyed(Integer destroyed) {
        this.destroyed = destroyed;
    }

    public Boolean getCanDelete() {
        return canDelete;
    }

    public void setCanDelete(Boolean canDelete) {
        this.canDelete = canDelete;
    }

    public ProgressSnapshot getProgress() {
        return progress;
    }

    public void setProgress(ProgressSnapshot progress) {
        this.progress = progress;
    }
}