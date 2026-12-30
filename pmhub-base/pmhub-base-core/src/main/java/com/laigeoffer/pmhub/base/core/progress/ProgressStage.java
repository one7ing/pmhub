package com.laigeoffer.pmhub.base.core.progress;

/**
 * 任务进度阶段编码。
 *
 * @author pmhub
 */
public final class ProgressStage {

    private ProgressStage() {
    }

    public static final String QUEUED = "QUEUED";
    public static final String PROCESSING = "PROCESSING";
    public static final String MERGING = "MERGING";
    public static final String DONE = "DONE";
    public static final String FAILED = "FAILED";

    /**
     * 阶段中文名。
     */
    public static String stageName(String stage) {
        if (QUEUED.equals(stage)) {
            return "排队中";
        }
        if (PROCESSING.equals(stage)) {
            return "处理中";
        }
        if (MERGING.equals(stage)) {
            return "生成文件";
        }
        if (DONE.equals(stage)) {
            return "已完成";
        }
        if (FAILED.equals(stage)) {
            return "失败";
        }
        return stage == null ? "" : stage;
    }
}