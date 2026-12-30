package com.laigeoffer.pmhub.project;

import com.laigeoffer.pmhub.base.security.annotation.EnableCustomConfig;
import com.laigeoffer.pmhub.base.security.annotation.EnablePmFeignClients;
import com.laigeoffer.pmhub.base.swagger.annotation.EnableCustomSwagger2;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * @author canghe
 * @description 项目管理模块
 * @create 2024-04-25-17:23
 */
@EnableCustomConfig
@EnablePmFeignClients
@EnableCustomSwagger2
// 本模块 job 包下 4 个 @Scheduled 定时任务（待逾期提醒 / 已逾期提醒 / 逾期状态流转 / 周提醒）
// 必须靠这个注解才会被注册，原来漏了，任务一直没跑过
@EnableScheduling
@SpringBootApplication
public class PmHubProjectApplication {
    public static void main(String[] args) {
        SpringApplication.run(PmHubProjectApplication.class, args);
    }
}