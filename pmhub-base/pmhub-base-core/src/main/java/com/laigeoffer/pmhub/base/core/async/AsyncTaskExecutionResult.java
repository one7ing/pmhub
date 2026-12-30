package com.laigeoffer.pmhub.base.core.async;

/**
 * 异步任务执行结果。
 *
 * @author pmhub
 */
public class AsyncTaskExecutionResult {

    private int totalCount;
    private int successCount;
    private int failCount;
    private String resultFileId;
    private String errorFileId;
    private String errorMessage;
    /** 可选：强制指定终态，为空时由引擎按成功/失败计数推断 */
    private String finalStatus;

    public AsyncTaskExecutionResult() {
    }

    public AsyncTaskExecutionResult(int totalCount, int successCount, int failCount,
                                    String resultFileId, String errorFileId, String errorMessage) {
        this.totalCount = totalCount;
        this.successCount = successCount;
        this.failCount = failCount;
        this.resultFileId = resultFileId;
        this.errorFileId = errorFileId;
        this.errorMessage = errorMessage;
    }

    /**
     * 导出成功结果。
     */
    public static AsyncTaskExecutionResult exportSuccess(String fileId, int total) {
        return new AsyncTaskExecutionResult(total, total, 0, fileId, null, null);
    }

    public int getTotalCount() {
        return totalCount;
    }

    public void setTotalCount(int totalCount) {
        this.totalCount = totalCount;
    }

    public int getSuccessCount() {
        return successCount;
    }

    public void setSuccessCount(int successCount) {
        this.successCount = successCount;
    }

    public int getFailCount() {
        return failCount;
    }

    public void setFailCount(int failCount) {
        this.failCount = failCount;
    }

    public String getResultFileId() {
        return resultFileId;
    }

    public void setResultFileId(String resultFileId) {
        this.resultFileId = resultFileId;
    }

    public String getErrorFileId() {
        return errorFileId;
    }

    public void setErrorFileId(String errorFileId) {
        this.errorFileId = errorFileId;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public String getFinalStatus() {
        return finalStatus;
    }

    public void setFinalStatus(String finalStatus) {
        this.finalStatus = finalStatus;
    }
}