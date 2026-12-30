package com.laigeoffer.pmhub.workflow.apply.job;

import com.laigeoffer.pmhub.workflow.apply.service.ApplyFileRegisterService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 申报附件登记文件中心重试任务：每分钟扫描待登记记录，按指数退避重试。
 *
 * @author pmhub
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ApplyFileRegisterRetryJob {

    private final ApplyFileRegisterService applyFileRegisterService;

    /**
     * 定时补偿登记失败的申报附件，异常只记录日志，避免中断后续调度。
     */
    @Scheduled(fixedDelayString = "${pmhub.file-register.retry-interval-ms:60000}", initialDelay = 30_000L)
    public void retryPendingRegistrations() {
        try {
            applyFileRegisterService.retryDue();
        } catch (Exception e) {
            log.warn("申报附件登记重试任务执行异常", e);
        }
    }
}