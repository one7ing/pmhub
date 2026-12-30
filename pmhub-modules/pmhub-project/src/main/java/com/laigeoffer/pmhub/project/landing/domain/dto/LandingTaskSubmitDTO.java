package com.laigeoffer.pmhub.project.landing.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.Map;

/**
 * 申报服务投递过来的落地任务入参。
 *
 * @author pmhub
 */
@Data
public class LandingTaskSubmitDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 申报单 id，幂等键 */
    private String applyId;

    /** 申报单号快照 */
    private String applyNo;

    /** 审批类型编码 */
    private String typeCode;

    /** 申报标题 */
    private String title;

    /** 终审动作 */
    private String postAction;

    /** 业务数据快照 */
    private Map<String, Object> payload;
}