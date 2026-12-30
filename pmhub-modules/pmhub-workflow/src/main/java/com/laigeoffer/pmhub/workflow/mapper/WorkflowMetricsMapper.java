package com.laigeoffer.pmhub.workflow.mapper;

import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * 审批业务指标的统计查询。
 * <p>
 * 指标只看"当前有多少、最老的等了多久"，不碰审批链路本身，
 * 所以单独一个 Mapper，SQL 落在 mapper/metrics/WorkflowMetricsMapper.xml。
 *
 * @author pmhub
 */
public interface WorkflowMetricsMapper {

    /** 当前待审节点数（status = 0） */
    Long countPendingNodes();

    /** 最老一条待审节点的创建时间，没有待办时返回 null */
    Date minPendingNodeCreatedTime();

    /** 审批通过后待投递的落地任务数（dispatch 表 status = 0） */
    Long countLandingDispatchPending();

    /** 投递失败、已转人工处理的落地任务数（dispatch 表 status = 2） */
    Long countLandingDispatchFailed();

    /** 未删除的申报单总数 */
    Long countApplies();

    /** 今日新增的未删除申报单数 */
    Long countAppliesCreatedToday();

    /**
     * 发件箱按「渠道 + 状态」分组统计，只取待发(0)和转人工(2)。
     * <p>
     * 已发送和已跳过不计入：前者是历史，后者是业务判定不用发（没填邮箱），
     * 都不是"欠着没送"的东西，放进积压指标只会让人误判。
     */
    List<Map<String, Object>> countOutboxByChannelAndStatus();

    /** 最老一条待发通知的创建时间，没有则返回 null */
    Date minOutboxPendingCreatedTime();

    /** 最老一条待投递/投递失败落地任务的创建时间，没有则返回 null */
    Date minLandingDispatchCreatedTime();
}
