package com.laigeoffer.pmhub.workflow.apply.support;

import com.laigeoffer.pmhub.workflow.apply.domain.ApprovalNode;
import com.laigeoffer.pmhub.workflow.apply.enums.NodeStatusEnum;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 节点整体状态推导测试。
 */
class ApprovalNodeStatusResolverTest {

    private static ApprovalNode row(int multiMode, int status) {
        ApprovalNode node = new ApprovalNode();
        node.setMultiMode(multiMode);
        node.setStatus(status);
        return node;
    }

    @Test
    void derive_anyRejected_shouldBeRejected() {
        assertEquals(NodeStatusEnum.REJECTED, ApprovalNodeStatusResolver.derive(
                Arrays.asList(row(1, 1), row(1, 2))));
    }

    @Test
    void derive_allPassed_shouldBePassed() {
        assertEquals(NodeStatusEnum.PASSED, ApprovalNodeStatusResolver.derive(
                Arrays.asList(row(1, 1), row(1, 1))));
    }

    @Test
    void derive_orsignOnePassedRestCanceled_shouldBePassed() {
        assertEquals(NodeStatusEnum.PASSED, ApprovalNodeStatusResolver.derive(
                Arrays.asList(row(2, 1), row(2, 3))));
    }

    @Test
    void derive_pendingOrWaiting_shouldBeProcessing() {
        assertEquals(NodeStatusEnum.PROCESSING, ApprovalNodeStatusResolver.derive(
                Arrays.asList(row(3, 1), row(3, 0), row(3, 5))));
    }

    @Test
    void derive_allNotStarted_shouldBeNotStarted() {
        assertEquals(NodeStatusEnum.NOT_STARTED, ApprovalNodeStatusResolver.derive(
                Arrays.asList(row(1, 6), row(1, 6))));
    }

    @Test
    void derive_allCanceled_shouldBeCanceled() {
        assertEquals(NodeStatusEnum.CANCELED, ApprovalNodeStatusResolver.derive(
                Arrays.asList(row(1, 3), row(1, 3))));
    }

    @Test
    void derive_empty_shouldBeNotStarted() {
        assertEquals(NodeStatusEnum.NOT_STARTED,
                ApprovalNodeStatusResolver.derive(Collections.emptyList()));
    }
}