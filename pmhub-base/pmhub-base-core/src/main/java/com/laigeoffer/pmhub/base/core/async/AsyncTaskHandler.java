package com.laigeoffer.pmhub.base.core.async;

/**
 * 异步任务执行器 SPI：每个业务类型对应一个实现。
 *
 * @author pmhub
 */
public interface AsyncTaskHandler {

    /**
     * 默认业务类型。
     */
    String bizType();

    /**
     * 支持的业务类型集合，默认仅 {@link #bizType()}；一个执行器可覆盖支持多种类型。
     */
    default java.util.List<String> supportedBizTypes() {
        return java.util.Collections.singletonList(bizType());
    }

    /**
     * 执行业务任务，返回执行计数与结果文件 ID。
     */
    AsyncTaskExecutionResult execute(AsyncTaskContext context) throws Exception;
}