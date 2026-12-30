package com.laigeoffer.pmhub.workflow.notify.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.laigeoffer.pmhub.api.system.UserFeignService;
import com.laigeoffer.pmhub.api.system.domain.dto.SysUserDTO;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.core.domain.PageQuery;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.core.domain.vo.SysUserVO;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.workflow.notify.channel.EmailNotifyChannel;
import com.laigeoffer.pmhub.workflow.notify.channel.NotifyChannel;
import com.laigeoffer.pmhub.workflow.notify.config.NotifyOutboxExecutorConfig;
import com.laigeoffer.pmhub.workflow.notify.domain.NotifyOutbox;
import com.laigeoffer.pmhub.workflow.notify.enums.NotifyOutboxStatusEnum;
import com.laigeoffer.pmhub.workflow.notify.mapper.NotifyOutboxMapper;
import com.laigeoffer.pmhub.workflow.notify.service.INotifyOutboxService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 外部通知发件箱实现：入队、定时发送、失败退避、人工重发和清理。
 * <p>
 * 发送前用 next_time 做条件占用，发送结果按记录 id 更新；
 * 自动重试 8 次耗尽后进入失败待处理，人工重发只重置状态，由下一轮任务发送。
 *
 * @author pmhub
 */
@Slf4j
@Service
public class NotifyOutboxServiceImpl implements INotifyOutboxService {

    /** 失败后的退避间隔（分钟） */
    private static final int[] BACKOFF_MINUTES = {1, 2, 4, 8, 16, 30, 30, 30};

    /** 自动重试上限，到点转人工 */
    private static final int MAX_RETRY = 8;

    /** 发送前占用时长（分钟），必须大于一次发送的最大耗时 */
    private static final int CLAIM_LOCK_MINUTES = 5;

    /** error_msg 字段长度上限，超长需要截断 */
    private static final int ERROR_MAX_LEN = 480;

    /** 渠道编码：邮件 */
    private static final String CHANNEL_EMAIL = EmailNotifyChannel.CODE;

    /** 跳过原因：接收人未配置邮箱 */
    private static final String REASON_NO_EMAIL = "接收人未配置邮箱";

    private final NotifyOutboxMapper outboxMapper;
    private final UserFeignService userFeignService;
    private final ThreadPoolTaskExecutor notifyOutboxExecutor;

    /** 渠道实现表，key = channel code */
    private final Map<String, NotifyChannel> channelMap;

    /** 启用的渠道列表，逗号分隔 */
    @Value("${pmhub.notify.outbox.channels:LOG}")
    private String channelConfig;

    /** 每轮最多捞多少条 */
    @Value("${pmhub.notify.outbox.batch-size:30}")
    private int batchSize;

    /** 已发送和已跳过记录保留天数 */
    @Value("${pmhub.notify.outbox.retention-days:30}")
    private int retentionDays;

    /** 解析后的渠道编码列表 */
    private List<String> channels = Collections.emptyList();

    public NotifyOutboxServiceImpl(NotifyOutboxMapper outboxMapper,
                                   UserFeignService userFeignService,
                                   @Qualifier(NotifyOutboxExecutorConfig.BEAN_NAME) ThreadPoolTaskExecutor notifyOutboxExecutor,
                                   List<NotifyChannel> channelList) {
        this.outboxMapper = outboxMapper;
        this.userFeignService = userFeignService;
        this.notifyOutboxExecutor = notifyOutboxExecutor;
        // 渠道编码重复属于配置错误，启动时直接暴露
        this.channelMap = channelList.stream()
                .collect(Collectors.toMap(NotifyChannel::code, c -> c));
        log.info("[通知] 已注册渠道：{}", channelMap.keySet());
    }

