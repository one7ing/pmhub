package com.laigeoffer.pmhub.workflow.apply.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.laigeoffer.pmhub.api.system.FileCenterFeignService;
import com.laigeoffer.pmhub.api.system.domain.dto.FileCenterRecordDTO;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.enums.FileRegisterStatusEnum;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.workflow.apply.domain.ApplyFile;
import com.laigeoffer.pmhub.workflow.apply.domain.ProjectApply;
import com.laigeoffer.pmhub.workflow.apply.mapper.ApplyFileMapper;
import com.laigeoffer.pmhub.workflow.apply.mapper.ProjectApplyMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.concurrent.Executor;

/**
 * 申报附件登记到系统文件中心的旁路服务。
 * <p>
 * 上传或绑定成功后异步登记，失败按指数退避自动重试，超过次数标记失败后由用户手动重试。
 *
 * @author pmhub
 */
@Slf4j
@Service
public class ApplyFileRegisterService {

    private static final String FILE_TYPE_APPLY = "APPLY";
    private static final int NOT_DELETED = 0;
    private static final int DELETED = 1;
    private static final String UNBOUND_BIZ_NAME = "未绑定附件";

    private final ApplyFileMapper applyFileMapper;
    private final ProjectApplyMapper applyMapper;
    private final FileCenterFeignService fileCenterFeignService;
    private final Executor ioExecutor;

    public ApplyFileRegisterService(ApplyFileMapper applyFileMapper,
                                    ProjectApplyMapper applyMapper,
                                    FileCenterFeignService fileCenterFeignService,
                                    @Qualifier("workflowIoExecutor") Executor ioExecutor) {
        this.applyFileMapper = applyFileMapper;
        this.applyMapper = applyMapper;
        this.fileCenterFeignService = fileCenterFeignService;
        this.ioExecutor = ioExecutor;
    }

    /**
     * 初始化实体上的登记字段，落库前调用。
     *
     * @param entity 申报附件实体
     */
    public void markPending(ApplyFile entity) {
        entity.setRegisterStatus(FileRegisterStatusEnum.PENDING.getCode());
        entity.setRegisterRetryCount(0);
        entity.setRegisterError(null);
        entity.setRegisteredTime(null);
    }

