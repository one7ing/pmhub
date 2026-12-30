package com.laigeoffer.pmhub.base.core.monitor.thread;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * 将 Spring 容器中的线程池注册到监控注册表。
 * <p>
 * 放在 Bean 初始化后处理，此时 ThreadPoolTaskExecutor 底层 JDK 线程池已创建，
 * 且业务设置的拒绝策略和 MDC TaskDecorator 均已生效。
 *
 * @author pmhub
 */
@Component
public class ThreadPoolMonitorBeanPostProcessor implements BeanPostProcessor {

    private final ThreadPoolMetricsRegistry registry;

    public ThreadPoolMonitorBeanPostProcessor(ThreadPoolMetricsRegistry registry) {
        this.registry = registry;
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
        if (bean instanceof ThreadPoolTaskExecutor) {
            ThreadPoolTaskExecutor taskExecutor = (ThreadPoolTaskExecutor) bean;
            ThreadPoolExecutor executor = taskExecutor.getThreadPoolExecutor();
            registry.register(beanName, executor, "COMMON");
            return bean;
        }

        if (bean instanceof ScheduledThreadPoolExecutor) {
            registry.register(beanName, (ScheduledThreadPoolExecutor) bean, "SCHEDULED");
            return bean;
        }

        if (bean instanceof ThreadPoolExecutor) {
            registry.register(beanName, (ThreadPoolExecutor) bean, "COMMON");
            return bean;
        }

        // 部分 Bean 方法返回 ExecutorService 接口，但实际对象仍是 ThreadPoolExecutor。
        if (bean instanceof ExecutorService && bean instanceof ThreadPoolExecutor) {
            registry.register(beanName, (ThreadPoolExecutor) bean, "COMMON");
        }
        return bean;
    }
}
