package com.laigeoffer.pmhub.monitor.alert;

import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolMetricVO;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.monitor.alert.channel.AlertDispatcher;
import com.laigeoffer.pmhub.monitor.alert.domain.MonitorAlertRecord;
import com.laigeoffer.pmhub.monitor.alert.mapper.MonitorAlertRecordMapper;
import com.laigeoffer.pmhub.monitor.config.MonitorProperties;
import com.laigeoffer.pmhub.monitor.instance.InstanceRef;
import com.laigeoffer.pmhub.monitor.instance.MonitorInstanceService;
import com.laigeoffer.pmhub.monitor.instance.dto.RuntimeDTO;
import com.laigeoffer.pmhub.monitor.threadpools.MonitorThreadPoolService;
import com.laigeoffer.pmhub.monitor.threadpools.dto.ThreadPoolInstanceVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 监控阈值评估与告警生命周期服务。
 * <p>
 * 只评估四条规则：实例离线/健康检查失败、堆内存使用率过高、线程池队列水位过高、
 * 线程池拒绝次数增长。告警记录持久化到 pmhub_monitor，活动态用 alert_key 唯一去重；
 * 新告警立即发送，活动告警刷新状态并交给分发器按静默期提醒，恢复后停止通知。
 * <p>
 * 连续命中次数与拒绝次数基线只保存在内存：monitor 重启后连续次数重新累计，
 * 拒绝增长首轮只建立基线，不会误报；已持久化的活动告警仍按本轮采集结果对账。
 *
 * @author pmhub
 */
@Slf4j
@Service
public class MonitorAlertService {

    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_RECOVERED = "RECOVERED";
    private static final String HANDLE_UNACKNOWLEDGED = "UNACKNOWLEDGED";
    private static final String HANDLE_RECOVERED = "RECOVERED";

    private static final String LEVEL_URGENT = "URGENT";
    private static final String LEVEL_ATTENTION = "ATTENTION";

    private static final String SOURCE_SERVICE = "SERVICE";
    private static final String SOURCE_HEAP = "HEAP";
    private static final String SOURCE_THREAD_POOL = "THREAD_POOL";

    private static final String METRIC_INSTANCE_OFFLINE = "instance-offline";
    private static final String METRIC_HEAP_HIGH = "heap-high";
    private static final String METRIC_POOL_QUEUE_HIGH = "pool-queue-high";
    private static final String METRIC_POOL_REJECTION_GROWTH = "pool-rejection-growth";

    private static final String NAME_INSTANCE_OFFLINE = "实例离线或健康检查失败";
    private static final String NAME_HEAP_HIGH = "堆内存使用率过高";
    private static final String NAME_POOL_QUEUE_HIGH = "线程池队列水位过高";
    private static final String NAME_POOL_REJECTION_GROWTH = "线程池拒绝次数增长";

    private static final String SERVICE_LEVEL_INSTANCE_KEY = "__service__";
    private static final String UNNAMED_POOL = "未命名线程池";
    private static final String HEALTH_UP = "up";
    private static final String HEALTH_DOWN = "down";
    private static final String HEALTH_OFFLINE = "offline";
    private static final String HEALTH_UNKNOWN = "unknown";

    /** 实例离线规则连续命中次数：首轮采集异常不直接告警，避免网络抖动误报。 */
    private static final int OFFLINE_CONSECUTIVE_TIMES = 2;

    private static final Map<String, String> SERVICE_DISPLAY_NAMES = new HashMap<>();

    static {
        SERVICE_DISPLAY_NAMES.put("pmhub-gateway", "网关");
        SERVICE_DISPLAY_NAMES.put("pmhub-auth", "认证服务");
        SERVICE_DISPLAY_NAMES.put("pmhub-system", "系统管理");
        SERVICE_DISPLAY_NAMES.put("pmhub-project", "项目管理");
        SERVICE_DISPLAY_NAMES.put("pmhub-workflow", "审批流程");
        SERVICE_DISPLAY_NAMES.put("pmhub-monitor", "监控服务");
    }

    private final MonitorProperties properties;
    private final MonitorInstanceService instanceService;
    private final MonitorThreadPoolService threadPoolService;
    private final MonitorAlertRecordMapper recordMapper;
    private final AlertDispatcher alertDispatcher;

    /** 连续命中计数：key 为告警 key；只存内存，重启清空后重新累计。 */
    private final Map<String, Integer> consecutiveHits = new ConcurrentHashMap<>();

