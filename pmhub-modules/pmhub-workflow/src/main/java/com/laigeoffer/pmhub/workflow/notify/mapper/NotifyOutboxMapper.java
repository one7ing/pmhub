package com.laigeoffer.pmhub.workflow.notify.mapper;

import com.laigeoffer.pmhub.base.core.mapper.BaseMapperPlus;
import com.laigeoffer.pmhub.workflow.notify.domain.NotifyOutbox;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;

/**
 * 外部通知发件箱 Mapper。
 * <p>
 * 发送前通过 next_time 条件更新占用，发送结果直接按 id 更新。
 *
 * @author pmhub
 */
public interface NotifyOutboxMapper extends BaseMapperPlus<NotifyOutboxMapper, NotifyOutbox, NotifyOutbox> {

    /**
     * 捞一批到点待发的记录。
     *
     * @param maxRetry 最大自动重试次数
     * @param limit    单批数量
     * @return 待发送记录
     */
    List<NotifyOutbox> selectCandidates(@Param("maxRetry") int maxRetry, @Param("limit") int limit);

    /**
     * 发送前条件占用：把 next_time 推到未来，影响行数为 1 才允许发送。
     *
     * @param id        记录 id
     * @param lockUntil 占用截止时间
     * @return 影响行数
     */
    int claim(@Param("id") Long id, @Param("lockUntil") Date lockUntil);

    /**
     * 标记发送成功，按 id 更新。
     *
     * @param id 记录 id
     * @return 影响行数
     */
    int markSent(@Param("id") Long id);

    /**
     * 记录一次失败，retry_count 自增。
     *
     * @param id       记录 id
     * @param status   目标状态
     * @param nextTime 下次可发送时间
     * @param error    失败原因
     * @return 影响行数
     */
    int markFailed(@Param("id") Long id,
                   @Param("status") int status,
                   @Param("nextTime") Date nextTime,
                   @Param("error") String error);

    /**
     * 标记跳过，按 id 更新。
     *
     * @param id     记录 id
     * @param reason 跳过原因
     * @return 影响行数
     */
    int markSkipped(@Param("id") Long id, @Param("reason") String reason);

    /**
     * 回填收件地址与姓名快照。
     *
     * @param id   记录 id
     * @param addr 收件地址
     * @param name 接收人姓名
     * @return 影响行数
     */
    int fillReceiver(@Param("id") Long id, @Param("addr") String addr, @Param("name") String name);

    /**
     * 人工重发：只允许 status=2 的记录重置为待发送。
     *
     * @param id 记录 id
     * @return 影响行数
     */
    int reset(@Param("id") Long id);

    /**
     * 清理超过保留期的已发送和已跳过记录。
     *
     * @param before 截止时间
     * @param limit  单批数量
     * @return 删除条数
     */
    int deleteFinishedBefore(@Param("before") Date before, @Param("limit") int limit);
}