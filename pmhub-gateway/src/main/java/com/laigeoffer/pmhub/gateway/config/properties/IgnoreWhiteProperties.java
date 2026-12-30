package com.laigeoffer.pmhub.gateway.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

/**
 * 放行白名单配置
 *
 * @author canghe
 */
@Configuration
@RefreshScope
@ConfigurationProperties(prefix = "security.ignore")
public class IgnoreWhiteProperties
{
    /**
     * 放行白名单配置，网关不校验此处的白名单
     * 默认值可在本地生效，Nacos 可动态覆盖
     */
    private List<String> whites = new ArrayList<String>() {{
        // 认证模块（登录/注册/登出/刷新）
        // 注意：这里只放「本来就该匿名访问」的入口。
        // 业务接口一律不放行——放行一个业务接口等于对外开一个无需登录的数据出口。
        add("/auth/login");
        add("/auth/logout");
        add("/auth/register");
        add("/auth/refresh");
        // 验证码
        add("/captcha/**");
        add("/code");
        // Swagger / Knife4j 文档
        add("/swagger-ui/**");
        add("/swagger-resources/**");
        add("/v2/api-docs");
        add("/v3/api-docs");
        add("/doc.html");
        add("/webjars/**");
        // Actuator 监控端点
        add("/actuator/**");
        // 前端静态资源
        add("/");
        add("/*.html");
        add("/**/*.html");
        add("/**/*.css");
        add("/**/*.js");
        add("/**/*.png");
        add("/**/*.jpg");
        add("/**/*.ico");
        add("/**/*.woff");
        add("/**/*.woff2");
        add("/**/*.ttf");
        add("/**/*.svg");
        // 注册中心健康检查
        add("/**/heartbeat");
    }};

    public List<String> getWhites()
    {
        return whites;
    }

    public void setWhites(List<String> whites)
    {
        this.whites = whites;
    }
}
