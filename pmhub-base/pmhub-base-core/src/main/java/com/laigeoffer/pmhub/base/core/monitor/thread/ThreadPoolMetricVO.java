package com.laigeoffer.pmhub.base.core.monitor.thread;

import lombok.Data;

/**
 * 单个线程池的运行指标。
 * <p>
 * 数值全部来自 JDK {@link java.util.concurrent.ThreadPoolExecutor} 实时状态；
 * 无固定队列容量时 {@code queueCapacity} 与水位百分比为 null，不用 0 冒充。
 *
 * @author pmhub
 */
@Data
public class ThreadPoolMetricVO {

    /** Spring Bean 名称，例如 notifyOutboxExecutor。 */
    private String beanName;

    // ===== 业务归属（在池定义处登记，未登记为 null） =====

    /** 业务名称，例如“通知发送”。 */
    private String businessName;

    /** 负责什么：该线程池实际承担的任务。 */
    private String responsibility;

    /** 队列满或被拒绝时会发生什么。 */
    private String impact;

    /** 触发来源：谁往池里提交任务；可为空。 */
    private String trigger;

    /** 线程池类型：COMMON / SCHEDULED。 */
    private String poolType;

    private Integer coreSize;

    private Integer maxSize;

    private Integer activeCount;

    private Integer poolSize;

    private Integer largestPoolSize;

    /** 队列中等待执行的任务数。 */
    private Integer queueSize;

    /** 队列剩余可放入任务数。 */
    private Integer queueRemainingCapacity;

    /** 有界队列总容量；无界队列或无法计算时为 null。 */
    private Integer queueCapacity;

    /** 队列水位百分比（0-100）；无固定容量时为 null。 */
    private Double queueUsagePercent;

    private Long taskCount;

    private Long completedTaskCount;

    /** 服务启动后拒绝策略被触发的累计次数。 */
    private Long rejectionCount;

    /** 拒绝策略类型：CALLER_RUNS / ABORT / DISCARD / DISCARD_OLDEST / CUSTOM。 */
    private String rejectionPolicyType;

    /** 原始拒绝策略实现类；自定义 Lambda 不建议直接展示给业务用户。 */
    private String rejectionPolicyClassName;

    private String queueClassName;
}
