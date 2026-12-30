package com.laigeoffer.pmhub.monitor.dashboard.dto;

import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolMetricVO;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 监控聚合视角下的线程池指标。
 * <p>
 * 在基础指标上补充所属实例、状态派生、拒绝增长标记和中文拒绝策略描述。
 *
 * @author pmhub
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class PoolMonitorVO extends ThreadPoolMetricVO {

    /** 所属实例定位键 */
    private String instanceKey;

    /** 状态：NORMAL / WARN / IDLE */
    private String state;

    /** 较上次采样拒绝次数是否增长 */
    private boolean rejectionGrowing;

    /** 拒绝策略中文描述 */
    private String rejectionPolicyDesc;
}