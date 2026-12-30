package com.laigeoffer.pmhub.workflow.async;

/**
 * 异步任务状态。
 *
 * @author pmhub
 */
public enum WorkflowAsyncTaskStatusEnum {
    PENDING,
    RUNNING,
    SUCCESS,
    PARTIAL,
    FAILED
}