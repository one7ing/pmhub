package com.laigeoffer.pmhub.workflow.apply.landing.mapper;

import com.laigeoffer.pmhub.base.core.mapper.BaseMapperPlus;
import com.laigeoffer.pmhub.workflow.apply.landing.domain.ApplyLandingDispatch;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;

/**
 * 落地任务投递表 Mapper。
 *
 * @author pmhub
 */
public interface ApplyLandingDispatchMapper extends BaseMapperPlus<ApplyLandingDispatchMapper, ApplyLandingDispatch, ApplyLandingDispatch> {

    /**
     * 查询到期可投递的记录。
     *
     * @param limit 每批条数
     * @return 待投递记录
     */
    List<ApplyLandingDispatch> selectCandidates(@Param("limit") int limit);

    /**
     * 条件更新抢占一条待投递记录，把 next_time 推到未来作为短租约。
     *
     * @param id      投递记录 id
     * @param lockUntil 抢占截止时间
     * @return 影响行数，1 表示抢占成功
     */
    int claim(@Param("id") String id, @Param("lockUntil") Date lockUntil);

    /**
     * 标记项目服务已接收。
     *
     * @param id            投递记录 id
     * @param deliveredTime 接收时间
     * @return 影响行数
     */
    int markDelivered(@Param("id") String id, @Param("deliveredTime") Date deliveredTime);

    /**
     * 记录一次投递失败，写入下次重试时间或人工状态。
     *
     * @param id       投递记录 id
     * @param status   目标状态
     * @param nextTime 下次投递时间，转人工时为空
     * @param error    失败原因
     * @return 影响行数
     */
    int markFailed(@Param("id") String id,
                   @Param("status") int status,
                   @Param("nextTime") Date nextTime,
                   @Param("error") String error);

    /**
     * 人工重投：把投递失败待人工记录重置为待投递。
     *
     * @param id 投递记录 id
     * @return 影响行数，1 表示重置成功
     */
    int resetForResend(@Param("id") String id);
}