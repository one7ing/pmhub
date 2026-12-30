package com.laigeoffer.pmhub.system.async;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.laigeoffer.pmhub.base.core.async.AsyncResultFileHandle;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskResultFileStore;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.storage.FileStorage;
import com.laigeoffer.pmhub.base.core.storage.StoreFileRequest;
import com.laigeoffer.pmhub.base.core.storage.StoredFile;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.system.domain.SysFileRecord;
import com.laigeoffer.pmhub.system.mapper.SysFileRecordMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.Date;
import java.util.UUID;

/**
 * system 异步结果文件存储 SPI 实现：写统一存储并登记 sys_file_record（fileType=ASYNC_RESULT）。
 *
 * @author pmhub
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SysAsyncResultFileStore implements AsyncTaskResultFileStore {

    private static final String FILE_TYPE_ASYNC_RESULT = "ASYNC_RESULT";

    private final FileStorage fileStorage;
    private final SysFileRecordMapper sysFileRecordMapper;

    @Override
    public String save(String taskId, String bizType, String projectId, Long userId, String username,
                       String fileName, String bizDir, InputStream in) {
        StoredFile stored = fileStorage.store(in, StoreFileRequest.builder()
                .bizDir(bizDir)
                .originalName(fileName)
                .contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                .build());
        Date now = new Date();
        SysFileRecord record = new SysFileRecord();
        record.setId(UUID.randomUUID().toString().replace("-", ""));
        record.setFileType(FILE_TYPE_ASYNC_RESULT);
        record.setSourceId(record.getId());
        record.setBizId(taskId);
        record.setBizName(bizType);
        record.setFileName(fileName);
        record.setStorageKey(stored.getStorageKey());
        record.setSizeBytes(stored.getSizeBytes());
        record.setExtension(stored.getExtension());
        record.setContentType(stored.getContentType());
        record.setUploaderId(userId);
        record.setUploaderName(username);
        record.setVersionNo(1);
        record.setFileUrl("/system/async-task/result/" + taskId);
        record.setDeleted(0);
        record.setCreatedTime(now);
        record.setUpdatedTime(now);
        sysFileRecordMapper.insert(record);
        return record.getId();
    }

    @Override
    public AsyncResultFileHandle open(String fileId) {
        SysFileRecord record = sysFileRecordMapper.selectById(fileId);
        if (record == null || Integer.valueOf(1).equals(record.getDeleted())
                || StringUtils.isBlank(record.getStorageKey()) || !fileStorage.exists(record.getStorageKey())) {
            throw new ServiceException("结果文件不存在或已过期，请重新导出");
        }
        return new AsyncResultFileHandle(record.getId(), record.getFileName(), record.getSizeBytes(),
                fileStorage.open(record.getStorageKey()));
    }

    @Override
    public void delete(String fileId) {
        if (StringUtils.isBlank(fileId)) {
            return;
        }
        SysFileRecord record = sysFileRecordMapper.selectById(fileId);
        if (record == null || Integer.valueOf(1).equals(record.getDeleted())) {
            return;
        }
        if (StringUtils.isNotBlank(record.getStorageKey())) {
            try {
                fileStorage.delete(record.getStorageKey());
            } catch (Exception e) {
                log.warn("删除 system 异步结果物理文件失败, key={}", record.getStorageKey(), e);
            }
        }
        Date now = new Date();
        sysFileRecordMapper.update(null, new LambdaUpdateWrapper<SysFileRecord>()
                .eq(SysFileRecord::getId, fileId)
                .set(SysFileRecord::getDeleted, 1)
                .set(SysFileRecord::getDeletedTime, now)
                .set(SysFileRecord::getUpdatedTime, now));
    }
}