    /** 拒绝次数上一轮基线：key 为拒绝增长告警 key；只存内存，重启首轮只建基线。 */
    private final Map<String, Long> rejectionBaseline = new ConcurrentHashMap<>();

    private volatile long lastEvaluationAt;
    private volatile String lastEvaluationMessage = "尚未评估";

    public MonitorAlertService(MonitorProperties properties,
                               MonitorInstanceService instanceService,
                               MonitorThreadPoolService threadPoolService,
                               MonitorAlertRecordMapper recordMapper,
                               AlertDispatcher alertDispatcher) {
        this.properties = properties;
        this.instanceService = instanceService;
        this.threadPoolService = threadPoolService;
        this.recordMapper = recordMapper;
        this.alertDispatcher = alertDispatcher;
    }

    /**
     * 执行一轮评估并对账活动告警。
     * <p>
     * 单个服务或实例采集异常只跳过对应评估，不影响其他服务；异常不向外抛到定时线程。
     */
    public void evaluate() {
        Date now = new Date();
        lastEvaluationAt = now.getTime();
        MonitorProperties.Alert config = properties.getAlert();
        if (config == null || !config.isEnabled()) {
            // 总开关关闭：不评估、不建新、不发通知，已有活动告警保持原状
            lastEvaluationMessage = "告警评估已关闭";
            return;
        }

        List<MonitorAlertRecord> activeList;
        try {
            activeList = recordMapper.selectActiveList();
        } catch (Exception e) {
            lastEvaluationMessage = "读取活动告警失败：" + e.getClass().getSimpleName();
            log.warn("[monitor-alert] 读取活动告警失败: {}", e.getMessage());
            return;
        }
        if (activeList == null) {
            activeList = new ArrayList<>();
        }
        Map<String, MonitorAlertRecord> activeMap = new LinkedHashMap<>();
        Map<String, List<MonitorAlertRecord>> activeByService = new HashMap<>();
        for (MonitorAlertRecord record : activeList) {
            if (record == null || StringUtils.isBlank(record.getActiveKey())) {
                continue;
            }
            activeMap.put(record.getActiveKey(), record);
            if (record.getServiceName() != null) {
                activeByService.computeIfAbsent(record.getServiceName(), k -> new ArrayList<>()).add(record);
            }
        }

        EvaluationContext context = new EvaluationContext(activeMap, now);
        List<String> whitelist = properties.getServiceWhitelist() == null
                ? new ArrayList<>() : properties.getServiceWhitelist();
        for (String serviceName : whitelist) {
            if (StringUtils.isBlank(serviceName)) {
                continue;
            }
            try {
                // 每个服务独立容错，单个服务采集或计算异常不影响其他服务
                evaluateService(serviceName, config, activeByService, context);
            } catch (Exception e) {
                log.warn("[monitor-alert] 服务 {} 告警评估异常: {}", serviceName, e.getMessage());
            }
        }
        // 本轮仍命中的 key 优先于恢复标记，避免同一 key 被误关闭
        for (String key : new ArrayList<>(context.recoverReasons.keySet())) {
            if (context.firingSpecs.containsKey(key)) {
                context.recoverReasons.remove(key);
            }
        }
        reconcile(activeList, activeMap, context, now);
        lastEvaluationMessage = String.format("本轮活动命中 %d 项，新增 %d 条，更新 %d 条，恢复 %d 条",
                context.firingSpecs.size(), context.createdCount, context.updatedCount, context.recoveredCount);
    }

    /** 最近一次评估摘要，仅用于日志排查。 */
    public String lastEvaluationMessage() {
        return lastEvaluationMessage;
    }

    /** 最近一次评估时间戳，仅用于日志排查。 */
    public long lastEvaluationAt() {
        return lastEvaluationAt;
    }

    // ===== 服务与实例评估 =====