    /**
     * 事务提交后异步尝试登记，不阻塞上传与绑定。
     *
     * @param fileId 附件 ID
     */
    public void registerAfterCommit(String fileId) {
        if (StringUtils.isBlank(fileId)) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            // 等本地事务提交后再投递，异步线程才能读到最新绑定关系
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    ioExecutor.execute(() -> attempt(fileId));
                }
            });
            return;
        }
        ioExecutor.execute(() -> attempt(fileId));
    }

    /**
     * 手动重试登记，同步执行一次并返回最新登记状态。
     *
     * @param fileId 附件 ID
     * @return 尝试后的登记状态码
     */
    public Integer retryNow(String fileId) {
        ApplyFile file = applyFileMapper.selectById(fileId);
        if (file == null || Integer.valueOf(DELETED).equals(file.getDeleted())) {
            return null;
        }
        if (Integer.valueOf(FileRegisterStatusEnum.SUCCESS.getCode()).equals(file.getRegisterStatus())) {
            return file.getRegisterStatus();
        }
        // 手动重试重新给予完整重试次数
        resetForManualRetry(fileId);
        attempt(fileId);
        ApplyFile latest = applyFileMapper.selectById(fileId);
        return latest == null ? null : latest.getRegisterStatus();
    }

    /**
     * 扫描到期待重试的记录并逐条尝试登记。
     */
    public void retryDue() {
        List<ApplyFile> candidates = applyFileMapper.selectList(new LambdaQueryWrapper<ApplyFile>()
                .eq(ApplyFile::getDeleted, NOT_DELETED)
                .eq(ApplyFile::getRegisterStatus, FileRegisterStatusEnum.PENDING.getCode())
                .lt(ApplyFile::getRegisterRetryCount, FileRegisterStatusEnum.MAX_RETRY)
                .orderByAsc(ApplyFile::getRegisteredTime)
                .last("limit " + FileRegisterStatusEnum.RETRY_BATCH_SIZE));
        Date now = new Date();
        candidates.stream()
                .sorted(Comparator.comparing(ApplyFile::getRegisteredTime,
                        Comparator.nullsFirst(Comparator.naturalOrder())))
                .filter(file -> isDue(file, now))
                .forEach(file -> attempt(file.getId()));
    }

    /**
     * 事务提交后移除文件中心台账，失败仅记录日志。
     *
     * @param fileId 附件 ID
     */
    public void removeFromFileCenter(String fileId) {
        if (StringUtils.isBlank(fileId)) {
            return;
        }
        Runnable removeTask = () -> {
            try {
                FileCenterRecordDTO dto = new FileCenterRecordDTO();
                dto.setFileType(FILE_TYPE_APPLY);
                dto.setSourceId(fileId);
                R<Void> result = fileCenterFeignService.remove(dto, SecurityConstants.INNER);
                if (result == null || result.getCode() != R.SUCCESS) {
                    log.warn("移除申报附件台账失败: applyFileId={}, msg={}", fileId,
                            result == null ? "无响应" : result.getMsg());
                }
            } catch (Exception e) {
                log.warn("移除申报附件台账异常: applyFileId={}", fileId, e);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    ioExecutor.execute(removeTask);
                }
            });
            return;
        }
        ioExecutor.execute(removeTask);
    }

    /**
     * 实际执行一次登记：成功标成功，失败累计次数并记录错误，达到上限标失败。
     */
    private void attempt(String fileId) {
        ApplyFile file = applyFileMapper.selectById(fileId);
        if (file == null || Integer.valueOf(DELETED).equals(file.getDeleted())) {
            return;
        }
        if (Integer.valueOf(FileRegisterStatusEnum.SUCCESS.getCode()).equals(file.getRegisterStatus())) {
            return;
        }
        ProjectApply apply = StringUtils.isBlank(file.getApplyId()) ? null : applyMapper.selectById(file.getApplyId());
        FileCenterRecordDTO dto = buildRecordDto(file, apply);
        try {
            R<Void> result = fileCenterFeignService.register(dto, SecurityConstants.INNER);
            if (result != null && result.getCode() == R.SUCCESS) {
                markSuccess(fileId);
                return;
            }
            markFailure(file, result == null ? "文件中心无响应" : result.getMsg());
        } catch (Exception e) {
            log.warn("登记申报附件台账异常: applyFileId={}", fileId, e);
            markFailure(file, e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        }
    }

    /**
     * 组装文件中心登记参数。
     */
    private FileCenterRecordDTO buildRecordDto(ApplyFile file, ProjectApply apply) {
        FileCenterRecordDTO dto = new FileCenterRecordDTO();
        dto.setFileType(FILE_TYPE_APPLY);
        dto.setSourceId(file.getId());
        dto.setFileName(file.getFileName());
        dto.setStorageKey(file.getStorageKey());
        dto.setSizeBytes(file.getSizeBytes() != null ? file.getSizeBytes() : file.getFileSize());
        dto.setExtension(file.getExtension());
        dto.setContentType(file.getContentType());
        dto.setUploaderId(file.getUploaderId());
        dto.setUploaderName(file.getUploaderName());
        dto.setBizId(apply != null ? apply.getId() : file.getApplyId());
        String bizName = UNBOUND_BIZ_NAME;
        if (apply != null) {
            bizName = StringUtils.isNotBlank(apply.getApplyNo()) ? apply.getApplyNo() : apply.getProjectName();
        }
        dto.setBizName(bizName);
        dto.setVersionNo(file.getVersionNo());
        dto.setCreatedTime(file.getCreatedTime());
        return dto;
    }

    /**
     * 判断是否已过当前失败次数对应的退避时间。
     */
    private boolean isDue(ApplyFile file, Date now) {
        Date lastAttempt = file.getRegisteredTime();
        if (lastAttempt == null) {
            return true;
        }
        int retryCount = file.getRegisterRetryCount() == null ? 0 : file.getRegisterRetryCount();
        long waitMillis = FileRegisterStatusEnum.backoffSeconds(retryCount) * 1000L;
        return now.getTime() - lastAttempt.getTime() >= waitMillis;
    }

    /**
     * 登记成功：状态置成功并记录登记时间。
     */
    private void markSuccess(String fileId) {
        applyFileMapper.update(null, new LambdaUpdateWrapper<ApplyFile>()
                .eq(ApplyFile::getId, fileId)
                .set(ApplyFile::getRegisterStatus, FileRegisterStatusEnum.SUCCESS.getCode())
                .set(ApplyFile::getRegisterError, null)
                .set(ApplyFile::getRegisteredTime, new Date()));
    }

    /**
     * 登记失败：累计重试次数，达到上限置失败，否则保持待登记等待定时重试。
     */
    private void markFailure(ApplyFile file, String errorMessage) {
        int currentCount = file.getRegisterRetryCount() == null ? 0 : file.getRegisterRetryCount();
        int nextCount = currentCount + 1;
        int nextStatus = nextCount >= FileRegisterStatusEnum.MAX_RETRY
                ? FileRegisterStatusEnum.FAILED.getCode() : FileRegisterStatusEnum.PENDING.getCode();
        applyFileMapper.update(null, new LambdaUpdateWrapper<ApplyFile>()
                .eq(ApplyFile::getId, file.getId())
                .set(ApplyFile::getRegisterStatus, nextStatus)
                .set(ApplyFile::getRegisterRetryCount, nextCount)
                .set(ApplyFile::getRegisterError, FileRegisterStatusEnum.truncateError(errorMessage))
                .set(ApplyFile::getRegisteredTime, new Date()));
    }

    /**
     * 手动重试前重置计数并置为待登记。
     */
    private void resetForManualRetry(String fileId) {
        applyFileMapper.update(null, new LambdaUpdateWrapper<ApplyFile>()
                .eq(ApplyFile::getId, fileId)
                .set(ApplyFile::getRegisterStatus, FileRegisterStatusEnum.PENDING.getCode())
                .set(ApplyFile::getRegisterRetryCount, 0)
                .set(ApplyFile::getRegisterError, null));
    }
}