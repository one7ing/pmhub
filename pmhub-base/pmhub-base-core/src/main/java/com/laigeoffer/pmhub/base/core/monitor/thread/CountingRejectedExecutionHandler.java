package com.laigeoffer.pmhub.base.core.monitor.thread;

import java.util.concurrent.RejectedExecutionHandler;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 拒绝次数计数装饰器。
 * <p>
 * 只增加计数，随后仍调用原始拒绝策略，不改变 CallerRuns、丢弃并补偿等业务语义。
 *
 * @author pmhub
 */
public class CountingRejectedExecutionHandler implements RejectedExecutionHandler {

    private final RejectedExecutionHandler delegate;

    private final AtomicLong rejectionCount = new AtomicLong(0);

    public CountingRejectedExecutionHandler(RejectedExecutionHandler delegate) {
        if (delegate == null) {
            throw new IllegalArgumentException("原始拒绝策略不能为空");
        }
        this.delegate = delegate;
    }

    @Override
    public void rejectedExecution(Runnable r, ThreadPoolExecutor executor) {
        rejectionCount.incrementAndGet();
        delegate.rejectedExecution(r, executor);
    }

    public long getRejectionCount() {
        return rejectionCount.get();
    }

    public RejectedExecutionHandler getDelegate() {
        return delegate;
    }
}
