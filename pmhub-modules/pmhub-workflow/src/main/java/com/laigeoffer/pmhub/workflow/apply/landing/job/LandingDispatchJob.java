package com.laigeoffer.pmhub.workflow.apply.landing.job;

import com.laigeoffer.pmhub.workflow.apply.landing.service.IApplyLandingDispatchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 落地任务投递补偿 Job。
 * <p>
 * fixedDelay 保证上一轮执行完才开下一轮，多实例并发由投递表条件更新抢占控制。
 *
 * @author pmhub
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LandingDispatchJob {

    private final IApplyLandingDispatchService landingDispatchService;

    /**
     * 定时扫描到期待投递记录并投递到项目服务。
     */
    @Scheduled(fixedDelayString = "${pmhub.landing-dispatch.interval-ms:60000}",
            initialDelayString = "${pmhub.landing-dispatch.initial-delay-ms:15000}")
    public void dispatchPending() {
        try {
            // 1. 执行一轮扫描投递
            landingDispatchService.dispatchPending();
        } catch (Exception e) {
            // 2. 单轮异常只记日志，避免影响下一轮调度
            log.error("[落地投递] 投递补偿任务执行异常", e);
        }
    }
}