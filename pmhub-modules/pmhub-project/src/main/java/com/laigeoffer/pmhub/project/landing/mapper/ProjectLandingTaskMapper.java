package com.laigeoffer.pmhub.project.landing.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.laigeoffer.pmhub.project.landing.domain.ProjectLandingTask;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;

/**
 * 项目服务落地任务 Mapper。
 *
 * @author pmhub
 */
public interface ProjectLandingTaskMapper extends BaseMapper<ProjectLandingTask> {

    /**
     * 扫描到期待处理的落地任务。
     *
     * @param limit 每批条数
     * @return 待处理任务
     */
    List<ProjectLandingTask> selectCandidates(@Param("limit") int limit);

    /**
     * 条件更新抢占任务，抢占成功返回影响行数 1。
     *
     * @param id        任务 id
     * @param lockUntil 抢占到期时间
     * @return 影响行数
     */
    int claim(@Param("id") String id, @Param("lockUntil") Date lockUntil);

    /**
     * 标记任务成功。
     *
     * @param id          任务 id
     * @param projectId   结果项目 id
     * @param finishedTime 完成时间
     * @return 影响行数
     */
    int markSuccess(@Param("id") String id, @Param("projectId") String projectId,
                    @Param("finishedTime") Date finishedTime);

    /**
     * 记录一次失败并更新状态、下次重试时间。
     *
     * @param id          任务 id
     * @param status      目标状态
     * @param nextTime    下次重试时间
     * @param error       失败原因
     * @param finishedTime 进入终态时间，未转人工时为空
     * @return 影响行数
     */
    int markFailed(@Param("id") String id, @Param("status") int status,
                   @Param("nextTime") Date nextTime, @Param("error") String error,
                   @Param("finishedTime") Date finishedTime);

    /**
     * 人工重试：只把失败转人工的任务重置为待处理。
     *
     * @param id 任务 id
     * @return 影响行数
     */
    int resetForRetry(@Param("id") String id);
}