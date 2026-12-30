package com.laigeoffer.pmhub.monitor.dashboard.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 单个实例的监控明细。
 *
 * @author pmhub
 */
@Data
public class InstanceMonitorVO {

    /** 实例定位键 */
    private String instanceKey;

    /** 实例主机 */
    private String host;

    /** 实例端口 */
    private int port;

    /** 状态：UP / DOWN / OUT_OF_SERVICE / UNKNOWN */
    private String status;

    /** 读取失败说明；正常为 null */
    private String message;

    /** 已运行秒数 */
    private Long runningSeconds;

    /** 系统 CPU 使用率 0~100 */
    private Double systemCpuUsage;

    /** 存活线程数 */
    private Integer threadLive;

    /** 守护线程数 */
    private Integer threadDaemon;

    /** 峰值线程数 */
    private Integer threadPeak;

    /** 堆已用字节 */
    private Long heapUsedBytes;

    /** 堆上限字节 */
    private Long heapMaxBytes;

    /** 堆已提交字节 */
    private Long heapCommittedBytes;

    /** 堆使用率 0~100 */
    private Double heapUsagePercent;

    /** 非堆已用字节 */
    private Long nonHeapUsedBytes;

    /** GC 累计次数 */
    private Long gcCount;

    /** GC 累计暂停秒数 */
    private Double gcPauseSeconds;

    /** GC 单次最长暂停秒数 */
    private Double gcMaxPauseSeconds;

    /** GC 后老年代存活数据量（字节） */
    private Long gcLiveDataBytes;

    /** GC 后老年代最大数据量（字节） */
    private Long gcMaxDataBytes;

    /** 该实例的线程池明细 */
    private List<PoolMonitorVO> threadPools = new ArrayList<>();
}