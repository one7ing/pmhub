package com.laigeoffer.pmhub.system.async;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskEngine;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskRecord;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskSubmitRequest;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.progress.ProgressSnapshot;
import com.laigeoffer.pmhub.base.security.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

/**
 * system 异步导出任务提交服务：把 8 类导出统一包装为任务提交给公共内核。
 *
 * @author pmhub
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SystemExportService {

    private final AsyncTaskEngine systemAsyncTaskEngine;
    private final ObjectMapper objectMapper;

    /**
     * 提交导出任务；相同用户 + 相同条件存在运行中任务时直接复用。
     *
     * @param meta  导出业务类型
     * @param query 查询条件实体（可为空）
     * @return 任务对象（含 taskId、reused、progress）
     */
    public SysAsyncTask submit(SysExportBizTypeEnum meta, Object query) {
        if (meta == null) {
            throw new ServiceException("导出类型不能为空");
        }
        Map<String, Object> params = toParams(query);
        AsyncTaskSubmitRequest request = new AsyncTaskSubmitRequest();
        request.setUserId(SecurityUtils.getUserId());
        request.setUsername(SecurityUtils.getUsername());
        request.setBizType(meta.name());
        request.setTaskName(meta.getTaskName());
        request.setParams(params);
        AsyncTaskRecord record = systemAsyncTaskEngine.submit(request);
        return toViewModel(record);
    }

    /**
     * 把查询实体转换为去重参数 map，并移除空值、空白字符串与分页字段。
     */
    private Map<String, Object> toParams(Object query) {
        if (query == null) {
            return new HashMap<>();
        }
        try {
            Map<String, Object> raw = objectMapper.convertValue(query, new TypeReference<Map<String, Object>>() {});
            Map<String, Object> cleaned = new HashMap<>();
            if (raw != null) {
                for (Map.Entry<String, Object> entry : raw.entrySet()) {
                    String key = entry.getKey();
                    Object value = entry.getValue();
                    if ("pageNum".equals(key) || "pageSize".equals(key) || "orderByColumn".equals(key)
                            || "isAsc".equals(key) || "reasonable".equals(key)) {
                        continue;
                    }
                    if (value == null) {
                        continue;
                    }
                    if (value instanceof String && ((String) value).trim().isEmpty()) {
                        continue;
                    }
                    if (value instanceof Map && ((Map<?, ?>) value).isEmpty()) {
                        continue;
                    }
                    cleaned.put(key, value);
                }
            }
            return cleaned;
        } catch (Exception e) {
            log.error("system 导出条件序列化失败, bizType={}", metaName(query), e);
            throw new ServiceException("导出条件解析失败，请重新发起导出");
        }
    }

    private String metaName(Object query) {
        return query == null ? "null" : query.getClass().getSimpleName();
    }

    /**
     * 转换任务记录为前端展示对象，补充 taskId、复用标记与当前进度。
     */
    private SysAsyncTask toViewModel(AsyncTaskRecord record) {
        SysAsyncTask view = new SysAsyncTask();
        view.setId(record.getId());
        view.setTaskId(record.getId());
        view.setUserId(record.getUserId());
        view.setProjectId(record.getProjectId());
        view.setBizType(record.getBizType());
        view.setTaskName(record.getTaskName());
        view.setStatus(record.getStatus());
        view.setTotalCount(record.getTotalCount());
        view.setSuccessCount(record.getSuccessCount());
        view.setFailCount(record.getFailCount());
        view.setErrorMessage(record.getErrorMessage());
        view.setResultExpireTime(record.getResultExpireTime());
        view.setDestroyed(record.getDestroyed());
        view.setFinishTime(record.getFinishTime());
        view.setCreateTime(record.getCreateTime());
        view.setReused(Boolean.TRUE.equals(record.getReused()));
        ProgressSnapshot snapshot = systemAsyncTaskEngine.getProgressReporter().snapshot(record.getId());
        view.setProgress(snapshot);
        return view;
    }
}