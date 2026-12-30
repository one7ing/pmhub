package com.laigeoffer.pmhub.monitor.alert;

import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 监控告警定时评估入口。
 * <p>
 * 默认每 30 秒执行一轮，启动后 20 秒首轮；评估异常在调度层兜底，不中断后续轮次。
 *
 * @author pmhub
 */
@Slf4j
@Component
public class MonitorAlertScheduler {

    private final MonitorAlertService alertService;

    public MonitorAlertScheduler(MonitorAlertService alertService) {
        this.alertService = alertService;
    }

    @Scheduled(
            fixedDelayString = "${pmhub.monitor.alert.evaluation-interval-ms:30000}",
            initialDelayString = "${pmhub.monitor.alert.initial-delay-ms:20000}"
    )
    public void evaluateSafely() {
        try {
            alertService.evaluate();
        } catch (Exception e) {
            log.error("[monitor-alert] 本轮评估发生未预期异常", e);
        }
    }
}