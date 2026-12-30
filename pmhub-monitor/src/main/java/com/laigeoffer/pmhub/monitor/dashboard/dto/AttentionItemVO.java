package com.laigeoffer.pmhub.monitor.dashboard.dto;

import lombok.Data;

/**
 * 需关注项。
 *
 * @author pmhub
 */
@Data
public class AttentionItemVO {

    /** 级别：WARN / ERROR */
    private String level;

    /** 类型：SERVICE_UNREGISTERED / INSTANCE_DOWN / POOL_QUEUE / POOL_REJECTION / HEAP_HIGH */
    private String type;

    /** 注册服务名 */
    private String serviceName;

    /** 服务中文名 */
    private String displayName;

    /** 相关实例键；服务级项为 null */
    private String instanceKey;

    /** 相关线程池 Bean 名；非线程池项为 null */
    private String poolBean;

    /** 相关线程池业务名；非线程池项为 null */
    private String poolBusinessName;

    /** 当前值或简短描述 */
    private String message;

    /** 处理建议 */
    private String detail;
}