    /**
     * 评估单个白名单服务：无实例时只产生服务级离线告警并关闭该服务其他活动告警；
     * 有实例时先清理已不在注册清单中的旧实例告警，再逐实例评估。
     */
    private void evaluateService(String serviceName, MonitorProperties.Alert config,
                                 Map<String, List<MonitorAlertRecord>> activeByService,
                                 EvaluationContext context) {
        List<InstanceRef> refs;
        try {
            refs = instanceService.refsByService(serviceName);
        } catch (Exception e) {
            // 实例清单本身采集失败无法确认服务离线，保持已有活动告警不动
            log.debug("[monitor-alert] 服务 {} 实例清单采集失败: {}", serviceName, e.getMessage());
            return;
        }
        if (refs == null) {
            return;
        }
        String serviceLabel = serviceLabel(serviceName);
        if (refs.isEmpty()) {
            // 服务没有任何实例：按服务级离线 key 连续计数，并关闭该服务其他活动告警
            String serviceKey = offlineKey(serviceName, SERVICE_LEVEL_INSTANCE_KEY);
            boolean firing = trackThreshold(serviceKey, true, OFFLINE_CONSECUTIVE_TIMES, context.activeMap);
            if (firing) {
                context.firingSpecs.put(serviceKey, offlineSpec(serviceName, serviceLabel, null, serviceKey,
                        "服务未注册", "服务未注册（当前 0 个实例）"));
            }
            List<MonitorAlertRecord> serviceActive = activeByService.get(serviceName);
            if (serviceActive != null) {
                for (MonitorAlertRecord record : serviceActive) {
                    if (!serviceKey.equals(record.getActiveKey())) {
                        String reason = METRIC_INSTANCE_OFFLINE.equals(record.getMetricCode())
                                ? "服务已无实例，改由服务级离线告警接管"
                                : "实例不可用，改由离线告警接管";
                        context.recoverReasons.put(record.getActiveKey(), reason);
                    }
                }
            }
            return;
        }

        // 有实例说明服务已重新注册，关闭之前的服务级离线告警
        String serviceKey = offlineKey(serviceName, SERVICE_LEVEL_INSTANCE_KEY);
        if (context.activeMap.containsKey(serviceKey)) {
            context.recoverReasons.put(serviceKey, "服务已重新注册");
            consecutiveHits.remove(serviceKey);
        }

        Set<String> currentInstanceKeys = new HashSet<>();
        for (InstanceRef ref : refs) {
            if (ref != null && StringUtils.isNotBlank(ref.instanceKey())) {
                currentInstanceKeys.add(ref.instanceKey());
            }
        }
        List<MonitorAlertRecord> serviceActive = activeByService.get(serviceName);
        if (serviceActive != null) {
            for (MonitorAlertRecord record : serviceActive) {
                // 已不在注册清单中的实例，其离线/堆/线程池活动告警视为对象消失并自动恢复
                if (StringUtils.isNotBlank(record.getInstanceKey())
                        && !currentInstanceKeys.contains(record.getInstanceKey())
                        && !serviceKey.equals(record.getActiveKey())) {
                    context.recoverReasons.put(record.getActiveKey(), "实例已不在注册清单中");
                    clearInstanceMemory(serviceName, record.getInstanceKey());
                }
            }
        }

        for (InstanceRef ref : refs) {
            if (ref == null || StringUtils.isBlank(ref.instanceKey())) {
                continue;
            }
            evaluateInstance(ref, serviceName, serviceLabel, config, context);
        }
    }

