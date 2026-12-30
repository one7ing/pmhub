package com.laigeoffer.pmhub.base.core.progress;

/**
 * 异步任务进度上报与查询抽象。
 *
 * @author pmhub
 */
public interface ProgressReporter {

    /**
     * 初始化任务进度：清空旧位图并设置总处理单元数。
     */
    void init(String taskId, long totalUnits);

    /**
     * 设置总处理单元数（导入等无法提前预估总量的场景在处理过程中补齐）。
     */
    void setTotal(String taskId, long totalUnits);

    /**
     * 标记第 index 个处理单元完成（从 0 开始）。
     */
    void mark(String taskId, long index);

    /**
     * 批量标记 [start, start + count) 区间完成。
     */
    void markRange(String taskId, long start, long count);

    /**
     * 设置阶段。
     */
    void setStage(String taskId, String stage);

    /**
     * 查询进度快照，不存在时返回 QUEUED / 0%。
     */
    ProgressSnapshot snapshot(String taskId);

    /**
     * 清除任务进度。
     */
    void clear(String taskId);
}