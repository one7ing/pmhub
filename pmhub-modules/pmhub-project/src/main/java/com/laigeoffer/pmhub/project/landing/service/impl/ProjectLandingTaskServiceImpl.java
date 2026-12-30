package com.laigeoffer.pmhub.project.landing.service.impl;

import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laigeoffer.pmhub.api.workflow.ApplyLandingFeignService;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.project.landing.config.LandingTaskExecutorConfig;
import com.laigeoffer.pmhub.project.landing.domain.ProjectLandingTask;
import com.laigeoffer.pmhub.project.landing.domain.dto.LandingTaskSubmitDTO;
import com.laigeoffer.pmhub.project.landing.domain.vo.LandingTaskAcceptVO;
import com.laigeoffer.pmhub.project.landing.domain.vo.LandingTaskPageVO;
import com.laigeoffer.pmhub.project.landing.enums.LandingTaskStatusEnum;
import com.laigeoffer.pmhub.project.landing.exception.LandingTaskException;
import com.laigeoffer.pmhub.project.landing.handler.CreateProjectLandingHandler;
import com.laigeoffer.pmhub.project.landing.handler.ProjectLandingHandler;
import com.laigeoffer.pmhub.project.landing.mapper.ProjectLandingTaskMapper;
import com.laigeoffer.pmhub.project.landing.service.ProjectLandingTaskService;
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
 * 项目服务落地任务实现：接收幂等、抢占执行、退避重试、失败转人工。
 *
 * @author pmhub
 */
@Slf4j
@Service
public class ProjectLandingTaskServiceImpl implements ProjectLandingTaskService {

    /** 失败退避间隔（分钟） */
    private static final int[] BACKOFF_MINUTES = {1, 2, 4, 8, 16, 30, 30, 30};

    /** 自动重试上限 */
    private static final int MAX_RETRY = 8;

    /** 抢占锁定时长（分钟） */
    private static final int CLAIM_LOCK_MINUTES = 5;

    /** 错误信息最大长度 */
    private static final int ERROR_MAX_LEN = 480;

    private final ProjectLandingTaskMapper taskMapper;
    private final List<ProjectLandingHandler> handlers;
    private final ApplyLandingFeignService applyLandingFeignService;

    private final ThreadPoolTaskExecutor landingTaskExecutor;

    /**
     * 显式构造注入线程池，确保 @Qualifier 生效。
     */
    public ProjectLandingTaskServiceImpl(ProjectLandingTaskMapper taskMapper,
                                         List<ProjectLandingHandler> handlers,
                                         ApplyLandingFeignService applyLandingFeignService,
                                         @Qualifier(LandingTaskExecutorConfig.BEAN_NAME) ThreadPoolTaskExecutor landingTaskExecutor) {
        this.taskMapper = taskMapper;
        this.handlers = handlers;
        this.applyLandingFeignService = applyLandingFeignService;
        this.landingTaskExecutor = landingTaskExecutor;
    }

    /** 每轮扫描条数 */
    @Value("${pmhub.landing-task.batch-size:20}")
    private int batchSize;

    @Override
    public LandingTaskAcceptVO accept(LandingTaskSubmitDTO dto) {
        // 1. 校验必要字段，内部投递数据不完整直接拒绝
        validateSubmit(dto);
        // 2. 先按 applyId 查已有任务，重复投递直接返回
        ProjectLandingTask existing = selectByApplyId(dto.getApplyId());
        if (existing != null) {
            return acceptVO(existing, true);
        }
        // 3. 组装待处理任务
        ProjectLandingTask task = new ProjectLandingTask();
        task.setApplyId(dto.getApplyId());
        task.setApplyNo(dto.getApplyNo());
        task.setTypeCode(dto.getTypeCode());
        task.setTitle(dto.getTitle());
        task.setPostAction(dto.getPostAction());
        task.setPayloadJson(JSON.toJSONString(dto.getPayload()));
        task.setStatus(LandingTaskStatusEnum.PENDING.getCode());
        task.setRetryCount(0);
        task.setCreatedTime(new Date());
        task.setUpdatedTime(new Date());
        try {
            // 4. 插入任务，uk_apply_id 兜底并发重复投递
            taskMapper.insert(task);
        } catch (DuplicateKeyException e) {
            // 5. 并发下另一个请求已插入，回查已有任务返回
            ProjectLandingTask duplicated = selectByApplyId(dto.getApplyId());
            if (duplicated != null) {
                return acceptVO(duplicated, true);
            }
            throw new ServiceException("落地任务重复投递，请稍后重试");
        }
        // 6. 接收后异步触发一次，Job 仍然作为兜底
        processAsync(task.getId());
        return acceptVO(task, false);
    }