    /**
     * 评估单个实例：先判断健康状态与离线，再在健康时评估堆、队列和拒绝增长。
     */
    private void evaluateInstance(InstanceRef ref, String serviceName, String serviceLabel,
                                  MonitorProperties.Alert config, EvaluationContext context) {
        String instanceKey = ref.instanceKey();
        RuntimeDTO runtime = null;
        try {
            runtime = instanceService.runtime(ref);
        } catch (Exception e) {
            log.debug("[monitor-alert] 实例 {} 运行态采集失败: {}", instanceKey, e.getMessage());
        }
        String status = runtime == null ? null : runtime.getStatus();
        boolean healthy = HEALTH_UP.equalsIgnoreCase(status);
        // 只有健康检查明确返回 DOWN/OFFLINE 才算确认不健康；unknown 视为采集失败，不误恢复其他告警
        boolean confirmedUnhealthy = runtime != null
                && (HEALTH_DOWN.equalsIgnoreCase(status) || HEALTH_OFFLINE.equalsIgnoreCase(status));
        boolean unknownStatus = runtime == null || status == null || HEALTH_UNKNOWN.equalsIgnoreCase(status);

        // 1. 离线规则：无实例、采集不到运行态、健康状态非 UP 都算原始命中
        String offlineKey = offlineKey(serviceName, instanceKey);
        boolean offlineFiring = trackThreshold(offlineKey, !healthy, OFFLINE_CONSECUTIVE_TIMES, context.activeMap);
        if (offlineFiring) {
            String currentValue;
            if (runtime == null) {
                currentValue = "运行态采集失败";
            } else if (healthy) {
                currentValue = "健康状态 UP";
            } else if (unknownStatus) {
                currentValue = "健康状态未知（连接失败）";
            } else {
                currentValue = "健康状态 " + String.valueOf(status).toUpperCase(Locale.ROOT);
            }
            context.firingSpecs.put(offlineKey, offlineSpec(serviceName, serviceLabel, instanceKey,
                    offlineKey, instanceKey, currentValue));
        } else if (context.activeMap.containsKey(offlineKey)) {
            context.recoverReasons.put(offlineKey, "实例恢复健康");
        }

        // 未健康时不再评估堆、队列和拒绝；只有确认不健康才关闭该实例其他活动告警
        if (!healthy) {
            consecutiveHits.remove(heapKey(serviceName, instanceKey));
            if (confirmedUnhealthy) {
                recoverInstanceMetricAlerts(serviceName, instanceKey, context.activeMap, context,
                        "实例不可用，改由离线告警接管");
                clearInstanceMemory(serviceName, instanceKey);
            }
            return;
        }

        // 2. 堆内存：采集不到 heap 指标时跳过，不误恢复已有活动告警
        String heapKey = heapKey(serviceName, instanceKey);
        Double heapUsage = percent(runtime.getHeapUsedBytes(), runtime.getHeapMaxBytes());
        if (heapUsage == null) {
            consecutiveHits.remove(heapKey);
        } else {
            boolean heapRaw = heapUsage >= config.getHeapThreshold();
            int required = Math.max(1, config.getHeapConsecutiveTimes());
            boolean heapFiring = trackThreshold(heapKey, heapRaw, required, context.activeMap);
            if (heapFiring) {
                context.firingSpecs.put(heapKey, heapSpec(serviceName, serviceLabel, instanceKey,
                        heapKey, heapUsage, config.getHeapThreshold()));
            } else if (context.activeMap.containsKey(heapKey)) {
                context.recoverReasons.put(heapKey, "堆内存使用率已回落到阈值以下");
            }
        }

        // 3. 线程池指标：接口不可用或未接入时跳过，保持原有活动线程池告警不动
        ThreadPoolInstanceVO poolVO;
        try {
            poolVO = threadPoolService.list(instanceKey);
        } catch (Exception e) {
            log.debug("[monitor-alert] 实例 {} 线程池指标采集失败: {}", instanceKey, e.getMessage());
            return;
        }
        if (poolVO == null || !poolVO.isAvailable() || poolVO.getList() == null) {
            return;
        }
        List<ThreadPoolMetricVO> pools = poolVO.getList();
        Set<String> currentBeanNames = new HashSet<>();
        for (ThreadPoolMetricVO pool : pools) {
            if (pool != null) {
                currentBeanNames.add(poolBeanName(pool));
            }
        }
        // 正常快照中线程池消失了，关闭该实例已不存在的线程池活动告警
        recoverDisappearedPoolAlerts(serviceName, instanceKey, currentBeanNames, context);
        for (ThreadPoolMetricVO pool : pools) {
            if (pool == null) {
                continue;
            }
            evaluatePool(pool, serviceName, serviceLabel, instanceKey, config, context);
        }
    }

