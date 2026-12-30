package com.laigeoffer.pmhub.monitor.alert;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 监控告警历史清理定时任务。
 * <p>
 * 每天 03:40 执行一次，清理超过保留期的已恢复告警。
 *
 * @author pmhub
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MonitorAlertCleanupJob {

    private final MonitorAlertCleanupService cleanupService;

    /** 每日 03:40 清理过期历史告警，失败只记日志不影响其他任务。 */
    @Scheduled(cron = "0 40 3 * * ?")
    public void cleanup() {
        try {
            cleanupService.cleanupExpired();
        } catch (Exception e) {
            log.warn("[monitor-alert] 历史告警清理任务执行失败: {}", e.getMessage());
        }
    }
}