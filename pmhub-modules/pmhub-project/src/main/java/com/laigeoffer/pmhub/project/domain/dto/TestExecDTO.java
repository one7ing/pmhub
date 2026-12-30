package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 执行页保存入参。
 *
 * @author pmhub
 */
@Data
public class TestExecDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String planCaseId;

    /** PASS / FAIL / BLOCKED / SKIPPED */
    private String result;

    private String resultRemark;

    private List<TestStepDTO> steps;
}
