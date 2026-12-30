package com.laigeoffer.pmhub.workflow.apply.landing.service.impl;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.workflow.apply.domain.ProjectApply;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApprovalTypeVO;
import com.laigeoffer.pmhub.workflow.apply.enums.PostActionEnum;
import com.laigeoffer.pmhub.workflow.apply.landing.config.LandingDispatchExecutorConfig;
import com.laigeoffer.pmhub.workflow.apply.landing.domain.ApplyLandingDispatch;
import com.laigeoffer.pmhub.workflow.apply.landing.enums.LandingDispatchStatusEnum;
import com.laigeoffer.pmhub.workflow.apply.landing.mapper.ApplyLandingDispatchMapper;
import com.laigeoffer.pmhub.workflow.apply.landing.service.ApplyLandingPayloadBuilder;
import com.laigeoffer.pmhub.workflow.apply.landing.service.IApplyLandingDispatchService;
import com.laigeoffer.pmhub.workflow.apply.mapper.ProjectApplyMapper;
import com.laigeoffer.pmhub.workflow.apply.remote.ProjectFeignService;
import com.laigeoffer.pmhub.workflow.apply.remote.dto.LandingTaskAcceptVO;
import com.laigeoffer.pmhub.workflow.apply.remote.dto.LandingTaskSubmitDTO;
import com.laigeoffer.pmhub.workflow.apply.service.IApprovalFlowService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 落地任务投递实现：事务内生成投递记录，事务提交后异步送达，失败退避重试，耗尽转人工。
 *
 * @author pmhub
 */
@Slf4j
@Service
public class ApplyLandingDispatchServiceImpl implements IApplyLandingDispatchService {

    /** 失败退避间隔（分钟） */
    private static final int[] BACKOFF_MINUTES = {1, 2, 4, 8, 16, 30, 30, 30};

    /** 自动重试上限 */
    private static final int MAX_RETRY = 8;

    /** 抢占锁定时长（分钟） */
    private static final int CLAIM_LOCK_MINUTES = 5;

    /** 错误信息最大长度 */
    private static final int ERROR_MAX_LEN = 480;

    private final ApplyLandingDispatchMapper dispatchMapper;
    private final ProjectApplyMapper applyMapper;
    private final IApprovalFlowService approvalFlowService;
    private final ApplyLandingPayloadBuilder payloadBuilder;
    private final ProjectFeignService projectFeignService;
    private final ThreadPoolTaskExecutor landingDispatchExecutor;

    /** 每轮扫描条数 */
    @Value("${pmhub.landing-dispatch.batch-size:20}")
    private int batchSize;

    /**
     * 显式构造注入线程池，确保 @Qualifier 生效。
     */
    public ApplyLandingDispatchServiceImpl(ApplyLandingDispatchMapper dispatchMapper,
                                           ProjectApplyMapper applyMapper,
                                           IApprovalFlowService approvalFlowService,
                                           ApplyLandingPayloadBuilder payloadBuilder,
                                           ProjectFeignService projectFeignService,
                                           @Qualifier(LandingDispatchExecutorConfig.BEAN_NAME) ThreadPoolTaskExecutor landingDispatchExecutor) {
        this.dispatchMapper = dispatchMapper;
        this.applyMapper = applyMapper;
        this.approvalFlowService = approvalFlowService;
        this.payloadBuilder = payloadBuilder;
        this.projectFeignService = projectFeignService;
        this.landingDispatchExecutor = landingDispatchExecutor;
    }

    @Override
    public String createForApproved(String applyId) {
        // 1. 校验申报单 id 并读取申报单
        if (StringUtils.isBlank(applyId)) {
            throw new ServiceException("申报单 id 不能为空");
        }
        ProjectApply apply = applyMapper.selectById(applyId);
        if (apply == null) {
            throw new ServiceException("申报单不存在，无法生成落地投递记录");
        }
        // 2. 已生成过投递记录的按 applyId 幂等返回
        ApplyLandingDispatch existing = selectByApplyId(applyId);
        if (existing != null) {
            return existing.getId();
        }
        // 3. 读取审批类型并判断终审动作
        ApprovalTypeVO type = approvalFlowService.getType(apply.getTypeCode());
        PostActionEnum action = PostActionEnum.fromCode(type == null ? null : type.getPostAction());
        if (action == null || action == PostActionEnum.NONE) {
            return null;
        }
        // 4. 组装业务数据快照并插入投递记录，与审批状态在同一事务
        Map<String, Object> payload = payloadBuilder.build(apply, type);
        if (payload == null) {
            return null;
        }
        Date now = new Date();
        ApplyLandingDispatch dispatch = new ApplyLandingDispatch();
        dispatch.setApplyId(apply.getId());
        dispatch.setApplyNo(apply.getApplyNo());
        dispatch.setTypeCode(apply.getTypeCode());
        dispatch.setTitle(apply.getProjectName());
        dispatch.setPostAction(action.getCode());
        dispatch.setPayloadJson(JSON.toJSONString(payload));
        dispatch.setStatus(LandingDispatchStatusEnum.PENDING.getCode());
        dispatch.setRetryCount(0);
        dispatch.setCreatedTime(now);
        dispatch.setUpdatedTime(now);
        try {
            dispatchMapper.insert(dispatch);
            log.info("[落地投递] 审批通过生成投递记录，applyId={}，dispatchId={}，action={}",
                    applyId, dispatch.getId(), action.getCode());
            return dispatch.getId();
        } catch (DuplicateKeyException e) {
            // 5. 唯一键 uk_apply_id 兜底并发，回查已有记录返回
            ApplyLandingDispatch duplicated = selectByApplyId(applyId);
            if (duplicated != null) {
                return duplicated.getId();
            }
            throw new ServiceException("落地投递记录并发创建冲突，请稍后重试");
        }
    }