    @Override
    public void processAsync(String taskId) {
        try {
            // 1. 提交异步线程执行，立刻返回给调用方
            landingTaskExecutor.execute(() -> {
                try {
                    processOne(taskId);
                } catch (Exception e) {
                    log.error("[落地任务] 异步执行异常，等待 Job 兜底。taskId={}", taskId, e);
                }
            });
        } catch (Exception e) {
            // 2. 线程池满或关闭时只记日志，任务状态仍为待处理，Job 会继续扫
            log.warn("[落地任务] 异步提交失败，留给 Job 处理。taskId={}，原因：{}", taskId, e.getMessage());
        }
    }

    @Override
    public boolean processOne(String taskId) {
        // 1. 查询任务，只处理待处理状态
        ProjectLandingTask task = taskMapper.selectById(taskId);
        if (task == null || !Integer.valueOf(LandingTaskStatusEnum.PENDING.getCode()).equals(task.getStatus())) {
            return false;
        }
        // 2. 条件更新抢占，next_time 推到 5 分钟后作为短租约
        Date lockUntil = new Date(System.currentTimeMillis() + CLAIM_LOCK_MINUTES * 60_000L);
        if (taskMapper.claim(taskId, lockUntil) == 0) {
            log.debug("[落地任务] 任务 {} 正被其他实例处理，跳过", taskId);
            return false;
        }
        // 3. 抢占成功后重新读取任务，拿到最新重试次数
        task = taskMapper.selectById(taskId);
        if (task == null || !Integer.valueOf(LandingTaskStatusEnum.PENDING.getCode()).equals(task.getStatus())) {
            return false;
        }
        // 4. 按终审动作找处理器执行
        ProjectLandingHandler handler = findHandler(task.getPostAction());
        if (handler == null) {
            recordFailure(task, "不支持的终审动作：" + task.getPostAction(), false);
            return false;
        }
        try {
            String projectId = handler.execute(task);
            // 5. 执行成功，更新任务为成功
            taskMapper.markSuccess(taskId, projectId, new Date());
            // 6. 立项成功回填申报单展示用 project_id，失败不影响任务成功
            bindProjectSafely(task, projectId);
            return true;
        } catch (LandingTaskException e) {
            // 7. 业务异常按 retryable 标记决定自动重试还是转人工
            recordFailure(task, e.getMessage(), e.isRetryable());
            return false;
        } catch (Exception e) {
            // 8. 未预期异常默认按可重试处理，原因落库供排查
            recordFailure(task, e.getClass().getSimpleName() + ": " + e.getMessage(), true);
            return false;
        }
    }

    @Override
    public int processPending() {
        // 1. 按到期时间捞一批任务
        List<ProjectLandingTask> candidates = taskMapper.selectCandidates(batchSize);
        if (candidates == null || candidates.isEmpty()) {
            return 0;
        }
        // 2. 逐条抢占执行
        int handled = 0;
        for (ProjectLandingTask task : candidates) {
            if (processOne(task.getId())) {
                handled++;
            }
        }
        log.info("[落地任务] 本轮扫描 {} 条待处理，处理成功 {} 条", candidates.size(), handled);
        return handled;
    }

