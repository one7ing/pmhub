package com.laigeoffer.pmhub.project.landing.exception;

/**
 * 落地任务执行异常。
 * <p>
 * retryable 表示该错误是否值得自动重试：网络、临时数据库异常可重试；
 * 关联项目不存在、参数非法这类业务错误重试也不会成功，直接转人工。
 *
 * @author pmhub
 */
public class LandingTaskException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final boolean retryable;

    public LandingTaskException(String message, boolean retryable) {
        super(message);
        this.retryable = retryable;
    }

    public LandingTaskException(String message, boolean retryable, Throwable cause) {
        super(message, cause);
        this.retryable = retryable;
    }

    public boolean isRetryable() {
        return retryable;
    }
}