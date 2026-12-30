package com.laigeoffer.pmhub.base.core.async.dto;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 当前用户任务汇总（含按业务分类统计）。
 *
 * @author pmhub
 */
public class AsyncTaskSummary implements Serializable {

    private static final long serialVersionUID = 1L;

    private long total;
    private long running;
    private long success;
    private long failed;
    private List<AsyncTaskCategoryStat> byCategory = new ArrayList<>();
    /** 汇总时不可用的来源服务（仅 system 聚合返回时有值） */
    private List<String> degradedSources = new ArrayList<>();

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

    public List<AsyncTaskCategoryStat> getByCategory() {
        return byCategory;
    }

    public void setByCategory(List<AsyncTaskCategoryStat> byCategory) {
        this.byCategory = byCategory;
    }

    public List<String> getDegradedSources() {
        return degradedSources;
    }

    public void setDegradedSources(List<String> degradedSources) {
        this.degradedSources = degradedSources;
    }
}