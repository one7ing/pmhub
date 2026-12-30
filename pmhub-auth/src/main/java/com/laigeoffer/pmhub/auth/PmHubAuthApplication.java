package com.laigeoffer.pmhub.auth;

import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolMetricsRegistry;
import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolMonitorBeanPostProcessor;
import com.laigeoffer.pmhub.base.security.annotation.EnablePmFeignClients;
import com.laigeoffer.pmhub.base.security.monitor.thread.InnerThreadPoolController;
import org.springframework.context.annotation.Import;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;

/**
 * @author canghe
 * @description 认证授权中心
 * @create 2024-04-23-15:00
 */
@EnablePmFeignClients
@Import({ThreadPoolMetricsRegistry.class, ThreadPoolMonitorBeanPostProcessor.class, InnerThreadPoolController.class})
@SpringBootApplication(exclude = {DataSourceAutoConfiguration.class })
public class PmHubAuthApplication {
    public static void main(String[] args) {
        SpringApplication.run(PmHubAuthApplication.class, args);
    }
}