    @Override
    public void dispatchAsync(String dispatchId) {
        if (StringUtils.isBlank(dispatchId)) {
            return;
        }
        try {
            // 1. 异步执行一次投递，失败由投递表状态和 Job 兜底
            landingDispatchExecutor.execute(() -> {
                try {
                    dispatchOne(dispatchId);
                } catch (Exception e) {
                    log.error("[落地投递] 异步投递出现未预期异常，等待 Job 兜底。dispatchId={}", dispatchId, e);
                }
            });
        } catch (Exception e) {
            // 2. 线程池满或关闭时只记日志，投递记录仍为待投递
            log.warn("[落地投递] 异步提交失败，留给 Job 处理。dispatchId={}，原因：{}", dispatchId, e.getMessage());
        }
    }

    @Override
    public boolean dispatchOne(String dispatchId) {
        // 1. 查询投递记录，只处理待投递状态
        ApplyLandingDispatch dispatch = dispatchMapper.selectById(dispatchId);
        if (dispatch == null || !Integer.valueOf(LandingDispatchStatusEnum.PENDING.getCode()).equals(dispatch.getStatus())) {
            return false;
        }
        // 2. 条件更新抢占，next_time 推到 5 分钟后作为短租约
        Date lockUntil = new Date(System.currentTimeMillis() + CLAIM_LOCK_MINUTES * 60_000L);
        if (dispatchMapper.claim(dispatchId, lockUntil) == 0) {
            log.debug("[落地投递] 记录 {} 正被其他实例处理或未到投递时间，跳过", dispatchId);
            return false;
        }
        // 3. 抢占成功后重新读取，拿到最新状态和重试次数
        dispatch = dispatchMapper.selectById(dispatchId);
        if (dispatch == null || !Integer.valueOf(LandingDispatchStatusEnum.PENDING.getCode()).equals(dispatch.getStatus())) {
            return false;
        }
        try {
            // 4. 组装投递入参并调用项目服务内部接收接口
            LandingTaskSubmitDTO dto = buildSubmitDto(dispatch);
            R<LandingTaskAcceptVO> result = projectFeignService.submitLandingTask(dto, SecurityConstants.INNER);
            if (result != null && R.SUCCESS == result.getCode() && result.getData() != null) {
                // 5. 项目服务确认接收后标记已接收
                dispatchMapper.markDelivered(dispatchId, new Date());
                log.info("[落地投递] 投递成功，applyId={}，taskId={}，duplicate={}",
                        dispatch.getApplyId(), result.getData().getTaskId(), result.getData().getDuplicate());
                return true;
            }
            String msg = result == null ? "project 服务无响应" : result.getMsg();
            recordFailure(dispatch, StringUtils.isBlank(msg) ? "project 服务返回空接收结果" : msg);
            return false;
        } catch (Exception e) {
            // 6. 连接超时、熔断降级、反序列化失败统一按可重试处理
            recordFailure(dispatch, e.getClass().getSimpleName() + ": " + e.getMessage());
            return false;
        }
    }

    @Override
    public int dispatchPending() {
        // 1. 扫描到期待投递记录
        List<ApplyLandingDispatch> list = dispatchMapper.selectCandidates(batchSize);
        if (list == null || list.isEmpty()) {
            return 0;
        }
        // 2. 逐条投递，单条失败不影响其他记录
        int handled = 0;
        for (ApplyLandingDispatch dispatch : list) {
            try {
                if (dispatchOne(dispatch.getId())) {
                    handled++;
                }
            } catch (Exception e) {
                log.error("[落地投递] 定时投递单条异常，dispatchId={}", dispatch.getId(), e);
            }
        }
        log.info("[落地投递] 本轮扫描 {} 条待投递，成功 {} 条", list.size(), handled);
        return handled;
    }

