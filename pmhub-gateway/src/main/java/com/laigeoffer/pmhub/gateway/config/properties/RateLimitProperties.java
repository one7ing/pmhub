package com.laigeoffer.pmhub.gateway.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

/**
 * 网关限流配置
 *
 * <p>按「业务路径」配置阈值，而不是按服务平均分配。申报系统的流量极度集中：
 * 平日几乎没量，申报截止前后几天集中涌入，且压力全在项目申报服务上。
 * 所以限流规则跟着业务走：申报接口给高阈值且允许突发，其余路由给一条兜底阈值。</p>
 *
 * <p>只做 GLOBAL 维度（总量控制），不做 IP 维度。原因：校园网出口是 NAT，
 * 一个机房上百人共用一个出口 IP，按 IP 限流会误伤整间机房。
 * 账号维度的防爆破放在认证服务里做（Redis + Lua，能封禁、能持久化）。</p>
 *
 * @author canghe
 */
@Configuration
@RefreshScope
@ConfigurationProperties(prefix = "security.rate-limit")
public class RateLimitProperties {

    /**
     * 限流总开关，Nacos 可动态关闭
     */
    private boolean enabled = true;

    /**
     * 单次令牌判定的 Redis 超时（毫秒）
     *
     * <p>取值要大于本地 Redis 的正常往返（亚毫秒级），又不能让请求等太久：
     * 限流本身是「为了让系统活下来」的组件，它自己卡住就本末倒置了。
     * 超时按放行处理，宁可少挡几个请求，也不能让限流器成为新的故障点。</p>
     */
    private long redisTimeoutMillis = 200L;

    /**
     * 规则列表，按路径前缀匹配，最长的前缀优先
     */
    private List<Rule> rules = new ArrayList<Rule>() {{
        // 项目申报：申报季主战场。令牌桶按 120 QPS 补充、允许 60 个突发，
        // 等于「平时宽松、瞬时洪峰能吸收，持续打满才拒绝」
        Rule apply = new Rule();
        apply.setPath("/project/**");
        apply.setQps(120);
        apply.setBurst(60);
        add(apply);

        // 登录：只做总量控制，防的是撞库脚本把连接池打满
        Rule login = new Rule();
        login.setPath("/auth/**");
        login.setQps(30);
        login.setBurst(20);
        add(login);

        // 其余接口兜底，防止某个被人写错的循环把整个网关拖死
        Rule fallback = new Rule();
        fallback.setPath("/**");
        fallback.setQps(300);
        fallback.setBurst(100);
        add(fallback);
    }};

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public long getRedisTimeoutMillis() {
        return redisTimeoutMillis;
    }

    public void setRedisTimeoutMillis(long redisTimeoutMillis) {
        this.redisTimeoutMillis = redisTimeoutMillis;
    }

    public List<Rule> getRules() {
        return rules;
    }

    public void setRules(List<Rule> rules) {
        this.rules = rules;
    }

    /**
     * 单条限流规则
     */
    public static class Rule {

        /**
         * 路径前缀，支持 /xxx/** 写法
         */
        private String path;

        /**
         * 每秒补充的令牌数，即稳态放行速率
         */
        private double qps = 50;

        /**
         * 桶容量，即允许的瞬时突发量
         */
        private int burst = 50;

        public String getPath() {
            return path;
        }

        public void setPath(String path) {
            this.path = path;
        }

        public double getQps() {
            return qps;
        }

        public void setQps(double qps) {
            this.qps = qps;
        }

        public int getBurst() {
            return burst;
        }

        public void setBurst(int burst) {
            this.burst = burst;
        }
    }
}
