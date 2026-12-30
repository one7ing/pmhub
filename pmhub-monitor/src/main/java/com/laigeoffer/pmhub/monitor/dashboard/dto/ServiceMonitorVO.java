package com.laigeoffer.pmhub.monitor.dashboard.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 单个服务的监控汇总。
 *
 * @author pmhub
 */
@Data
public class ServiceMonitorVO {

    /** 注册服务名 */
    private String serviceName;

    /** 服务中文名 */
    private String displayName;

    /** 状态：UP / DEGRADED / DOWN / UNREGISTERED */
    private String status;

    /** 注册实例数 */
    private int instanceCount;

    /** 是否已接入线程池指标 */
    private boolean threadPoolSupported;

    /** 已运行秒数（多实例取最大） */
    private Long runningSeconds;

    /** 系统 CPU 使用率 0~100（多实例取最大） */
    private Double systemCpuUsage;

    /** 存活线程数（多实例取最大） */
    private Integer threadLive;

    /** 守护线程数（多实例取最大） */
    private Integer threadDaemon;

    /** 线程峰值（多实例取最大） */
    private Integer threadPeak;

    /** 最差实例的堆已用字节 */
    private Long heapUsedBytes;

    /** 最差实例的堆上限字节 */
    private Long heapMaxBytes;

    /** 最差实例的堆已提交字节 */
    private Long heapCommittedBytes;

    /** 最差堆使用率 0~100 */
    private Double heapUsagePercent;

    /** 非堆已用字节（多实例取最大） */
    private Long nonHeapUsedBytes;

    /** GC 累计次数（多实例取最大） */
    private Long gcCount;

    /** GC 累计暂停秒数（多实例取最大） */
    private Double gcPauseSeconds;

    /** GC 单次最长暂停秒数（多实例取最大） */
    private Double gcMaxPauseSeconds;

    /** GC 后老年代存活数据量（多实例取最大） */
    private Long gcLiveDataBytes;

    /** GC 后老年代最大数据量（多实例取最大） */
    private Long gcMaxDataBytes;

    /** 线程池数量 */
    private int poolCount;

    /** 告警状态线程池数量 */
    private int poolWarnCount;

    /** 最高队列水位 0~100；无有界队列时为 null */
    private Double poolMaxQueueUsagePercent;

    /** 所有实例线程池的扁平合并 */
    private List<PoolMonitorVO> pools = new ArrayList<>();

    /** 实例明细 */
    private List<InstanceMonitorVO> instances = new ArrayList<>();
}