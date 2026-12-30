package com.laigeoffer.pmhub.workflow.notify.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.laigeoffer.pmhub.base.core.core.domain.PageQuery;
import com.laigeoffer.pmhub.workflow.notify.domain.NotifyOutbox;

import java.util.List;

/**
 * 外部通知发件箱。
 * <p>
 * {@link #enqueueRaw} 只写库不发，{@link #dispatch} 由定时任务扫描并发送。
 *
 * @author pmhub
 */
public interface INotifyOutboxService {

    /**
     * 入队一条外部通知，标题正文由调用方提供。
     *
     * @param bizType      业务类型
     * @param bizId        业务对象 id
     * @param round        轮次，没有就传 1
     * @param receiverId   接收人
     * @param receiverName 接收人姓名
     * @param title        标题
     * @param content      正文
     */
    void enqueueRaw(String bizType, String bizId, int round, Long receiverId, String receiverName,
                    String title, String content);

    /**
     * 扫描并发送一批到点的记录。由定时任务调。
     *
     * @return 本轮捞到的条数
     */
    int dispatch();

    /**
     * 清理已发送和已跳过且超过保留期的历史记录。
     *
     * @return 删除条数
     */
    int cleanup();

    /**
     * 发件箱列表，只按状态和渠道筛选。
     *
     * @param pageQuery 分页参数
     * @param status    状态，空为全部
     * @param channel   渠道，空为全部
     * @return 分页结果
     */
    IPage<NotifyOutbox> page(PageQuery pageQuery, Integer status, String channel);

    /**
     * 人工重发：只允许失败待处理记录重置为待发送，由 Job 下一轮发送。
     *
     * @return 是否重置成功
     */
    boolean resend(Long id);
}