    /**
     * 初始化启用渠道列表。
     */
    @PostConstruct
    public void initChannels() {
        if (StringUtils.isBlank(channelConfig)) {
            channels = Collections.emptyList();
            return;
        }
        // 解析配置并去重，保持配置顺序
        channels = java.util.Arrays.stream(channelConfig.split(","))
                .map(String::trim)
                .filter(StringUtils::isNotBlank)
                .distinct()
                .collect(Collectors.toList());
        // 未实现的渠道启动时记录错误，发送时会跳过
        for (String code : channels) {
            if (!channelMap.containsKey(code)) {
                log.error("[通知] 配置了渠道 {} 但没有对应的实现，这些通知将无法发送", code);
            }
        }
        log.info("[通知] 启用渠道：{}", channels);
    }

    // ==================================================================
    // 入队
    // ==================================================================

    /**
     * 入队一条外部通知，按启用渠道各写一条记录。
     *
     * @param bizType      业务类型
     * @param bizId        业务对象 id
     * @param round        轮次
     * @param receiverId   接收人
     * @param receiverName 接收人姓名
     * @param title        标题
     * @param content      正文
     */
    @Override
    public void enqueueRaw(String bizType, String bizId, int round, Long receiverId, String receiverName,
                           String title, String content) {
        try {
            // 必要参数缺失或没有启用渠道时不入队
            if (StringUtils.isBlank(bizType) || StringUtils.isBlank(title)
                    || StringUtils.isBlank(content) || receiverId == null || channels.isEmpty()) {
                return;
            }
            for (String channelCode : channels) {
                // 渠道没有实现时跳过，启动日志已有提示
                if (!channelMap.containsKey(channelCode)) {
                    continue;
                }
                NotifyOutbox msg = buildMessage(bizId, receiverId, receiverName, title, content,
                        bizType, round, channelCode);
                outboxMapper.insert(msg);
            }
        } catch (Exception e) {
            log.error("[通知] 入队失败 bizId={}, receiverId={}, bizType={}", bizId, receiverId, bizType, e);
        }
    }

    /**
     * 组装发件箱记录。
     *
     * @param bizId        业务 id
     * @param receiverId   接收人 id
     * @param receiverName 接收人姓名
     * @param title        标题
     * @param content      正文
     * @param bizType      业务类型
     * @param round        轮次
     * @param channelCode  渠道编码
     * @return 发件箱记录
     */
    private NotifyOutbox buildMessage(String bizId, Long receiverId, String receiverName,
                                      String title, String content, String bizType,
                                      int round, String channelCode) {
        NotifyOutbox msg = new NotifyOutbox();
        msg.setBizType(bizType);
        msg.setBizId(bizId);
        msg.setRound(round);
        msg.setChannel(channelCode);
        msg.setReceiverId(receiverId);
        msg.setReceiverName(receiverName);
        // 收件地址留空，发送前按 receiver_id 解析并回填
        msg.setReceiverAddr(null);
        msg.setTitle(truncate(title, 200));
        msg.setContent(truncate(content, 2000));
        msg.setStatus(NotifyOutboxStatusEnum.PENDING.getCode());
        msg.setRetryCount(0);
        msg.setNextTime(null);
        Date now = new Date();
        msg.setCreatedTime(now);
        msg.setUpdatedTime(now);
        return msg;
    }

    // ==================================================================
    // 发送
    // ==================================================================

    /**
     * 扫描并派发一批到点的待发送记录。
     *
     * @return 本轮捞到的条数
     */
    @Override
    public int dispatch() {
        List<NotifyOutbox> list = outboxMapper.selectCandidates(MAX_RETRY, batchSize);
        if (list.isEmpty()) {
            return 0;
        }
        // 捞到不代表一定能发送，发送前还要各自做条件占用
        for (NotifyOutbox msg : list) {
            notifyOutboxExecutor.execute(() -> {
                try {
                    deliver(msg.getId());
                } catch (Exception e) {
                    // 未预期异常交给下一轮重试，避免线程池异常丢失
                    log.error("[通知] 发送出现未预期异常，交给下一轮。id={}", msg.getId(), e);
                }
            });
        }
        log.info("[通知] 本轮派发 {} 条待发通知", list.size());
        return list.size();
    }

