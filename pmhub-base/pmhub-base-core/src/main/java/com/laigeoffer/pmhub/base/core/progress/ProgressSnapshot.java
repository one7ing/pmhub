package com.laigeoffer.pmhub.base.core.progress;

/**
 * 进度快照，随任务分页返回给前端。
 *
 * @author pmhub
 */
public class ProgressSnapshot {

    private long processed;
    private long total;
    private int percent;
    private String stage;
    private String stageName;

    public ProgressSnapshot() {
    }

    public ProgressSnapshot(long processed, long total, int percent, String stage, String stageName) {
        this.processed = processed;
        this.total = total;
        this.percent = percent;
        this.stage = stage;
        this.stageName = stageName;
    }

    public long getProcessed() {
        return processed;
    }

    public void setProcessed(long processed) {
        this.processed = processed;
    }

    public long getTotal() {
        return total;
    }

    public void setTotal(long total) {
        this.total = total;
    }

    public int getPercent() {
        return percent;
    }

    public void setPercent(int percent) {
        this.percent = percent;
    }

    public String getStage() {
        return stage;
    }

    public void setStage(String stage) {
        this.stage = stage;
    }

    public String getStageName() {
        return stageName;
    }

    public void setStageName(String stageName) {
        this.stageName = stageName;
    }
}