package com.laigeoffer.pmhub.project.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.laigeoffer.pmhub.api.system.FileCenterFeignService;
import com.laigeoffer.pmhub.api.system.domain.dto.FileCenterRecordDTO;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.enums.FileRegisterStatusEnum;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.project.domain.Project;
import com.laigeoffer.pmhub.project.domain.ProjectFile;
import com.laigeoffer.pmhub.project.mapper.ProjectFileMapper;
import com.laigeoffer.pmhub.project.mapper.ProjectMapper;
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
 * 项目文件登记到系统文件中心的旁路服务。
 * <p>
 * 上传落库成功即视为业务成功；登记作为后置动作异步执行，失败记录状态并由定时任务指数退避重试，
 * 超过次数标记失败后由用户手动重试，不阻塞上传也不回滚业务数据。
 *
 * @author pmhub
 */
@Slf4j
@Service
public class FileRegisterService {

    private static final String FILE_TYPE_PROJECT = "PROJECT";
    private static final Integer DELETED = 1;
    private static final Integer NOT_DELETED = 0;

    private final ProjectFileMapper projectFileMapper;
    private final ProjectMapper projectMapper;
    private final FileCenterFeignService fileCenterFeignService;
    private final Executor ioExecutor;

    public FileRegisterService(ProjectFileMapper projectFileMapper,
                               ProjectMapper projectMapper,
                               FileCenterFeignService fileCenterFeignService,
                               @Qualifier("pmhubIoExecutor") Executor ioExecutor) {
        this.projectFileMapper = projectFileMapper;
        this.projectMapper = projectMapper;
        this.fileCenterFeignService = fileCenterFeignService;
        this.ioExecutor = ioExecutor;
    }

    /**
     * 初始化实体上的登记字段，上传落库前调用。
     *
     * @param entity 项目文件实体
     */
    public void markPending(ProjectFile entity) {
        entity.setRegisterStatus(FileRegisterStatusEnum.PENDING.getCode());
        entity.setRegisterRetryCount(0);
        entity.setRegisterError(null);
        entity.setRegisteredTime(null);
    }

