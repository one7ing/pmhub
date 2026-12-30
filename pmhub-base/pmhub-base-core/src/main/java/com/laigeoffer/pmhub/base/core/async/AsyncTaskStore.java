package com.laigeoffer.pmhub.base.core.async;

import java.util.Date;
import java.util.List;

/**
 * 异步任务存储 SPI：三服务各自用本库任务表实现。
 *
 * @author pmhub
 */
public interface AsyncTaskStore {

    /**
     * 插入新任务（id 由引擎生成并传入）。
     */
    void insert(AsyncTaskRecord record);

    /**
     * 按运行中去重键查询未删除任务。
     */
    AsyncTaskRecord findByDedupKey(String dedupKey);

    /**
     * 按任务ID查询未删除任务。
     */
    AsyncTaskRecord findById(String taskId);

    /**
     * 条件更新 PENDING -> RUNNING，返回是否抢占成功。
     */
    boolean markRunning(String taskId, Date now);

    /**
     * 条件更新 RUNNING -> 终态，同时清空 dedup_key。返回是否更新成功。
     */
    boolean finish(String taskId, String status, int totalCount, int successCount, int failCount,
                   String resultFileId, String errorFileId, String errorMessage,
                   Date resultExpireTime, Date finishTime);

    /**
     * 当前用户任务分页（按创建时间倒序）。
     *
     * @param bizType  精确业务类型，可为空
     * @param bizTypes 分类下的业务类型集合，可为空
     * @param status   状态，可为空
     */
    AsyncTaskRecordPage page(Long userId, int pageNum, int pageSize,
                             String bizType, List<String> bizTypes, String status);

    /**
     * 查询当前用户全部未删除任务（用于分类汇总）。
     */
    List<AsyncTaskRecord> listByUser(Long userId);

    /**
     * 查询过期未销毁的终态任务。
     */
    List<AsyncTaskRecord> listExpired(Date now);

    /**
     * 启动恢复：把残留 RUNNING 任务标记失败并释放 dedup_key，返回被恢复的任务（含旧 dedupKey 供清理 Redis）。
     */
    List<AsyncTaskRecord> recoverStuckRunning(Date now, String errorMessage);

    /**
     * 条件标记已销毁（destroyed=0 -> 1）。
     */
    boolean markDestroyed(String taskId, Date now);

    /**
     * 逻辑删除本人终态任务。
     */
    boolean logicalDelete(String taskId, Long userId, Date now);

    /**
     * 仅清空 dedup_key（异常兜底）。
     */
    boolean clearDedupKey(String taskId);
}