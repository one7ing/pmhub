package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.Map;

/**
 * 执行配置保存入参。
 *
 * @author pmhub
 */
@Data
public class TestPlanConfigDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** PLAN / PROJECT */
    private String scope;

    private String planId;

    private String projectId;

    /** {PASS:{stepActual,remark,needDefect}, FAIL:{...}, BLOCKED:{...}, SKIPPED:{...}} */
    private Map<String, Object> matrix;

    /** 是否同时写为项目默认 */
    private Boolean applyToProjectDefault;
}