    /**
     * 评估单个业务线程池的队列水位和拒绝次数增长规则。
     */
    private void evaluatePool(ThreadPoolMetricVO pool, String serviceName, String serviceLabel,
                              String instanceKey, MonitorProperties.Alert config, EvaluationContext context) {
        String beanName = poolBeanName(pool);
        String businessName = StringUtils.isBlank(pool.getBusinessName()) ? null : pool.getBusinessName().trim();
        String targetName = poolTargetName(businessName, beanName);

        // 队列水位：仅统计 queueUsagePercent 非空的有界队列，首轮达到阈值即触发
        String queueKey = queueKey(serviceName, instanceKey, beanName);
        Double queueUsage = pool.getQueueUsagePercent();
        if (queueUsage != null) {
            if (queueUsage >= config.getQueueThreshold()) {
                String level = queueUsage >= 100D ? LEVEL_URGENT : LEVEL_ATTENTION;
                long queueSize = pool.getQueueSize() == null ? 0L : pool.getQueueSize();
                long capacity = resolveQueueCapacity(pool, queueSize);
                String usageText = formatPercent(queueUsage);
                String thresholdText = formatThreshold(config.getQueueThreshold()) + "%";
                AlarmSpec spec = new AlarmSpec();
                spec.alertKey = queueKey;
                spec.level = level;
                spec.sourceType = SOURCE_THREAD_POOL;
                spec.metricCode = METRIC_POOL_QUEUE_HIGH;
                spec.metricName = NAME_POOL_QUEUE_HIGH;
                spec.serviceName = serviceName;
                spec.serviceLabel = serviceLabel;
                spec.instanceKey = instanceKey;
                spec.poolBeanName = beanName;
                spec.poolBusinessName = businessName;
                spec.targetName = targetName;
                spec.currentValue = usageText + "（" + queueSize + " / " + capacity + "）";
                spec.thresholdValue = thresholdText;
                spec.message = "线程池队列水位达到 " + usageText + "（" + queueSize + " / " + capacity
                        + "），超过阈值 " + thresholdText + "。";
                spec.advice = "进入服务详情查看业务线程池的活跃线程、排队任务和拒绝策略，必要时扩容或限流。";
                spec.refreshLastSeen = true;
                context.firingSpecs.put(queueKey, spec);
            } else if (context.activeMap.containsKey(queueKey)) {
                context.recoverReasons.put(queueKey, "队列水位已回落到阈值以下");
            }
        }

        // 拒绝次数增长：首轮只建基线；之后较上轮增长即触发，5 分钟无新增自动恢复
        String rejectionKey = rejectionKey(serviceName, instanceKey, beanName);
        Long rejectionCount = pool.getRejectionCount();
        if (rejectionCount == null) {
            return;
        }
        Long previous = rejectionBaseline.put(rejectionKey, rejectionCount);
        boolean grew = previous != null && rejectionCount > previous;
        MonitorAlertRecord activeRejection = context.activeMap.get(rejectionKey);
        if (grew) {
            long delta = rejectionCount - previous;
            AlarmSpec spec = new AlarmSpec();
            spec.alertKey = rejectionKey;
            spec.level = LEVEL_ATTENTION;
            spec.sourceType = SOURCE_THREAD_POOL;
            spec.metricCode = METRIC_POOL_REJECTION_GROWTH;
            spec.metricName = NAME_POOL_REJECTION_GROWTH;
            spec.serviceName = serviceName;
            spec.serviceLabel = serviceLabel;
            spec.instanceKey = instanceKey;
            spec.poolBeanName = beanName;
            spec.poolBusinessName = businessName;
            spec.targetName = targetName;
            spec.currentValue = "累计 " + rejectionCount + " 次（较上轮增加 " + delta + " 次）";
            spec.thresholdValue = "拒绝次数增长即触发";
            spec.message = "线程池拒绝次数较上轮增加 " + delta + " 次，累计 " + rejectionCount + " 次。";
            spec.advice = "进入服务详情确认队列容量、活跃线程和拒绝策略，排查任务提交速率与执行耗时。";
            spec.refreshLastSeen = true;
            context.firingSpecs.put(rejectionKey, spec);
        } else if (activeRejection != null) {
            int quietMinutes = Math.max(1, config.getRejectionQuietMinutes());
            long quietMillis = quietMinutes * 60_000L;
            long lastSeen = activeRejection.getLastSeenAt() != null
                    ? activeRejection.getLastSeenAt().getTime()
                    : (activeRejection.getTriggeredAt() == null
                    ? context.now.getTime() : activeRejection.getTriggeredAt().getTime());
            if (context.now.getTime() - lastSeen < quietMillis) {
                // 静默期内无新增：保持同一条活动告警，不刷新 last_seen_at，不发新通知
                AlarmSpec keep = new AlarmSpec();
                keep.alertKey = rejectionKey;
                keep.keepExisting = true;
                context.firingSpecs.put(rejectionKey, keep);
            } else {
                context.recoverReasons.put(rejectionKey, "最近 " + quietMinutes + " 分钟无新增拒绝，自动恢复");
            }
        }
    }

    // ===== 对账与持久化 =====

