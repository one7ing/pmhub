package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 计划内用例批量操作：SET_EXECUTOR / SET_RESULT / REMOVE / LINK_PLAN。
 *
 * @author pmhub
 */
@Data
public class TestPlanCaseBatchDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String planId;

    private List<String> planCaseIds;

    private String action;

    private Long executorId;

    private String executorName;

    private String result;

    private String targetPlanId;
}
