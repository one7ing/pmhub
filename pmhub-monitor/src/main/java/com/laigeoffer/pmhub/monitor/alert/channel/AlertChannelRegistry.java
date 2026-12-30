package com.laigeoffer.pmhub.monitor.alert.channel;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 告警通道注册表。
 * <p>
 * 收集容器中全部 {@link AlertChannel} 实现，按渠道编码查找；
 * 新增渠道只需增加实现类，无需修改本类或分发器。
 *
 * @author pmhub
 */
@Component
public class AlertChannelRegistry {

    private final Map<String, AlertChannel> channelMap;

    public AlertChannelRegistry(List<AlertChannel> channels) {
        Map<String, AlertChannel> map = new LinkedHashMap<>();
        if (channels != null) {
            for (AlertChannel channel : channels) {
                if (channel == null || channel.code() == null) {
                    continue;
                }
                map.put(channel.code().trim().toUpperCase(), channel);
            }
        }
        this.channelMap = Collections.unmodifiableMap(map);
    }

    /**
     * 按渠道编码取实现，大小写不敏感。
     *
     * @param code 渠道编码
     * @return 渠道实现；不存在返回 null
     */
    public AlertChannel get(String code) {
        if (code == null || code.trim().isEmpty()) {
            return null;
        }
        return channelMap.get(code.trim().toUpperCase());
    }

    /**
     * 返回全部已注册渠道，顺序与注入顺序一致。
     *
     * @return 渠道列表
     */
    public List<AlertChannel> all() {
        return new ArrayList<>(channelMap.values());
    }
}