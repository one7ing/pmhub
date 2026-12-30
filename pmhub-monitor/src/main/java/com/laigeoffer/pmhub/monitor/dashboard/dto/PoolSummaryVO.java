package com.laigeoffer.pmhub.monitor.dashboard.dto;

import lombok.Data;

/**
 * 线程池状态分布。
 *
 * @author pmhub
 */
@Data
public class PoolSummaryVO {

    /** 线程池总数 */
    private int total;

    /** 正常 */
    private int normal;

    /** 告警（队列水位达到阈值或拒绝次数增长） */
    private int warn;

    /** 空闲（无任务、无活跃线程、无排队） */
    private int idle;
}