    /**
     * 发送单条记录。
     *
     * @param id 发件箱记录 id
     * @return 是否发送成功
     */
    private boolean deliver(Long id) {
        // 1. 发送前条件占用：把 next_time 推到未来 5 分钟
        Date lockUntil = new Date(System.currentTimeMillis() + CLAIM_LOCK_MINUTES * 60_000L);
        if (outboxMapper.claim(id, lockUntil) == 0) {
            log.debug("[通知] 记录 {} 已被占用或状态已变更，跳过", id);
            return false;
        }

        // 2. 占用后重新读取，拿到最新重试次数和状态
        NotifyOutbox msg = outboxMapper.selectById(id);
        if (msg == null || msg.getStatus() == null
                || msg.getStatus() != NotifyOutboxStatusEnum.PENDING.getCode()) {
            return false;
        }

        // 3. 校验渠道实现是否存在
        NotifyChannel channel = channelMap.get(msg.getChannel());
        if (channel == null) {
            outboxMapper.markFailed(id, NotifyOutboxStatusEnum.FAILED.getCode(), null,
                    "渠道未实现：" + msg.getChannel());
            log.error("[通知] 记录 {} 的渠道 {} 没有实现，已转人工", id, msg.getChannel());
            return false;
        }

        // 4. 需要收件地址的渠道先解析邮箱并回填
        if (channel.requiresAddress() && StringUtils.isBlank(msg.getReceiverAddr())) {
            SysUserVO receiver;
            try {
                receiver = resolveReceiver(msg.getReceiverId());
            } catch (Exception e) {
                // 查询用户服务失败属于可重试失败，不能直接跳过
                recordFailure(msg, "解析收件地址失败：" + e.getClass().getSimpleName() + ": " + e.getMessage());
                return false;
            }
            String addr = receiver == null ? null : receiver.getEmail();
            if (StringUtils.isBlank(addr)) {
                // 用户不存在或邮箱为空：重试不会产生邮箱，直接标记跳过
                outboxMapper.markSkipped(id, REASON_NO_EMAIL);
                log.info("[通知] 记录 {} 的接收人 {} 未配置邮箱，标记跳过", id, msg.getReceiverId());
                return false;
            }
            String name = StringUtils.isNotBlank(msg.getReceiverName())
                    ? msg.getReceiverName() : receiver.getNickName();
            outboxMapper.fillReceiver(id, addr, name);
            msg.setReceiverAddr(addr);
            msg.setReceiverName(name);
        }

        // 5. 校验地址格式，不符合渠道要求时跳过
        if (!channel.addressUsable(msg.getReceiverAddr())) {
            String reason = CHANNEL_EMAIL.equalsIgnoreCase(msg.getChannel())
                    ? "邮箱格式不可用：" + msg.getReceiverAddr()
                    : "地址格式不可用：" + msg.getReceiverAddr();
            outboxMapper.markSkipped(id, truncate(reason, ERROR_MAX_LEN));
            log.warn("[通知] 记录 {} 的地址不符合渠道 {} 的要求，标记跳过", id, msg.getChannel());
            return false;
        }

        // 6. 发送成功写成功状态，发送失败记录原因并安排重试
        try {
            channel.send(msg);
            outboxMapper.markSent(id);
            log.info("[通知] 记录 {} 发送成功（渠道 {}，接收人 {}）", id, msg.getChannel(), msg.getReceiverId());
            return true;
        } catch (Exception e) {
            recordFailure(msg, e.getClass().getSimpleName() + ": " + e.getMessage());
            return false;
        }
    }

