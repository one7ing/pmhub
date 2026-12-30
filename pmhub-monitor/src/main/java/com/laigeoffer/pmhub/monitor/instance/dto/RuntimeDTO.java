package com.laigeoffer.pmhub.monitor.instance.dto;

import lombok.Data;

/**
 * 单实例运行态汇总。
 * <p>
 * 只取监控中心与告警需要的固定白名单指标：JVM 内存、GC、线程、系统 CPU 与运行时长。
 *
 * @author pmhub
 */
@Data
public class RuntimeDTO {

    /** 实例状态 */
    private String status;

    /** health 端点的原始状态（UP / DOWN / OUT_OF_SERVICE / UNKNOWN） */
    private String healthStatus;

    /** 读取失败时的说明，正常为空 */
    private String message;

    /** 已运行秒数 */
    private Long runningSeconds;

    // ===== JVM 内存 =====
    /** 堆已用字节 */
    private Long heapUsedBytes;
    /** 堆最大字节 */
    private Long heapMaxBytes;
    /** 堆已提交字节 */
    private Long heapCommittedBytes;
    /** 非堆已用字节 */
    private Long nonHeapUsedBytes;

    // ===== GC =====
    /** GC 累计次数（jvm.gc.pause 的 COUNT） */
    private Long gcCount;
    /** GC 累计暂停秒数（jvm.gc.pause 的 TOTAL_TIME） */
    private Double gcPauseSeconds;
    /** GC 单次最长暂停秒数（jvm.gc.pause 的 MAX） */
    private Double gcMaxPauseSeconds;
    /** GC 后老年代存活数据量（字节） */
    private Long gcLiveDataBytes;
    /** GC 后老年代最大数据量（字节） */
    private Long gcMaxDataBytes;

    // ===== 线程 =====
    private Integer threadLive;
    private Integer threadDaemon;
    private Integer threadPeak;

    // ===== CPU =====
    /** 系统 CPU 使用率（0~100）。 */
    private Double systemCpuUsage;
}