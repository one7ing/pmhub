package com.laigeoffer.pmhub.monitor;

import com.laigeoffer.pmhub.base.datasource.config.DruidConfig;
import com.laigeoffer.pmhub.base.datasource.properties.DruidProperties;
import com.laigeoffer.pmhub.base.security.annotation.EnablePmFeignClients;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 监控聚合层。
 * <p>
 * 不内嵌 Spring Boot Admin 面板，不做 Prometheus 告警评估；
 * 本服务负责发现 Nacos 实例、代理读取 Actuator 指标、通过内部接口聚合业务健康度，
 * 告警数据独立存放在 pmhub_monitor，展示界面由 pmhub-web 自建。
 * <p>
 * 这里仍不用 {@code @EnableCustomConfig}，只显式扫描告警 Mapper，
 * 避免把其他业务模块的 Mapper 一起扫进来；业务数字全部走内部接口，不访问业务库。
 * <p>
 * 数据源配置类在基础模块的 spring.factories 中声明为自动配置，会被默认组件扫描排除；
 * 这里显式 @Import，确保 Druid 数据源在 DataSourceAutoConfiguration 之前注册，
 * 避免 Spring Boot 再创建一个无 url 的默认数据源。
 *
 * @author pmhub
 */
@EnablePmFeignClients
@EnableScheduling
@RefreshScope
@Import({DruidConfig.class, DruidProperties.class})
@MapperScan("com.laigeoffer.pmhub.monitor.alert.mapper")
@SpringBootApplication(scanBasePackages = "com.laigeoffer.pmhub")
public class PmHubMonitorApplication {

    public static void main(String[] args) {
        SpringApplication.run(PmHubMonitorApplication.class, args);
    }
}