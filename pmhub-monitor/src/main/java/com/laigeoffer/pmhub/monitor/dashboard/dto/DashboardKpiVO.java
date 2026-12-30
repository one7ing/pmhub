package com.laigeoffer.pmhub.monitor.dashboard.dto;

import lombok.Data;

/**
 * 监控总览顶部 KPI。
 *
 * @author pmhub
 */
@Data
public class DashboardKpiVO {

    /** 白名单服务总数 */
    private int serviceTotal;

    /** 在线服务数（UP 或 DEGRADED） */
    private int serviceOnline;

    /** 实例总数 */
    private int instanceTotal;

    /** 健康实例数 */
    private int instanceOnline;

    /** 线程池总数 */
    private int poolTotal;

    /** 告警状态线程池数 */
    private int poolWarn;

    /** 空闲线程池数 */
    private int poolIdle;

    /** 累计拒绝次数 */
    private long totalRejections;

    /** 堆使用率最高的服务；无可比数据时为 null */
    private MaxHeapServiceVO maxHeapService;
}