    /**
     * 将本轮评估结果与活动告警对账：恢复条件消失的记录、更新仍命中的记录、插入新记录并触发通知。
     */
    private void reconcile(List<MonitorAlertRecord> activeList, Map<String, MonitorAlertRecord> activeMap,
                           EvaluationContext context, Date now) {
        // 1. 已有活动告警：优先按命中规格保持/更新，其次按恢复原因关闭，未评估到的保持不动
        for (MonitorAlertRecord record : activeList) {
            if (record == null || StringUtils.isBlank(record.getActiveKey())) {
                continue;
            }
            String key = record.getActiveKey();
            AlarmSpec spec = context.firingSpecs.get(key);
            try {
                if (spec != null) {
                    if (spec.keepExisting) {
                        // 拒绝增长静默期内保持原记录，不更新 last_seen_at
                        alertDispatcher.dispatchOngoing(record);
                        continue;
                    }
                    applySpec(record, spec, now);
                    recordMapper.updateById(record);
                    context.updatedCount++;
                    alertDispatcher.dispatchOngoing(record);
                } else if (context.recoverReasons.containsKey(key)) {
                    recover(record, now, context.recoverReasons.get(key));
                    context.recoveredCount++;
                }
            } catch (Exception e) {
                log.warn("[monitor-alert] 告警 {} 对账失败: {}", key, e.getMessage());
            }
        }

        // 2. 新告警：插入活动记录后立即触发首次通知
        for (AlarmSpec spec : context.firingSpecs.values()) {
            if (spec.keepExisting || activeMap.containsKey(spec.alertKey)) {
                continue;
            }
            try {
                MonitorAlertRecord record = buildNewRecord(spec, context.now);
                recordMapper.insert(record);
                context.createdCount++;
                log.info("[monitor-alert] 新建告警 id={} key={} level={} service={}",
                        record.getId(), spec.alertKey, spec.level, spec.serviceName);
                alertDispatcher.dispatchNew(record);
            } catch (Exception e) {
                // 唯一索引冲突等异常只影响本条记录，不阻断其余告警
                log.warn("[monitor-alert] 新建告警失败 key={}: {}", spec.alertKey, e.getMessage());
            }
        }
    }

    /** 将命中规格写入已有活动告警，只更新变化字段，保留 triggerLevel 与处理信息。 */
    private void applySpec(MonitorAlertRecord record, AlarmSpec spec, Date now) {
        record.setLevel(spec.level);
        if (spec.serviceLabel != null) {
            record.setServiceLabel(spec.serviceLabel);
        }
        if (spec.poolBusinessName != null) {
            record.setPoolBusinessName(spec.poolBusinessName);
        }
        if (spec.targetName != null) {
            record.setTargetName(truncate(spec.targetName, 191));
        }
        record.setCurrentValue(truncate(spec.currentValue, 255));
        record.setThresholdValue(truncate(spec.thresholdValue, 255));
        record.setMessage(truncate(spec.message, 500));
        record.setAdvice(truncate(spec.advice, 500));
        if (spec.refreshLastSeen) {
            record.setLastSeenAt(now);
        }
        record.setUpdatedAt(now);
    }

    /** 构造新的活动告警记录。 */
    private MonitorAlertRecord buildNewRecord(AlarmSpec spec, Date now) {
        MonitorAlertRecord record = new MonitorAlertRecord();
        record.setAlertKey(spec.alertKey);
        record.setActiveKey(spec.alertKey);
        record.setLevel(spec.level);
        record.setTriggerLevel(spec.level);
        record.setSourceType(spec.sourceType);
        record.setMetricCode(spec.metricCode);
        record.setMetricName(spec.metricName);
        record.setServiceName(spec.serviceName);
        record.setServiceLabel(spec.serviceLabel);
        record.setInstanceKey(spec.instanceKey);
        record.setPoolBeanName(spec.poolBeanName);
        record.setPoolBusinessName(spec.poolBusinessName);
        record.setTargetName(truncate(spec.targetName, 191));
        record.setCurrentValue(truncate(spec.currentValue, 255));
        record.setThresholdValue(truncate(spec.thresholdValue, 255));
        record.setMessage(truncate(spec.message, 500));
        record.setAdvice(truncate(spec.advice, 500));
        record.setStatus(STATUS_ACTIVE);
        record.setHandleStatus(HANDLE_UNACKNOWLEDGED);
        record.setTriggeredAt(now);
        record.setLastSeenAt(now);
        record.setCreatedAt(now);
        record.setUpdatedAt(now);
        return record;
    }

