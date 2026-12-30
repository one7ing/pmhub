package com.laigeoffer.pmhub.project.async;

import lombok.Data;

import java.util.List;

/**
 * 异步导出选中任务请求。
 *
 * @author pmhub
 */
@Data
public class TaskExportAsyncRequest {

    private List<String> taskIds;
}
