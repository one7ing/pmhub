package com.laigeoffer.pmhub.monitor.dashboard.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 监控总览页聚合结果。
 *
 * @author pmhub
 */
@Data
public class DashboardVO {

    /** 数据生成时间，格式 yyyy-MM-dd HH:mm:ss */
    private String generatedAt;

    /** 顶部 KPI */
    private DashboardKpiVO kpi;

    /** 线程池状态分布 */
    private PoolSummaryVO poolSummary;

    /** 需关注项，已按级别排序 */
    private List<AttentionItemVO> attention = new ArrayList<>();

    /** 白名单内全部服务，未注册服务也占位返回 */
    private List<ServiceMonitorVO> services = new ArrayList<>();
}