    /**
     * 事务提交后异步尝试登记，避免登记耗时或失败影响上传返回。
     *
     * @param fileId 项目文件 ID
     */
    public void registerAfterCommit(String fileId) {
        if (StringUtils.isBlank(fileId)) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            // 事务未提交时，异步线程读取不到新记录，必须等提交完成后再投递
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    submitAsync(fileId);
                }
            });
            return;
        }
        submitAsync(fileId);
    }

    /**
     * 手动重试登记，同步执行一次并返回最新登记状态。
     *
     * @param fileId 项目文件 ID
     * @return 尝试后的登记状态码
     */
    public Integer retryNow(String fileId) {
        if (StringUtils.isBlank(fileId)) {
            throw new ServiceException("文件ID不能为空");
        }
        ProjectFile file = projectFileMapper.selectById(fileId);
        if (file == null || DELETED.equals(file.getDeleted())) {
            throw new ServiceException("文件不存在或已删除");
        }
        if (Integer.valueOf(FileRegisterStatusEnum.SUCCESS.getCode()).equals(file.getRegisterStatus())) {
            return file.getRegisterStatus();
        }
        // 手动重试重新给予完整重试次数
        resetForManualRetry(fileId);
        attempt(fileId);
        ProjectFile latest = projectFileMapper.selectById(fileId);
        return latest == null ? null : latest.getRegisterStatus();
    }

    /**
     * 扫描到期待重试的记录并逐条尝试登记。
     */
    public void retryDue() {
        List<ProjectFile> candidates = projectFileMapper.selectList(new LambdaQueryWrapper<ProjectFile>()
                .eq(ProjectFile::getDeleted, NOT_DELETED)
                .eq(ProjectFile::getRegisterStatus, FileRegisterStatusEnum.PENDING.getCode())
                .lt(ProjectFile::getRegisterRetryCount, FileRegisterStatusEnum.MAX_RETRY)
                .orderByAsc(ProjectFile::getRegisteredTime)
                .last("limit " + FileRegisterStatusEnum.RETRY_BATCH_SIZE));
        Date now = new Date();
        candidates.stream()
                .sorted(Comparator.comparing(ProjectFile::getRegisteredTime,
                        Comparator.nullsFirst(Comparator.naturalOrder())))
                .filter(file -> isDue(file, now))
                .forEach(file -> attempt(file.getId()));
    }

    /**
     * 事务提交后移除文件中心台账，失败仅记录日志，不影响业务删除。
     *
     * @param fileId 项目文件 ID
     */
    public void removeFromFileCenter(String fileId) {
        if (StringUtils.isBlank(fileId)) {
            return;
        }
        Runnable removeTask = () -> {
            try {
                FileCenterRecordDTO dto = new FileCenterRecordDTO();
                dto.setFileType(FILE_TYPE_PROJECT);
                dto.setSourceId(fileId);
                R<Void> result = fileCenterFeignService.remove(dto, SecurityConstants.INNER);
                if (result == null || result.getCode() != R.SUCCESS) {
                    log.warn("移除文件中心台账失败: fileId={}, msg={}", fileId, result == null ? "无响应" : result.getMsg());
                }
            } catch (Exception e) {
                log.warn("移除文件中心台账异常: fileId={}", fileId, e);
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
     * 投递异步登记任务，线程池拒绝策略下最多退化为调用线程执行。
     */
    private void submitAsync(String fileId) {
        ioExecutor.execute(() -> attempt(fileId));
    }

    /**
     * 实际执行一次登记：成功标成功，失败累计次数并记录错误，达到上限标失败。
     *
     * @param fileId 项目文件 ID
     */
    private void attempt(String fileId) {
        ProjectFile file = projectFileMapper.selectById(fileId);
        if (file == null || DELETED.equals(file.getDeleted())) {
            return;
        }
        if (Integer.valueOf(FileRegisterStatusEnum.SUCCESS.getCode()).equals(file.getRegisterStatus())) {
            return;
        }
        Project project = projectMapper.selectById(file.getProjectId());
        FileCenterRecordDTO dto = buildRecordDto(file, project);
        try {
            R<Void> result = fileCenterFeignService.register(dto, SecurityConstants.INNER);
            if (result != null && result.getCode() == R.SUCCESS) {
                markSuccess(fileId);
                return;
            }
            // 返回非成功码同样视为本次登记失败，进入重试
            markFailure(file, result == null ? "文件中心无响应" : result.getMsg());
        } catch (Exception e) {
            log.warn("登记文件中心台账异常: fileId={}", fileId, e);
            markFailure(file, e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        }
    }

    /**
     * 组装文件中心登记参数。
     */
    private FileCenterRecordDTO buildRecordDto(ProjectFile file, Project project) {
        FileCenterRecordDTO dto = new FileCenterRecordDTO();
        dto.setFileType(FILE_TYPE_PROJECT);
        dto.setSourceId(file.getId());
        dto.setFileName(file.getFileName());
        dto.setStorageKey(file.getStorageKey());
        dto.setSizeBytes(file.getSizeBytes());
        dto.setExtension(file.getExtension());
        dto.setContentType(file.getContentType());
        dto.setUploaderId(file.getUploaderId());
        dto.setUploaderName(file.getUploaderName());
        dto.setBizId(file.getProjectId());
        dto.setBizName(project != null && StringUtils.isNotBlank(project.getProjectName())
                ? project.getProjectName() : file.getProjectId());
        dto.setVersionNo(file.getVersion());
        dto.setFileUrl(file.getFileUrl());
        dto.setCreatedTime(file.getCreatedTime());
        return dto;
    }

    /**
     * 判断是否已过当前失败次数对应的退避时间。
     */
    private boolean isDue(ProjectFile file, Date now) {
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
        projectFileMapper.update(null, new LambdaUpdateWrapper<ProjectFile>()
                .eq(ProjectFile::getId, fileId)
                .set(ProjectFile::getRegisterStatus, FileRegisterStatusEnum.SUCCESS.getCode())
                .set(ProjectFile::getRegisterError, null)
                .set(ProjectFile::getRegisteredTime, new Date()));
    }

    /**
     * 登记失败：累计重试次数，达到上限置失败，否则保持待登记等待定时重试。
     */
    private void markFailure(ProjectFile file, String errorMessage) {
        int currentCount = file.getRegisterRetryCount() == null ? 0 : file.getRegisterRetryCount();
        int nextCount = currentCount + 1;
        int nextStatus = nextCount >= FileRegisterStatusEnum.MAX_RETRY
                ? FileRegisterStatusEnum.FAILED.getCode() : FileRegisterStatusEnum.PENDING.getCode();
        projectFileMapper.update(null, new LambdaUpdateWrapper<ProjectFile>()
                .eq(ProjectFile::getId, file.getId())
                .set(ProjectFile::getRegisterStatus, nextStatus)
                .set(ProjectFile::getRegisterRetryCount, nextCount)
                .set(ProjectFile::getRegisterError, FileRegisterStatusEnum.truncateError(errorMessage))
                .set(ProjectFile::getRegisteredTime, new Date()));
    }

    /**
     * 手动重试前重置计数并置为待登记，避免同步尝试并发覆盖。
     */
    private void resetForManualRetry(String fileId) {
        projectFileMapper.update(null, new LambdaUpdateWrapper<ProjectFile>()
                .eq(ProjectFile::getId, fileId)
                .set(ProjectFile::getRegisterStatus, FileRegisterStatusEnum.PENDING.getCode())
                .set(ProjectFile::getRegisterRetryCount, 0)
                .set(ProjectFile::getRegisterError, null));
    }
}