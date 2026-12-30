package com.laigeoffer.pmhub.workflow.async;

import lombok.Data;

/**
 * workflow 异步任务分页查询。
 *
 * @author pmhub
 */
@Data
public class WorkflowAsyncTaskQuery {

    private Integer pageNum = 1;

    private Integer pageSize = 10;
}