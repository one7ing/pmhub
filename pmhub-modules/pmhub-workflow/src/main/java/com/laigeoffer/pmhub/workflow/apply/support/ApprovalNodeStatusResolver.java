package com.laigeoffer.pmhub.workflow.apply.support;

import com.laigeoffer.pmhub.workflow.apply.domain.ApprovalNode;
import com.laigeoffer.pmhub.workflow.apply.enums.NodeHandleStatusEnum;
import com.laigeoffer.pmhub.workflow.apply.enums.NodeStatusEnum;

import java.util.List;

/**
 * 节点整体状态推导。
 * <p>
 * 快照表一人一行，节点的整体状态不单独落库，由同轮同 seq 的行按固定规则推导：
 * 任一行驳回则节点驳回；全部通过或或签已有通过则节点通过；存在待处理/等待中为处理中；
 * 全部未开始为未开始；全部取消为已取消。
 *
 * @author pmhub
 */
public final class ApprovalNodeStatusResolver {

    private ApprovalNodeStatusResolver() {
    }

    /**
     * 推导节点整体状态。
     *
     * @param rows 同轮同 seq 的审批人行
     * @return 节点整体状态
     */
    public static NodeStatusEnum derive(List<ApprovalNode> rows) {
        if (rows == null || rows.isEmpty()) {
            return NodeStatusEnum.NOT_STARTED;
        }
        boolean anyReject = false;
        boolean anyPass = false;
        boolean allPass = true;
        boolean anyProcessing = false;
        boolean allNotStarted = true;
        boolean allCanceled = true;
        boolean anySinglePassMulti = false;
        for (ApprovalNode row : rows) {
            int status = row.getStatus() == null ? NodeHandleStatusEnum.NOT_STARTED.getCode() : row.getStatus();
            if (status == NodeHandleStatusEnum.REJECT.getCode()) {
                anyReject = true;
            }
            if (status == NodeHandleStatusEnum.PASS.getCode()) {
                anyPass = true;
                anySinglePassMulti = true;
            } else {
                allPass = false;
            }
            if (status == NodeHandleStatusEnum.PENDING.getCode()
                    || status == NodeHandleStatusEnum.WAITING.getCode()) {
                anyProcessing = true;
            }
            if (status != NodeHandleStatusEnum.NOT_STARTED.getCode()) {
                allNotStarted = false;
            }
            if (status != NodeHandleStatusEnum.CANCELED.getCode()) {
                allCanceled = false;
            }
        }
        if (anyReject) {
            return NodeStatusEnum.REJECTED;
        }
        if (allPass) {
            return NodeStatusEnum.PASSED;
        }
        if (anyProcessing) {
            return NodeStatusEnum.PROCESSING;
        }
        if (allNotStarted) {
            return NodeStatusEnum.NOT_STARTED;
        }
        if (allCanceled) {
            return NodeStatusEnum.CANCELED;
        }
        // 或签：一人通过，同节点其余行已是已取消
        if (anySinglePassMulti && isOrSignCompleted(rows)) {
            return NodeStatusEnum.PASSED;
        }
        return NodeStatusEnum.PROCESSING;
    }

    /**
     * 判断是否满足“或签一人通过其余取消”。
     *
     * @param rows 同节点行
     * @return 是否完成
     */
    private static boolean isOrSignCompleted(List<ApprovalNode> rows) {
        for (ApprovalNode row : rows) {
            if (row.getMultiMode() != null && row.getMultiMode() == 2) {
                boolean passed = false;
                for (ApprovalNode item : rows) {
                    if (item.getStatus() != null && item.getStatus() == NodeHandleStatusEnum.PASS.getCode()) {
                        passed = true;
                        break;
                    }
                }
                return passed;
            }
        }
        return false;
    }
}