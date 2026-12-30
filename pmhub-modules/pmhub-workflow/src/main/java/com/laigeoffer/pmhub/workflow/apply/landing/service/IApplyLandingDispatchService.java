package com.laigeoffer.pmhub.workflow.apply.landing.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.laigeoffer.pmhub.workflow.apply.landing.domain.ApplyLandingDispatch;

/**
 * 落地任务投递服务。
 *
 * @author pmhub
 */
public interface IApplyLandingDispatchService {

    /**
     * 审批通过时在事务内创建投递记录。
     *
     * @param applyId 申报单 id
     * @return 新建或已存在的投递记录 id；终审动作为 NONE 返回 null
     */
    String createForApproved(String applyId);

    /**
     * 异步尝试投递一次，失败由定时任务兜底。
     *
     * @param dispatchId 投递记录 id
     */
    void dispatchAsync(String dispatchId);

    /**
     * 同步投递一条记录。
     *
     * @param dispatchId 投递记录 id
     * @return true 表示本次投递成功或无需投递
     */
    boolean dispatchOne(String dispatchId);

    /**
     * 扫描到期记录并投递一批。
     *
     * @return 本轮成功投递条数
     */
    int dispatchPending();

    /**
     * 分页查询投递任务。
     *
     * @param pageNum  页码
     * @param pageSize 每页条数
     * @param status   状态
     * @param keyword  关键词
     * @return 分页结果
     */
    IPage<ApplyLandingDispatch> page(int pageNum, int pageSize, Integer status, String keyword);

    /**
     * 人工重新投递，仅允许投递失败待人工状态。
     *
     * @param id 投递记录 id
     * @return 是否已重新提交
     */
    boolean resend(String id);
}