    /** 自动恢复一条活动告警：保留处理人信息，显式置空 active_key 以免影响下一次触发。 */
    private void recover(MonitorAlertRecord record, Date now, String reason) {
        long triggered = record.getTriggeredAt() == null ? now.getTime() : record.getTriggeredAt().getTime();
        long durationSeconds = Math.max(0L, (now.getTime() - triggered) / 1000L);
        record.setStatus(STATUS_RECOVERED);
        record.setHandleStatus(HANDLE_RECOVERED);
        record.setActiveKey(null);
        record.setRecoveredAt(now);
        record.setDurationSeconds(durationSeconds);
        record.setUpdatedAt(now);
        // updateById 默认忽略 null 字段，必须用专用 SQL 才会真正把 active_key 置空
        recordMapper.markRecovered(record.getId(), now, durationSeconds, now);
        consecutiveHits.remove(record.getAlertKey());
        log.info("[monitor-alert] 告警恢复 id={} key={} reason={}", record.getId(), record.getAlertKey(), reason);
    }

    // ===== 规格构造 =====

    private AlarmSpec offlineSpec(String serviceName, String serviceLabel, String instanceKey,
                                  String alertKey, String targetName, String currentValue) {
        AlarmSpec spec = new AlarmSpec();
        spec.alertKey = alertKey;
        spec.level = LEVEL_URGENT;
        spec.sourceType = SOURCE_SERVICE;
        spec.metricCode = METRIC_INSTANCE_OFFLINE;
        spec.metricName = NAME_INSTANCE_OFFLINE;
        spec.serviceName = serviceName;
        spec.serviceLabel = serviceLabel;
        spec.instanceKey = instanceKey;
        spec.targetName = targetName;
        spec.currentValue = currentValue;
        spec.thresholdValue = "连续 " + OFFLINE_CONSECUTIVE_TIMES + " 轮采集失败或健康状态非 UP";
        spec.message = "实例连续 " + OFFLINE_CONSECUTIVE_TIMES + " 轮不可达或健康状态异常，当前" + currentValue + "。";
        spec.advice = "检查服务进程、Nacos 注册状态和网关路由，确认恢复后告警会自动关闭。";
        spec.refreshLastSeen = true;
        return spec;
    }

    private AlarmSpec heapSpec(String serviceName, String serviceLabel, String instanceKey,
                               String alertKey, double heapUsage, double threshold) {
        String thresholdText = formatThreshold(threshold) + "%";
        AlarmSpec spec = new AlarmSpec();
        spec.alertKey = alertKey;
        spec.level = LEVEL_ATTENTION;
        spec.sourceType = SOURCE_HEAP;
        spec.metricCode = METRIC_HEAP_HIGH;
        spec.metricName = NAME_HEAP_HIGH;
        spec.serviceName = serviceName;
        spec.serviceLabel = serviceLabel;
        spec.instanceKey = instanceKey;
        spec.targetName = instanceKey;
        spec.currentValue = String.format(Locale.ROOT, "%.1f%%", heapUsage);
        spec.thresholdValue = thresholdText;
        spec.message = String.format(Locale.ROOT, "堆内存使用率达到 %.1f%%，超过阈值 %s。", heapUsage, thresholdText);
        spec.advice = "进入服务详情查看 JVM 内存与资源趋势，排查内存占用或内存泄漏。";
        spec.refreshLastSeen = true;
        return spec;
    }

    /** 实例确认不可用时，关闭该实例堆内存、队列和拒绝增长活动告警。 */
    private void recoverInstanceMetricAlerts(String serviceName, String instanceKey,
                                             Map<String, MonitorAlertRecord> activeMap,
                                             EvaluationContext context, String reason) {
        for (MonitorAlertRecord record : activeMap.values()) {
            if (record == null || !serviceName.equals(record.getServiceName())
                    || !instanceKey.equals(record.getInstanceKey())) {
                continue;
            }
            if (SOURCE_HEAP.equals(record.getSourceType()) || SOURCE_THREAD_POOL.equals(record.getSourceType())) {
                context.recoverReasons.put(record.getActiveKey(), reason);
            }
        }
    }

    /** 正常线程池快照中消失的线程池，其队列/拒绝活动告警按对象消失自动恢复。 */
    private void recoverDisappearedPoolAlerts(String serviceName, String instanceKey,
                                              Set<String> currentBeanNames, EvaluationContext context) {
        for (MonitorAlertRecord record : context.activeMap.values()) {
            if (record == null || !serviceName.equals(record.getServiceName())
                    || !instanceKey.equals(record.getInstanceKey())
                    || !SOURCE_THREAD_POOL.equals(record.getSourceType())) {
                continue;
            }
            if (StringUtils.isBlank(record.getPoolBeanName())
                    || !currentBeanNames.contains(record.getPoolBeanName())) {
                context.recoverReasons.put(record.getActiveKey(), "线程池已不存在");
            }
        }
    }

