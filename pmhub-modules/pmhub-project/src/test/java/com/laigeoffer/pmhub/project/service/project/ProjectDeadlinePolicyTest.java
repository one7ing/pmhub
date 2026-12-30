package com.laigeoffer.pmhub.project.service.project;

import org.junit.jupiter.api.Test;

import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 项目级到期判断边界测试（已逾期 / 近 3 天到期）。
 */
class ProjectDeadlinePolicyTest {

    private static final long DAY = 24L * 60 * 60 * 1000;

    private final Date now = new Date(1_700_000_000_000L);

    private Date offsetDays(int days) {
        return new Date(now.getTime() + days * DAY);
    }

    @Test
    void nullEndTimeShouldNotBeOverdueOrDueSoon() {
        assertFalse(ProjectDeadlinePolicy.isOverdue(null, 1, now));
        assertFalse(ProjectDeadlinePolicy.isDueSoon(null, 1, now));
    }

    @Test
    void activeProjectBeforeNowShouldBeOverdue() {
        assertTrue(ProjectDeadlinePolicy.isOverdue(offsetDays(-1), 1, now));
        assertFalse(ProjectDeadlinePolicy.isDueSoon(offsetDays(-1), 1, now));
    }

    @Test
    void finishedProjectShouldNotBeOverdueOrDueSoon() {
        assertFalse(ProjectDeadlinePolicy.isOverdue(offsetDays(-1), 3, now));
        assertFalse(ProjectDeadlinePolicy.isDueSoon(offsetDays(1), 3, now));
    }

    @Test
    void terminatedProjectShouldNotBeOverdueOrDueSoon() {
        assertFalse(ProjectDeadlinePolicy.isOverdue(offsetDays(-1), 9, now));
        assertFalse(ProjectDeadlinePolicy.isDueSoon(offsetDays(1), 9, now));
    }

    @Test
    void endTimeEqualsNowShouldBeDueSoonButNotOverdue() {
        assertFalse(ProjectDeadlinePolicy.isOverdue(now, 1, now));
        assertTrue(ProjectDeadlinePolicy.isDueSoon(now, 1, now));
    }

    @Test
    void exactlyThreeDaysLaterShouldBeDueSoonBoundary() {
        assertTrue(ProjectDeadlinePolicy.isDueSoon(new Date(now.getTime() + 3 * DAY), 1, now));
    }

    @Test
    void fourDaysLaterShouldNotBeDueSoon() {
        assertFalse(ProjectDeadlinePolicy.isDueSoon(new Date(now.getTime() + 3 * DAY + 1), 1, now));
    }

    @Test
    void nullRunStageShouldBeTreatedAsActive() {
        assertTrue(ProjectDeadlinePolicy.isActiveStage(null));
        assertTrue(ProjectDeadlinePolicy.isOverdue(offsetDays(-1), null, now));
    }
}