package com.laigeoffer.pmhub.monitor.dashboard.dto;

import lombok.Data;

/**
 * 堆使用率最高的服务摘要。
 *
 * @author pmhub
 */
@Data
public class MaxHeapServiceVO {

    /** 注册服务名 */
    private String serviceName;

    /** 服务中文名 */
    private String displayName;

    /** 堆使用率 0~100 */
    private Double heapUsagePercent;

    /** 堆已用字节 */
    private Long heapUsedBytes;

    /** 堆上限字节 */
    private Long heapMaxBytes;
}