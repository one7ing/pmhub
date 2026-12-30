package com.laigeoffer.pmhub.project.async;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.laigeoffer.pmhub.base.core.async.AsyncResultFileHandle;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskResultFileStore;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.storage.FileStorage;
import com.laigeoffer.pmhub.base.core.storage.StoreFileRequest;
import com.laigeoffer.pmhub.base.core.storage.StoredFile;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.project.domain.ProjectFile;
import com.laigeoffer.pmhub.project.mapper.ProjectFileMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.math.BigDecimal;
import java.util.Date;
import java.util.UUID;

/**
 * project 异步结果文件存储 SPI 实现：写统一存储并登记 pmhub_project_file（type=async_result）。
 *
 * @author pmhub
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ProjectAsyncResultFileStore implements AsyncTaskResultFileStore {

    private final FileStorage fileStorage;
    private final ProjectFileMapper projectFileMapper;

    @Override
    public String save(String taskId, String bizType, String projectId, Long userId, String username,
                       String fileName, String bizDir, InputStream in) {
        StoredFile stored = fileStorage.store(in, StoreFileRequest.builder()
                .bizDir(bizDir)
                .originalName(fileName)
                .contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                .build());
        Date now = new Date();
        ProjectFile file = new ProjectFile();
        file.setBizType("async_result");
        file.setType("async_result");
        file.setProjectId(projectId == null ? "" : projectId);
        file.setPtId(projectId == null ? "" : projectId);
        file.setCategory("async_result");
        file.setFieldKey(bizType);
        file.setBizId(taskId);
        file.setGroupId(UUID.randomUUID().toString().replace("-", ""));
        file.setVersion(1);
        file.setIsLatest(1);
        file.setFileName(fileName);
        file.setOriginalName(fileName);
        file.setStoredName(stored.getStoredName());
        file.setStorageKey(stored.getStorageKey());
        file.setPathName(fileStorage.resolvePath(stored.getStorageKey()).toString());
        file.setFileUrl("/project/async-task/result/" + taskId);
        file.setFileSize(BigDecimal.valueOf(stored.getSizeBytes() / 1024.0));
        file.setSizeBytes(stored.getSizeBytes());
        file.setContentType(stored.getContentType());
        file.setExtension(stored.getExtension());
        file.setUploaderId(userId);
        file.setUserId(userId);
        file.setUploaderName(username);
        file.setAuditStatus(0);
        file.setDeleted(0);
        file.setCreatedBy(username);
        file.setCreatedTime(now);
        file.setUpdatedBy(username);
        file.setUpdatedTime(now);
        file.setRegisterStatus(1);
        file.setRegisterRetryCount(0);
        file.setRegisteredTime(now);
        projectFileMapper.insert(file);
        return file.getId();
    }

    @Override
    public AsyncResultFileHandle open(String fileId) {
        ProjectFile file = projectFileMapper.selectById(fileId);
        if (file == null || (file.getDeleted() != null && file.getDeleted() == 1)) {
            throw new ServiceException("结果文件不存在或已过期，请重新导出");
        }
        if (StringUtils.isBlank(file.getStorageKey()) || !fileStorage.exists(file.getStorageKey())) {
            throw new ServiceException("结果文件不存在或已过期，请重新导出");
        }
        String downloadName = StringUtils.isNotBlank(file.getFileName())
                ? file.getFileName() : file.getOriginalName();
        return new AsyncResultFileHandle(file.getId(), downloadName, file.getSizeBytes(),
                fileStorage.open(file.getStorageKey()));
    }

    @Override
    public void delete(String fileId) {
        if (StringUtils.isBlank(fileId)) {
            return;
        }
        ProjectFile file = projectFileMapper.selectById(fileId);
        if (file == null || (file.getDeleted() != null && file.getDeleted() == 1)) {
            return;
        }
        if (StringUtils.isNotBlank(file.getStorageKey())) {
            try {
                fileStorage.delete(file.getStorageKey());
            } catch (Exception e) {
                log.warn("删除 project 异步结果物理文件失败: key={}", file.getStorageKey(), e);
            }
        }
        Date now = new Date();
        projectFileMapper.update(null, new LambdaUpdateWrapper<ProjectFile>()
                .eq(ProjectFile::getId, fileId)
                .set(ProjectFile::getDeleted, 1)
                .set(ProjectFile::getDeletedTime, now)
                .set(ProjectFile::getUpdatedTime, now));
    }
}