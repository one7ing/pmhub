package com.laigeoffer.pmhub.project.landing.job;

import com.laigeoffer.pmhub.project.landing.service.ProjectLandingTaskService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 项目服务落地任务补偿 Job。
 *
 * @author pmhub
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ProjectLandingTaskJob {

    private final ProjectLandingTaskService projectLandingTaskService;

    /**
     * 定时扫描待处理落地任务，固定延迟避免上一轮未结束又起一轮。
     */
    @Scheduled(fixedDelayString = "${pmhub.landing-task.interval-ms:30000}", initialDelay = 15000L)
    public void processPending() {
        try {
            // 扫描并执行到期任务，失败任务按退避时间重新入队
            projectLandingTaskService.processPending();
        } catch (Exception e) {
            log.error("[落地任务] 补偿 Job 执行异常", e);
            throw e;
        }
    }
}