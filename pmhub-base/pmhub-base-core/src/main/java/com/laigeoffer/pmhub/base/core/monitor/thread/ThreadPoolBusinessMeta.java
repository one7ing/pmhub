package com.laigeoffer.pmhub.base.core.monitor.thread;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 线程池业务归属说明。
 * <p>
 * 在线程池定义处登记，随 {@link ThreadPoolMetricVO} 一起返回给监控页；
 * 未登记的线程池对应字段为 null，前端显示“未登记业务归属”，不拿 beanName 顶替。
 *
 * @author pmhub
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ThreadPoolBusinessMeta {

    /** 业务名称，例如“通知发送”。 */
    private String businessName;

    /** 负责什么：该线程池实际承担的任务。 */
    private String responsibility;

    /** 队列满或被拒绝时会发生什么。 */
    private String impact;

    /** 触发来源：谁往池里提交任务；可为空。 */
    private String trigger;
}