    @Override
    public IPage<LandingTaskPageVO> page(int pageNum, int pageSize, Integer status, String postAction, String keyword) {
        // 1. 组装分页查询条件
        LambdaQueryWrapper<ProjectLandingTask> qw = new LambdaQueryWrapper<>();
        if (status != null) {
            qw.eq(ProjectLandingTask::getStatus, status);
        }
        if (StringUtils.isNotBlank(postAction)) {
            qw.eq(ProjectLandingTask::getPostAction, postAction.trim());
        }
        if (StringUtils.isNotBlank(keyword)) {
            String like = keyword.trim();
            qw.and(w -> w.like(ProjectLandingTask::getApplyNo, like)
                    .or().like(ProjectLandingTask::getTitle, like)
                    .or().like(ProjectLandingTask::getApplyId, like));
        }
        qw.orderByDesc(ProjectLandingTask::getCreatedTime);
        // 2. 分页查询并转展示对象
        IPage<ProjectLandingTask> page = taskMapper.selectPage(new Page<>(pageNum, pageSize), qw);
        return page.convert(this::toVO);
    }

    @Override
    public boolean manualRetry(String id) {
        // 1. 校验任务存在
        if (StringUtils.isBlank(id)) {
            throw new ServiceException("任务 id 不能为空");
        }
        ProjectLandingTask task = taskMapper.selectById(id);
        if (task == null) {
            throw new ServiceException("落地任务不存在");
        }
        // 2. 已成功直接返回成功，不重复执行
        if (Integer.valueOf(LandingTaskStatusEnum.SUCCESS.getCode()).equals(task.getStatus())) {
            return true;
        }
        // 3. 只有失败转人工的任务允许人工重试
        if (!Integer.valueOf(LandingTaskStatusEnum.FAILED.getCode()).equals(task.getStatus())) {
            throw new ServiceException("只有失败转人工的任务才允许人工重试");
        }
        // 4. 条件重置状态，防止并发重复点击
        if (taskMapper.resetForRetry(id) == 0) {
            throw new ServiceException("任务状态已变化，请刷新后重试");
        }
        // 5. 异步执行一次，失败仍会继续走自动重试
        processAsync(id);
        return true;
    }

    // ==================================================================
    // 内部方法
    // ==================================================================

    private void validateSubmit(LandingTaskSubmitDTO dto) {
        if (dto == null || StringUtils.isBlank(dto.getApplyId())) {
            throw new ServiceException("落地任务缺少申报单 id");
        }
        if (StringUtils.isBlank(dto.getApplyNo())) {
            throw new ServiceException("落地任务缺少申报单号");
        }
        if (StringUtils.isBlank(dto.getPostAction())) {
            throw new ServiceException("落地任务缺少终审动作");
        }
        if (dto.getPayload() == null || dto.getPayload().isEmpty()) {
            throw new ServiceException("落地任务缺少业务快照");
        }
        if (!CreateProjectLandingHandler.POST_ACTION.equals(dto.getPostAction())
                && !"UPDATE_PROJECT_BUDGET".equals(dto.getPostAction())) {
            throw new ServiceException("不支持的终审动作：" + dto.getPostAction());
        }
    }

    private ProjectLandingTask selectByApplyId(String applyId) {
        LambdaQueryWrapper<ProjectLandingTask> qw = new LambdaQueryWrapper<>();
        qw.eq(ProjectLandingTask::getApplyId, applyId).last("limit 1");
        return taskMapper.selectOne(qw);
    }

    private LandingTaskAcceptVO acceptVO(ProjectLandingTask task, boolean duplicate) {
        LandingTaskAcceptVO vo = new LandingTaskAcceptVO();
        vo.setApplyId(task.getApplyId());
        vo.setTaskId(task.getId());
        vo.setStatus(task.getStatus());
        vo.setDuplicate(duplicate);
        return vo;
    }

    private ProjectLandingHandler findHandler(String postAction) {
        for (ProjectLandingHandler handler : handlers) {
            if (handler.postAction().equals(postAction)) {
                return handler;
            }
        }
        return null;
    }

