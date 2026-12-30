package com.laigeoffer.pmhub.project.async;

import lombok.Data;

/**
 * 异步任务分页查询参数。
 *
 * @author pmhub
 */
@Data
public class AsyncTaskQuery {

    private Integer pageNum = 1;
    private Integer pageSize = 10;
    private String bizType;
    private String status;
}