    // ===== 通用辅助 =====

    /** 连续命中计数：条件不满足时清零；已有活动告警时只要原始条件仍命中就保持。 */
    private boolean trackThreshold(String key, boolean condition, int requiredTimes,
                                   Map<String, MonitorAlertRecord> activeMap) {
        if (!condition) {
            consecutiveHits.remove(key);
            return false;
        }
        int times = consecutiveHits.containsKey(key) ? consecutiveHits.get(key) + 1 : 1;
        consecutiveHits.put(key, times);
        return times >= Math.max(1, requiredTimes) || activeMap.containsKey(key);
    }

    /** 清理某实例的堆/线程池内存计数，避免实例下线后旧基线影响重新上线首轮判断；保留离线连续计数。 */
    private void clearInstanceMemory(String serviceName, String instanceKey) {
        String base = ":" + serviceName + ":" + instanceKey;
        consecutiveHits.keySet().removeIf(key -> (key.startsWith("heap:") || key.startsWith("pool-"))
                && (key.endsWith(base) || key.contains(base + ":")));
        rejectionBaseline.keySet().removeIf(key -> key.startsWith("pool-")
                && (key.endsWith(base) || key.contains(base + ":")));
    }

    private String offlineKey(String serviceName, String instanceKey) {
        return "instance-offline:" + serviceName + ":" + instanceKey;
    }

    private String heapKey(String serviceName, String instanceKey) {
        return "heap:" + serviceName + ":" + instanceKey;
    }

    private String queueKey(String serviceName, String instanceKey, String beanName) {
        return "pool-queue:" + serviceName + ":" + instanceKey + ":" + beanName;
    }

    private String rejectionKey(String serviceName, String instanceKey, String beanName) {
        return "pool-rejection:" + serviceName + ":" + instanceKey + ":" + beanName;
    }

    private String poolBeanName(ThreadPoolMetricVO pool) {
        return StringUtils.isBlank(pool.getBeanName()) ? UNNAMED_POOL : pool.getBeanName().trim();
    }

    private String poolTargetName(String businessName, String beanName) {
        if (StringUtils.isNotBlank(businessName) && !businessName.equals(beanName)) {
            return businessName + "（" + beanName + "）";
        }
        return beanName;
    }

    private long resolveQueueCapacity(ThreadPoolMetricVO pool, long queueSize) {
        if (pool.getQueueCapacity() != null && pool.getQueueCapacity() > 0) {
            return pool.getQueueCapacity();
        }
        long remaining = pool.getQueueRemainingCapacity() == null ? 0L : pool.getQueueRemainingCapacity();
        return queueSize + remaining;
    }

    private String serviceLabel(String serviceName) {
        if (serviceName == null) {
            return "未知服务";
        }
        return SERVICE_DISPLAY_NAMES.getOrDefault(serviceName, serviceName);
    }

    private Double percent(Long used, Long max) {
        if (used == null || max == null || max <= 0) {
            return null;
        }
        return Math.min(100.0, used * 100.0 / max);
    }

    private String formatPercent(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.0001) {
            return String.format(Locale.ROOT, "%.0f%%", value);
        }
        return String.format(Locale.ROOT, "%.1f%%", value);
    }

    private String formatThreshold(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.0001) {
            return String.valueOf((long) value);
        }
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    /** 本轮评估上下文：命中规格、恢复原因与统计计数。 */
    private static class EvaluationContext {
        private final Map<String, MonitorAlertRecord> activeMap;
        private final Date now;
        private final Map<String, AlarmSpec> firingSpecs = new LinkedHashMap<>();
        private final Map<String, String> recoverReasons = new LinkedHashMap<>();
        private int createdCount;
        private int updatedCount;
        private int recoveredCount;

        private EvaluationContext(Map<String, MonitorAlertRecord> activeMap, Date now) {
            this.activeMap = activeMap;
            this.now = now;
        }
    }

    /** 单条告警本轮期望状态。 */
    private static class AlarmSpec {
        private String alertKey;
        private String level;
        private String sourceType;
        private String metricCode;
        private String metricName;
        private String serviceName;
        private String serviceLabel;
        private String instanceKey;
        private String poolBeanName;
        private String poolBusinessName;
        private String targetName;
        private String currentValue;
        private String thresholdValue;
        private String message;
        private String advice;
        private boolean refreshLastSeen = true;
        private boolean keepExisting;
    }
}