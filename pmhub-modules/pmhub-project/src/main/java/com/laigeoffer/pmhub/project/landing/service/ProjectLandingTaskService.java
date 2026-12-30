package com.laigeoffer.pmhub.project.landing.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.laigeoffer.pmhub.project.landing.domain.dto.LandingTaskSubmitDTO;
import com.laigeoffer.pmhub.project.landing.domain.vo.LandingTaskAcceptVO;
import com.laigeoffer.pmhub.project.landing.domain.vo.LandingTaskPageVO;

/**
 * 项目服务落地任务服务。
 *
 * @author pmhub
 */
public interface ProjectLandingTaskService {

    /**
     * 接收申报服务投递的落地任务，按 applyId 幂等。
     *
     * @param dto 投递入参
     * @return 接收结果
     */
    LandingTaskAcceptVO accept(LandingTaskSubmitDTO dto);

    /**
     * 异步执行一条任务。
     *
     * @param taskId 任务 id
     */
    void processAsync(String taskId);

    /**
     * 尝试执行一条待处理任务。
     *
     * @param taskId 任务 id
     * @return 是否执行成功或被其他实例抢占
     */
    boolean processOne(String taskId);

    /**
     * 扫描并处理到期待处理任务。
     *
     * @return 本轮成功处理条数
     */
    int processPending();

    /**
     * 落地任务分页。
     *
     * @param pageNum    页码
     * @param pageSize   每页条数
     * @param status     状态筛选
     * @param postAction 终审动作筛选
     * @param keyword    关键词
     * @return 分页结果
     */
    IPage<LandingTaskPageVO> page(int pageNum, int pageSize, Integer status, String postAction, String keyword);

    /**
     * 人工重试失败转人工的任务。
     *
     * @param id 任务 id
     * @return 是否已重新提交
     */
    boolean manualRetry(String id);
}