    /**
     * 记录一次可重试失败，按次数计算退避时间，耗尽后转人工。
     *
     * @param msg    发件箱记录
     * @param reason 失败原因
     */
    private void recordFailure(NotifyOutbox msg, String reason) {
        int retry = msg.getRetryCount() == null ? 0 : msg.getRetryCount();
        int nextRetry = retry + 1;
        String error = truncate(reason, ERROR_MAX_LEN);

        if (nextRetry >= MAX_RETRY) {
            // 自动重试耗尽，转为失败待处理，等待人工重发
            outboxMapper.markFailed(msg.getId(), NotifyOutboxStatusEnum.FAILED.getCode(), null, error);
            log.error("[通知] 记录 {} 连续 {} 次发送失败，已转人工。原因：{}", msg.getId(), nextRetry, error);
        } else {
            // 未到上限，按退避表设置下次可发送时间
            int minutes = BACKOFF_MINUTES[Math.min(nextRetry - 1, BACKOFF_MINUTES.length - 1)];
            Date nextTime = new Date(System.currentTimeMillis() + minutes * 60_000L);
            outboxMapper.markFailed(msg.getId(), NotifyOutboxStatusEnum.PENDING.getCode(), nextTime, error);
            log.warn("[通知] 记录 {} 第 {} 次发送失败，{} 分钟后重试。原因：{}",
                    msg.getId(), nextRetry, minutes, error);
        }
    }

    /**
     * 查询接收人用户信息。找不到返回 null，远程异常向上抛出。
     *
     * @param userId 用户 id
     * @return 用户信息
     */
    private SysUserVO resolveReceiver(Long userId) {
        SysUserDTO dto = new SysUserDTO();
        dto.setUserIds(Collections.singletonList(userId));
        R<List<SysUserVO>> result = userFeignService.listOfInner(dto, SecurityConstants.INNER);
        if (result == null || result.getData() == null || result.getData().isEmpty()) {
            return null;
        }
        return result.getData().get(0);
    }

    /**
     * 按字段长度截断字符串。
     *
     * @param value  原始字符串
     * @param maxLen 最大长度
     * @return 截断后的字符串
     */
    private String truncate(String value, int maxLen) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }

    // ==================================================================
    // 运维
    // ==================================================================

    /**
     * 清理超过保留期的已发送和已跳过记录。
     *
     * @return 删除条数
     */
    @Override
    public int cleanup() {
        Date before = new Date(System.currentTimeMillis() - retentionDays * 24L * 60 * 60 * 1000);
        int total = 0;
        // 分批删除，避免一次删除过多记录锁表
        for (int i = 0; i < 20; i++) {
            int deleted = outboxMapper.deleteFinishedBefore(before, 1000);
            total += deleted;
            if (deleted < 1000) {
                break;
            }
        }
        if (total > 0) {
            log.info("[通知] 清理 {} 天前的已发送/已跳过记录 {} 条", retentionDays, total);
        }
        return total;
    }

    /**
     * 发件箱分页，只按状态和渠道筛选。
     *
     * @param pageQuery 分页参数
     * @param status    状态
     * @param channel   渠道
     * @return 分页结果
     */
    @Override
    public IPage<NotifyOutbox> page(PageQuery pageQuery, Integer status, String channel) {
        LambdaQueryWrapper<NotifyOutbox> wrapper = new LambdaQueryWrapper<NotifyOutbox>()
                .eq(status != null, NotifyOutbox::getStatus, status)
                .eq(StringUtils.isNotBlank(channel), NotifyOutbox::getChannel, channel)
                .orderByDesc(NotifyOutbox::getCreatedTime);
        return outboxMapper.selectPage(pageQuery.build(), wrapper);
    }

    /**
     * 人工重发：只允许失败待处理记录重置为待发送，不在这里同步发送。
     *
     * @param id 发件箱记录 id
     * @return 是否重置成功
     */
    @Override
    public boolean resend(Long id) {
        NotifyOutbox msg = outboxMapper.selectById(id);
        if (msg == null) {
            throw new ServiceException("通知记录不存在");
        }
        if (msg.getStatus() == null || msg.getStatus() != NotifyOutboxStatusEnum.FAILED.getCode()) {
            throw new ServiceException("只有失败待处理的记录允许重发");
        }
        // 重置为待发送并清空次数、下次时间、错误信息，由 Job 下一轮发送
        int updated = outboxMapper.reset(id);
        if (updated == 0) {
            throw new ServiceException("通知记录状态已变更，请刷新后重试");
        }
        log.info("[通知] 记录 {} 已重新入队，等待定时任务发送", id);
        return true;
    }
}