package com.laigeoffer.pmhub.system.async;

import lombok.Data;

/**
 * 任务中心分页查询入参。
 *
 * @author pmhub
 */
@Data
public class TaskCenterQuery {

    private Integer pageNum = 1;
    private Integer pageSize = 10;
    /** 业务分类编码：PROJECT_TASK / PROJECT_LEDGER / TEST_MANAGE / WORKFLOW_APPLY / SYSTEM_MANAGE */
    private String category;
    private String bizType;
    private String status;
}