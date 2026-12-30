package com.laigeoffer.pmhub.workflow.notify.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.laigeoffer.pmhub.base.core.core.domain.PageQuery;
import com.laigeoffer.pmhub.workflow.notify.domain.NotifyMessage;
import com.laigeoffer.pmhub.workflow.notify.domain.NotifyRequest;

/**
 * 通用通知服务。
 * <p>
 * 统一负责站内通知写入、外部发件箱入队，以及当前用户站内通知查询。
 * 通知失败只记录日志，不向业务调用方抛出异常。
 *
 * @author pmhub
 */
public interface INotifyService {

    /**
     * 发送一条通知：同步写站内通知，并按启用渠道写入外部发件箱。
     *
     * @param request 通知请求
     */
    void send(NotifyRequest request);

    /**
     * 查询当前用户的站内通知。
     *
     * @param pageQuery 分页参数
     * @param readFlag  0 未读 / 1 已读 / null 全部
     * @return 站内通知分页
     */
    IPage<NotifyMessage> pageMine(PageQuery pageQuery, Integer readFlag);

    /**
     * 标记当前用户的一条站内通知为已读。
     *
     * @param id 通知 id
     */
    void markRead(String id);

    /**
     * 统计当前用户的未读站内通知数量。
     *
     * @return 未读数
     */
    int countUnread();
}