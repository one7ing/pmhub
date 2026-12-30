package com.laigeoffer.pmhub.monitor.instance;

/**
 * 一个被监控实例的定位信息。
 * <p>
 * {@code instanceKey} 由 {@code serviceName-ip:port} 组成，前端只回传这个 key，
 * 不直接传 host/port；服务端按 Nacos 清单反查，避免代理到任意地址（SSRF）。
 *
 * @param serviceName 注册服务名
 * @param instanceKey 实例定位键
 * @param host        实例主机
 * @param port        实例端口
 * @author pmhub
 */
public record InstanceRef(String serviceName, String instanceKey, String host, int port) {

    /**
     * 组装实例定位键。
     */
    public static String buildKey(String serviceName, String host, int port) {
        return serviceName + "-" + host + ":" + port;
    }

    /**
     * 实例基础地址，不带末尾斜杠。
     */
    public String baseUrl() {
        return "http://" + host + ":" + port;
    }
}
