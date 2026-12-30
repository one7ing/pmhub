package com.laigeoffer.pmhub.workflow.notify.mapper;

import com.laigeoffer.pmhub.base.core.mapper.BaseMapperPlus;
import com.laigeoffer.pmhub.workflow.notify.domain.NotifyMessage;

/**
 * 站内信 Mapper。
 * <p>
 * 只有常规 CRUD，没有自定义 SQL。
 * 已读是单条 update，走 MyBatis-Plus 的 updateById 就够。
 *
 * @author pmhub
 */
public interface NotifyMessageMapper extends BaseMapperPlus<NotifyMessageMapper, NotifyMessage, NotifyMessage> {
}
