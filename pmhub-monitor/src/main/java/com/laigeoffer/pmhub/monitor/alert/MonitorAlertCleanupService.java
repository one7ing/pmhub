package com.laigeoffer.pmhub.monitor.alert;

import com.laigeoffer.pmhub.monitor.alert.mapper.MonitorAlertNotifyRecordMapper;
import com.laigeoffer.pmhub.monitor.alert.mapper.MonitorAlertRecordMapper;
import com.laigeoffer.pmhub.monitor.config.MonitorProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;

/**
 * 监控告警历史清理服务。
 * <p>
 * 只清理已恢复且超过保留期的记录；活动告警无论多久都不清理，
 * 先删通知记录再删告警记录，避免留下孤儿通知。
 *
 * @author pmhub
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MonitorAlertCleanupService {

    /** 单批清理条数，避免一次删除过多影响监控库。 */
    private static final int BATCH_SIZE = 500;

    /** 单次任务最多循环批数，防止异常情况下无限循环。 */
    private static final int MAX_BATCHES = 20;

    private final MonitorAlertRecordMapper recordMapper;
    private final MonitorAlertNotifyRecordMapper notifyMapper;
    private final MonitorProperties properties;

    /**
     * 清理超过保留期的已恢复告警及其通知记录。
     *
     * @return 实际删除的告警条数
     */
    @Transactional(rollbackFor = Exception.class)
    public int cleanupExpired() {
        // 保留天数至少为 1，避免配置成 0 或负数把刚恢复的记录立刻删掉
        int retainDays = Math.max(1, properties.getAlert().getHistoryRetainDays());
        Date before = Date.from(LocalDateTime.now().minusDays(retainDays)
                .atZone(ZoneId.systemDefault()).toInstant());
        int totalDeleted = 0;
        for (int batch = 0; batch < MAX_BATCHES; batch++) {
            // 每批只查已恢复且恢复时间早于截止时间的告警
            List<Long> ids = recordMapper.selectRecoveredIdsBefore(before, BATCH_SIZE);
            if (ids == null || ids.isEmpty()) {
                break;
            }
            // 先删关联通知记录，再删告警记录，保证不会留下孤立通知
            notifyMapper.deleteByAlertIds(ids);
            int deleted = recordMapper.deleteBatchIds(ids);
            totalDeleted += deleted;
            // 不足一批说明已经清理完，提前结束
            if (ids.size() < BATCH_SIZE) {
                break;
            }
        }
        if (totalDeleted > 0) {
            log.info("[monitor-alert] 清理超过 {} 天的历史告警 {} 条", retainDays, totalDeleted);
        }
        return totalDeleted;
    }
}