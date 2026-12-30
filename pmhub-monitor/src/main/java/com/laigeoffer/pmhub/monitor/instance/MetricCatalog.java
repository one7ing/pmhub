package com.laigeoffer.pmhub.monitor.instance;

/**
 * Actuator 指标白名单。
 * <p>
 * 只允许读取下面固定的指标名，不向前端透传任意指标名，避免监控页变成通用指标浏览器，
 * 也收敛端点暴露面。
 *
 * @author pmhub
 */
public final class MetricCatalog {

    private MetricCatalog() {
    }

    /** 进程运行时长（秒） */
    public static final String PROCESS_UPTIME = "process.uptime";
    /** 系统 CPU 使用率（0~1） */
    public static final String SYSTEM_CPU = "system.cpu.usage";

    /** JVM 内存已用，标签 area=heap/nonheap */
    public static final String JVM_MEMORY_USED = "jvm.memory.used";
    /** JVM 内存最大值，标签 area=heap */
    public static final String JVM_MEMORY_MAX = "jvm.memory.max";
    /** JVM 内存已提交，标签 area=heap */
    public static final String JVM_MEMORY_COMMITTED = "jvm.memory.committed";
    /** GC 暂停耗时（Timer：COUNT / TOTAL_TIME / MAX） */
    public static final String GC_PAUSE = "jvm.gc.pause";
    /** GC 后老年代存活数据量（字节） */
    public static final String GC_LIVE_DATA_SIZE = "jvm.gc.live.data.size";
    /** GC 后老年代最大数据量（字节） */
    public static final String GC_MAX_DATA_SIZE = "jvm.gc.max.data.size";
    /** 最近一次 GC 后老年代占用比例（0~1）；部分服务只做 Young GC 时 GC_LIVE_DATA_SIZE 一直为 0，用它换算存活量 */
    public static final String GC_MEMORY_USAGE_AFTER_GC = "jvm.memory.usage.after.gc";

    /** 线程存活数 */
    public static final String THREAD_LIVE = "jvm.threads.live";
    /** 守护线程数 */
    public static final String THREAD_DAEMON = "jvm.threads.daemon";
    /** 线程峰值 */
    public static final String THREAD_PEAK = "jvm.threads.peak";

    /** 标签：内存区域 */
    public static final String TAG_AREA = "area";
    /** 标签值：堆内存 */
    public static final String AREA_HEAP = "heap";
    /** 标签值：非堆内存 */
    public static final String AREA_NON_HEAP = "nonheap";
}