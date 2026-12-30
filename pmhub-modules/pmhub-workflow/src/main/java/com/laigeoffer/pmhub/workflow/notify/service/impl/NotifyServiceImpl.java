package com.laigeoffer.pmhub.workflow.notify.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.laigeoffer.pmhub.base.core.core.domain.PageQuery;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.workflow.notify.domain.NotifyMessage;
import com.laigeoffer.pmhub.workflow.notify.domain.NotifyRequest;
import com.laigeoffer.pmhub.workflow.notify.mapper.NotifyMessageMapper;
import com.laigeoffer.pmhub.workflow.notify.service.INotifyOutboxService;
import com.laigeoffer.pmhub.workflow.notify.service.INotifyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Date;

/**
 * 通用通知服务实现。
 * <p>
 * 站内通知同步写入，外部通知按启用渠道写入发件箱；两条链路分别捕获异常，
 * 任何一条失败都不影响另一条，也不向业务调用方抛出。
 *
 * @author pmhub
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotifyServiceImpl implements INotifyService {

    /** 站内通知标题最大长度，与表字段保持一致 */
    private static final int MESSAGE_TITLE_MAX_LEN = 200;

    /** 站内通知正文最大长度，与表字段保持一致 */
    private static final int MESSAGE_CONTENT_MAX_LEN = 1000;

    /** 站内通知 Mapper */
    private final NotifyMessageMapper notifyMessageMapper;

    /** 外部通知发件箱服务 */
    private final INotifyOutboxService notifyOutboxService;

    /**
     * 发送一条通知，站内与外部两条链路分别尽力执行。
     *
     * @param request 通知请求
     */
    @Override
    public void send(NotifyRequest request) {
        // 请求不完整时直接返回，通知层不对业务做兜底文案
        if (!isValid(request)) {
            log.warn("[通知] 请求参数不完整，跳过发送：{}", request);
            return;
        }
        // 先写站内通知，失败只记录日志，继续尝试外部渠道
        saveMessage(request);
        // 再写外部发件箱，内部已捕获异常，这里再兜一层防止实现变更影响调用方
        try {
            notifyOutboxService.enqueueRaw(request.getBizType(), request.getBizId(),
                    request.getRound() == null ? 1 : request.getRound(),
                    request.getReceiverId(), request.getReceiverName(),
                    request.getTitle(), request.getContent());
        } catch (Exception e) {
            log.error("[通知] 外部通知入队失败 bizType={}, bizId={}, receiverId={}",
                    request.getBizType(), request.getBizId(), request.getReceiverId(), e);
        }
    }

    /**
     * 校验通知请求必填项。
     *
     * @param request 通知请求
     * @return 是否有效
     */
    private boolean isValid(NotifyRequest request) {
        return request != null
                && request.getReceiverId() != null
                && StringUtils.isNotBlank(request.getBizType())
                && StringUtils.isNotBlank(request.getTitle())
                && StringUtils.isNotBlank(request.getContent());
    }

    /**
     * 写入站内通知。
     *
     * @param request 通知请求
     */
    private void saveMessage(NotifyRequest request) {
        try {
            // 组装站内通知记录，只保留当前数据模型需要的字段
            NotifyMessage message = new NotifyMessage();
            message.setUserId(request.getReceiverId());
            message.setTitle(truncate(request.getTitle(), MESSAGE_TITLE_MAX_LEN));
            message.setContent(truncate(request.getContent(), MESSAGE_CONTENT_MAX_LEN));
            message.setBizType(request.getBizType());
            message.setBizId(request.getBizId());
            message.setReadFlag(0);
            message.setCreatedTime(new Date());
            // 同步落库，失败不影响后续外部通知入队
            notifyMessageMapper.insert(message);
        } catch (Exception e) {
            log.error("[通知] 站内通知写入失败 bizType={}, bizId={}, receiverId={}",
                    request.getBizType(), request.getBizId(), request.getReceiverId(), e);
        }
    }

    /**
     * 按列宽截断字符串。
     *
     * @param value  原始值
     * @param maxLen 最大长度
     * @return 截断后的值
     */
    private String truncate(String value, int maxLen) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }

    /**
     * 查询当前用户的站内通知。
     *
     * @param pageQuery 分页参数
     * @param readFlag  0 未读 / 1 已读 / null 全部
     * @return 分页结果
     */
    @Override
    public IPage<NotifyMessage> pageMine(PageQuery pageQuery, Integer readFlag) {
        LoginUser me = currentLoginUser();
        // 只查询当前登录人的通知，支持按已读状态筛选
        LambdaQueryWrapper<NotifyMessage> wrapper = new LambdaQueryWrapper<NotifyMessage>()
                .eq(NotifyMessage::getUserId, me.getUserId())
                .eq(readFlag != null, NotifyMessage::getReadFlag, readFlag)
                .orderByDesc(NotifyMessage::getCreatedTime);
        return notifyMessageMapper.selectPage(pageQuery.build(), wrapper);
    }

    /**
     * 标记当前用户的一条站内通知为已读。
     *
     * @param id 通知 id
     */
    @Override
    public void markRead(String id) {
        LoginUser me = currentLoginUser();
        // 先查记录是否存在
        NotifyMessage message = notifyMessageMapper.selectById(id);
        if (message == null) {
            throw new ServiceException("消息不存在");
        }
        // 只能操作自己的消息
        if (!me.getUserId().equals(message.getUserId())) {
            throw new ServiceException("无权操作该消息");
        }
        // 已读记录直接返回，不重复更新时间
        if (Integer.valueOf(1).equals(message.getReadFlag())) {
            return;
        }
        // 只更新已读标记和已读时间
        NotifyMessage update = new NotifyMessage();
        update.setId(id);
        update.setReadFlag(1);
        update.setReadTime(new Date());
        notifyMessageMapper.updateById(update);
    }

    /**
     * 统计当前用户的未读站内通知数量。
     *
     * @return 未读数
     */
    @Override
    public int countUnread() {
        LoginUser me = currentLoginUser();
        // 只统计当前用户 read_flag=0 的记录
        return Math.toIntExact(notifyMessageMapper.selectCount(
                new LambdaQueryWrapper<NotifyMessage>()
                        .eq(NotifyMessage::getUserId, me.getUserId())
                        .eq(NotifyMessage::getReadFlag, 0)));
    }

    /**
     * 获取当前登录人，并校验登录态。
     *
     * @return 登录用户
     */
    private LoginUser currentLoginUser() {
        LoginUser me = com.laigeoffer.pmhub.base.security.utils.SecurityUtils.getLoginUser();
        if (me == null || me.getUserId() == null) {
            throw new ServiceException("登录已失效，请重新登录");
        }
        return me;
    }
}