    @Override
    public IPage<ApplyLandingDispatch> page(int pageNum, int pageSize, Integer status, String keyword) {
        // 1. 按状态筛选
        LambdaQueryWrapper<ApplyLandingDispatch> wrapper = new LambdaQueryWrapper<>();
        if (status != null) {
            wrapper.eq(ApplyLandingDispatch::getStatus, status);
        }
        // 2. 关键词匹配申报单号或标题
        if (StringUtils.isNotBlank(keyword)) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(ApplyLandingDispatch::getApplyNo, kw)
                    .or().like(ApplyLandingDispatch::getTitle, kw));
        }
        // 3. 按创建时间倒序分页
        wrapper.orderByDesc(ApplyLandingDispatch::getCreatedTime);
        return dispatchMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
    }

    @Override
    public boolean resend(String id) {
        // 1. 校验记录存在
        if (StringUtils.isBlank(id)) {
            throw new ServiceException("投递记录 id 不能为空");
        }
        ApplyLandingDispatch dispatch = dispatchMapper.selectById(id);
        if (dispatch == null) {
            throw new ServiceException("投递记录不存在");
        }
        // 2. 仅允许投递失败待人工状态重新投递
        if (!Integer.valueOf(LandingDispatchStatusEnum.MANUAL.getCode()).equals(dispatch.getStatus())) {
            throw new ServiceException("只有投递失败待人工的任务才允许重新投递");
        }
        // 3. 条件更新重置状态，与并发重投互斥
        if (dispatchMapper.resetForResend(id) == 0) {
            throw new ServiceException("投递任务状态已变化，请刷新后重试");
        }
        // 4. 重置成功后异步投递一次
        dispatchAsync(id);
        log.info("[落地投递] 人工重新投递，dispatchId={}，applyId={}", id, dispatch.getApplyId());
        return true;
    }

    /**
     * 按申报单 id 查询投递记录。
     *
     * @param applyId 申报单 id
     * @return 投递记录，不存在返回 null
     */
    private ApplyLandingDispatch selectByApplyId(String applyId) {
        return dispatchMapper.selectOne(new LambdaQueryWrapper<ApplyLandingDispatch>()
                .eq(ApplyLandingDispatch::getApplyId, applyId)
                .last("limit 1"));
    }

    /**
     * 从投递记录组装项目服务接收入参。
     *
     * @param dispatch 投递记录
     * @return 投递入参
     */
    private LandingTaskSubmitDTO buildSubmitDto(ApplyLandingDispatch dispatch) {
        LandingTaskSubmitDTO dto = new LandingTaskSubmitDTO();
        dto.setApplyId(dispatch.getApplyId());
        dto.setApplyNo(dispatch.getApplyNo());
        dto.setTypeCode(dispatch.getTypeCode());
        dto.setTitle(dispatch.getTitle());
        dto.setPostAction(dispatch.getPostAction());
        JSONObject payload = JSON.parseObject(dispatch.getPayloadJson());
        Map<String, Object> data = new HashMap<>();
        if (payload != null) {
            data.putAll(payload);
        }
        dto.setPayload(data);
        return dto;
    }

    /**
     * 记录一次投递失败：按退避时间安排下次投递，达到上限转人工。
     *
     * @param dispatch 投递记录
     * @param reason   失败原因
     */
    private void recordFailure(ApplyLandingDispatch dispatch, String reason) {
        int retry = dispatch.getRetryCount() == null ? 0 : dispatch.getRetryCount();
        int nextRetry = retry + 1;
        String error = truncate(reason);
        if (nextRetry >= MAX_RETRY) {
            // 1. 自动投递耗尽，转投递失败待人工
            dispatchMapper.markFailed(dispatch.getId(), LandingDispatchStatusEnum.MANUAL.getCode(), null, error);
            log.error("[落地投递] 申报单 {} 连续 {} 次投递失败，已转人工处理。原因：{}",
                    dispatch.getApplyNo(), nextRetry, error);
        } else {
            // 2. 未到上限，按退避间隔安排下次投递
            int minutes = BACKOFF_MINUTES[Math.min(nextRetry - 1, BACKOFF_MINUTES.length - 1)];
            Date nextTime = new Date(System.currentTimeMillis() + minutes * 60_000L);
            dispatchMapper.markFailed(dispatch.getId(), LandingDispatchStatusEnum.PENDING.getCode(), nextTime, error);
            log.warn("[落地投递] 申报单 {} 第 {} 次投递失败，{} 分钟后重试。原因：{}",
                    dispatch.getApplyNo(), nextRetry, minutes, error);
        }
    }

    private String truncate(String text) {
        if (text == null) {
            return null;
        }
        return text.length() <= ERROR_MAX_LEN ? text : text.substring(0, ERROR_MAX_LEN);
    }
}