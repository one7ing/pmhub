package com.laigeoffer.pmhub.workflow.async;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.laigeoffer.pmhub.base.core.async.AsyncResultFileHandle;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskResultFileStore;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.storage.FileStorage;
import com.laigeoffer.pmhub.base.core.storage.StoreFileRequest;
import com.laigeoffer.pmhub.base.core.storage.StoredFile;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.workflow.apply.domain.ApplyFile;
import com.laigeoffer.pmhub.workflow.apply.mapper.ApplyFileMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.Date;
import java.util.UUID;

/**
 * workflow 异步结果文件存储 SPI 实现：写统一存储并登记 pmhub_apply_file（bizType=async_result）。
 *
 * @author pmhub
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WorkflowAsyncResultFileStore implements AsyncTaskResultFileStore {

    private static final String XLSX_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final FileStorage fileStorage;
    private final ApplyFileMapper applyFileMapper;

    @Override
    public String save(String taskId, String bizType, String projectId, Long userId, String username,
                       String fileName, String bizDir, InputStream in) {
        StoredFile stored = fileStorage.store(in, StoreFileRequest.builder()
                .bizDir(bizDir)
                .originalName(fileName)
                .contentType(XLSX_CONTENT_TYPE)
                .build());
        Date now = new Date();
        ApplyFile file = new ApplyFile();
        file.setBizType("async_result");
        file.setBizId(taskId);
        file.setFieldKey(bizType);
        file.setCategory("async_result");
        file.setGroupId(UUID.randomUUID().toString().replace("-", ""));
        file.setVersionNo(1);
        file.setIsLatest(1);
        file.setFileName(fileName);
        file.setStoredName(stored.getStoredName());
        file.setStorageKey(stored.getStorageKey());
        file.setPathName(fileStorage.resolvePath(stored.getStorageKey()).toString());
        file.setUrl("");
        file.setFileSize(stored.getSizeBytes());
        file.setSizeBytes(stored.getSizeBytes());
        file.setContentType(XLSX_CONTENT_TYPE);
        file.setExtension(stored.getExtension());
        file.setUploaderId(userId);
        file.setUploaderName(username);
        file.setBindStatus(0);
        file.setDeleted(0);
        file.setCreatedBy(username);
        file.setCreatedTime(now);
        file.setUpdatedBy(username);
        file.setUpdatedTime(now);
        applyFileMapper.insert(file);
        return file.getId();
    }

    @Override
    public AsyncResultFileHandle open(String fileId) {
        ApplyFile file = applyFileMapper.selectById(fileId);
        if (file == null || Integer.valueOf(1).equals(file.getDeleted())
                || StringUtils.isBlank(file.getStorageKey()) || !fileStorage.exists(file.getStorageKey())) {
            throw new ServiceException("结果文件不存在或已过期，请重新导出");
        }
        return new AsyncResultFileHandle(file.getId(), file.getFileName(), file.getSizeBytes(),
                fileStorage.open(file.getStorageKey()));
    }

    @Override
    public void delete(String fileId) {
        if (StringUtils.isBlank(fileId)) {
            return;
        }
        ApplyFile file = applyFileMapper.selectById(fileId);
        if (file == null || Integer.valueOf(1).equals(file.getDeleted())) {
            return;
        }
        if (StringUtils.isNotBlank(file.getStorageKey())) {
            try {
                fileStorage.delete(file.getStorageKey());
            } catch (Exception e) {
                log.warn("删除 workflow 异步结果物理文件失败, key={}", file.getStorageKey(), e);
            }
        }
        Date now = new Date();
        // @TableLogic 字段不能通过 updateById 更新，统一用 UpdateWrapper 显式置逻辑删除标记
        applyFileMapper.update(null, new LambdaUpdateWrapper<ApplyFile>()
                .eq(ApplyFile::getId, file.getId())
                .set(ApplyFile::getDeleted, 1)
                .set(ApplyFile::getDeletedTime, now)
                .set(ApplyFile::getUpdatedTime, now));
    }
}