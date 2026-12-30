package com.laigeoffer.pmhub.project.service.project;

import java.util.Date;
import java.util.concurrent.TimeUnit;

/**
 * 项目到期判断策略：已逾期 / 近 3 天到期。
 * <p>
 * 口径与 ProjectMapper.xml 中 deadlineStatus 筛选 SQL 保持一致：
 * 仅未结项(3)、未终止(9)且设置了结束时间的项目参与判断。
 */
public final class ProjectDeadlinePolicy {

    /** 近 N 天到期 */
    private static final int DUE_SOON_DAYS = 3;
    /** 已结项 */
    private static final int RUN_STAGE_FINISHED = 3;
    /** 已终止 */
    private static final int RUN_STAGE_TERMINATED = 9;

    private ProjectDeadlinePolicy() {
    }

    /**
     * 项目是否处于需要关注的有效执行阶段（未结项、未终止）。
     */
    public static boolean isActiveStage(Integer runStage) {
        return runStage == null
                || (runStage != RUN_STAGE_FINISHED && runStage != RUN_STAGE_TERMINATED);
    }

    /**
     * 项目是否已逾期：有效执行阶段、设置了结束时间且结束时间早于当前时间。
     */
    public static boolean isOverdue(Date closeEndTime, Integer runStage, Date now) {
        if (closeEndTime == null || now == null || !isActiveStage(runStage)) {
            return false;
        }
        return closeEndTime.before(now);
    }

    /**
     * 项目是否近 3 天到期：结束时间在当前时间至 3 天后之间（含边界）。
     */
    public static boolean isDueSoon(Date closeEndTime, Integer runStage, Date now) {
        if (closeEndTime == null || now == null || !isActiveStage(runStage)) {
            return false;
        }
        if (closeEndTime.before(now)) {
            return false;
        }
        long dueSoonEnd = now.getTime() + TimeUnit.DAYS.toMillis(DUE_SOON_DAYS);
        return closeEndTime.getTime() <= dueSoonEnd;
    }
}