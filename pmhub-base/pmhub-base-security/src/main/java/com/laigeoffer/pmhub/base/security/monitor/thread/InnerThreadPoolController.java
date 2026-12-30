package com.laigeoffer.pmhub.base.security.monitor.thread;

import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolMetricVO;
import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolMetricsRegistry;
import com.laigeoffer.pmhub.base.security.annotation.InnerAuth;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 供 monitor 聚合调用的本实例线程池指标接口。
 *
 * @author pmhub
 */
@RestController
@RequestMapping({
        "/inner/monitor/thread-pools",
        "/{servicePrefix}/inner/monitor/thread-pools"
})
public class InnerThreadPoolController {

    private final ThreadPoolMetricsRegistry registry;

    public InnerThreadPoolController(ThreadPoolMetricsRegistry registry) {
        this.registry = registry;
    }

    @InnerAuth
    @GetMapping
    public R<List<ThreadPoolMetricVO>> threadPools() {
        return R.ok(registry.snapshot());
    }
}
