package com.laigeoffer.pmhub.workflow.apply.mapper;

import com.laigeoffer.pmhub.base.core.mapper.BaseMapperPlus;
import com.laigeoffer.pmhub.workflow.apply.domain.ApprovalNode;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 审批节点快照 Mapper。
 * <p>
 * 写操作统一配合主表行锁使用：Service 先锁 pmhub_apply 行，再当前读本轮快照，
 * 最后用带 status 条件的 update 做幂等兜底。下面所有查询/更新方法都只操作快照表，
 * 不读取流程配置。
 *
 * @author pmhub
 */
public interface ApprovalNodeMapper extends BaseMapperPlus<ApprovalNodeMapper, ApprovalNode, ApprovalNode> {

    /**
     * 条件通过：只更新本人待处理行。
     *
     * @param id         快照行 id
     * @param approverId 审批人 user_id
     * @param comment    审批意见
     * @return 影响行数，0 表示已被处理
     */
    int passIfPending(@Param("id") String id,
                      @Param("approverId") Long approverId,
                      @Param("comment") String comment);

    /**
     * 条件驳回：只更新本人待处理行。
     *
     * @param id         快照行 id
     * @param approverId 审批人 user_id
     * @param comment    驳回原因
     * @return 影响行数，0 表示已被处理
     */
    int rejectIfPending(@Param("id") String id,
                        @Param("approverId") Long approverId,
                        @Param("comment") String comment);

    /**
     * 当前读某一轮的全部节点行（加行锁），按 seq、节点内顺序、userId 排序。
     *
     * @param applyId 申报单 id
     * @param round   轮次
     * @return 本轮快照行
     */
    List<ApprovalNode> selectRoundRowsForUpdate(@Param("applyId") String applyId,
                                                @Param("round") Integer round);

    /**
     * 按 seq 顺序查某一轮快照（不加锁，供展示/测试使用）。
     *
     * @param applyId 申报单 id
     * @param round   轮次
     * @return 本轮快照行
     */
    List<ApprovalNode> selectByRoundOrdered(@Param("applyId") String applyId,
                                            @Param("round") Integer round);

    /**
     * 查整张单子所有轮次的快照，按轮次、seq、节点内顺序升序（时间线使用）。
     *
     * @param applyId 申报单 id
     * @return 所有轮次快照行
     */
    List<ApprovalNode> selectByApplyOrdered(@Param("applyId") String applyId);

    /**
     * 查当前轮当前节点下某个审批人的行（详情页 canApprove/myTaskStatus 使用）。
     *
     * @param applyId    申报单 id
     * @param round      轮次
     * @param nodeCode   当前节点编码
     * @param approverId 审批人 user_id
     * @return 快照行，不存在返回 null
     */
    ApprovalNode selectCurrentUserRow(@Param("applyId") String applyId,
                                      @Param("round") Integer round,
                                      @Param("nodeCode") String nodeCode,
                                      @Param("approverId") Long approverId);

    /**
     * 或签通过后取消同节点其余待处理行。
     *
     * @param applyId   申报单 id
     * @param round     轮次
     * @param nodeCode  节点编码
     * @param excludeId 已通过的行 id
     * @return 影响行数
     */
    int cancelOtherPending(@Param("applyId") String applyId,
                           @Param("round") Integer round,
                           @Param("nodeCode") String nodeCode,
                           @Param("excludeId") String excludeId);

    /**
     * 整单驳回或撤回时取消本轮全部未处理行（待处理、等待中、未开始）。
     *
     * @param applyId 申报单 id
     * @param round   轮次
     * @return 影响行数
     */
    int cancelRoundPending(@Param("applyId") String applyId,
                           @Param("round") Integer round);

    /**
     * 激活后续节点（单人/会签/或签）：把该节点所有未开始行改为待处理。
     *
     * @param applyId  申报单 id
     * @param round    轮次
     * @param nodeCode 节点编码
     * @return 影响行数
     */
    int activateNodeAll(@Param("applyId") String applyId,
                        @Param("round") Integer round,
                        @Param("nodeCode") String nodeCode);

    /**
     * 激活后续节点（依次审批）：order=1 改为待处理，其余未开始改为等待中。
     *
     * @param applyId  申报单 id
     * @param round    轮次
     * @param nodeCode 节点编码
     * @return 影响行数
     */
    int activateNodeSequential(@Param("applyId") String applyId,
                               @Param("round") Integer round,
                               @Param("nodeCode") String nodeCode);

    /**
     * 依次审批：把下一个等待中的行改为待处理。
     *
     * @param id 快照行 id
     * @return 影响行数
     */
    int activateWaiting(@Param("id") String id);

    /**
     * 我的待办数量（快照口径：本轮当前节点且本人待处理）。
     *
     * @param approverId 审批人 user_id
     * @return 待办数
     */
    int countTodoByApprover(@Param("approverId") Long approverId);
}