    private void recordFailure(ProjectLandingTask task, String reason, boolean retryable) {
        String error = truncate(reason);
        Date now = new Date();
        int retry = task.getRetryCount() == null ? 0 : task.getRetryCount();
        int nextRetry = retry + 1;
        // 1. 不可重试错误直接转人工
        if (!retryable) {
            taskMapper.markFailed(task.getId(), LandingTaskStatusEnum.FAILED.getCode(), null, error, now);
            log.error("[落地任务] 任务 {} 不可重试，已转人工。原因：{}", task.getApplyId(), error);
            return;
        }
        // 2. 达到重试上限转人工
        if (nextRetry >= MAX_RETRY) {
            taskMapper.markFailed(task.getId(), LandingTaskStatusEnum.FAILED.getCode(), null, error, now);
            log.error("[落地任务] 任务 {} 连续 {} 次失败，已转人工。原因：{}", task.getApplyId(), nextRetry, error);
            return;
        }
        // 3. 未达到上限按退避时间安排下次重试
        int minutes = BACKOFF_MINUTES[Math.min(nextRetry - 1, BACKOFF_MINUTES.length - 1)];
        Date nextTime = new Date(System.currentTimeMillis() + minutes * 60_000L);
        taskMapper.markFailed(task.getId(), LandingTaskStatusEnum.PENDING.getCode(), nextTime, error, null);
        log.warn("[落地任务] 任务 {} 第 {} 次失败，{} 分钟后重试。原因：{}",
                task.getApplyId(), nextRetry, minutes, error);
    }

    private void bindProjectSafely(ProjectLandingTask task, String projectId) {
        // 只有立项任务需要回填申报单展示关联
        if (!CreateProjectLandingHandler.POST_ACTION.equals(task.getPostAction())
                || StringUtils.isBlank(projectId)) {
            return;
        }
        try {
            applyLandingFeignService.bindProject(task.getApplyId(), projectId, SecurityConstants.INNER);
        } catch (Exception e) {
            log.warn("[落地任务] 回填申报单 {} 项目关联失败，不影响任务成功：{}", task.getApplyId(), e.getMessage());
        }
    }

    private LandingTaskPageVO toVO(ProjectLandingTask task) {
        LandingTaskPageVO vo = new LandingTaskPageVO();
        vo.setId(task.getId());
        vo.setApplyId(task.getApplyId());
        vo.setApplyNo(task.getApplyNo());
        vo.setTypeCode(task.getTypeCode());
        vo.setTitle(task.getTitle());
        vo.setPostAction(task.getPostAction());
        vo.setPostActionName(postActionName(task.getPostAction()));
        vo.setStatus(task.getStatus());
        LandingTaskStatusEnum statusEnum = LandingTaskStatusEnum.of(task.getStatus());
        vo.setStatusName(statusEnum == null ? "" : statusEnum.getLabel());
        vo.setRetryCount(task.getRetryCount());
        vo.setNextTime(task.getNextTime());
        vo.setLastError(task.getLastError());
        vo.setProjectId(task.getProjectId());
        // 项目名称从审批通过时保存的业务快照读取，列表不直接展示内部项目 id
        vo.setProjectName(projectNameOf(task.getPayloadJson()));
        vo.setCreatedTime(task.getCreatedTime());
        vo.setFinishedTime(task.getFinishedTime());
        return vo;
    }

    private String projectNameOf(String payloadJson) {
        if (StringUtils.isBlank(payloadJson)) {
            return null;
        }
        try {
            JSONObject root = JSON.parseObject(payloadJson);
            JSONObject data = root == null ? null : root.getJSONObject("data");
            return data == null ? null : data.getString("projectName");
        } catch (Exception e) {
            log.warn("[落地任务] 解析业务快照项目名称失败：{}", e.getMessage());
            return null;
        }
    }

    private String postActionName(String postAction) {
        if (CreateProjectLandingHandler.POST_ACTION.equals(postAction)) {
            return "项目立项";
        }
        if ("UPDATE_PROJECT_BUDGET".equals(postAction)) {
            return "累加项目预算";
        }
        return postAction == null ? "" : postAction;
    }

    private String truncate(String text) {
        if (text == null) {
            return null;
        }
        return text.length() <= ERROR_MAX_LEN ? text : text.substring(0, ERROR_MAX_LEN);
    }
}