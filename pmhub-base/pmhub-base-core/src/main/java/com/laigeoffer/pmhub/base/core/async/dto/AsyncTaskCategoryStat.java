package com.laigeoffer.pmhub.base.core.async.dto;

import java.io.Serializable;

/**
 * 单个业务分类的任务统计。
 *
 * @author pmhub
 */
public class AsyncTaskCategoryStat implements Serializable {

    private static final long serialVersionUID = 1L;

    private String category;
    private String categoryName;
    private long total;
    private long running;
    private long success;
    private long failed;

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

    public long getTotal() {
        return total;
    }

    public void setTotal(long total) {
        this.total = total;
    }

    public long getRunning() {
        return running;
    }

    public void setRunning(long running) {
        this.running = running;
    }

    public long getSuccess() {
        return success;
    }

    public void setSuccess(long success) {
        this.success = success;
    }

    public long getFailed() {
        return failed;
    }

    public void setFailed(long failed) {
        this.failed = failed;
    }
}