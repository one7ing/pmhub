package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 用例步骤传输对象：保存用例时只有 action/expected；
 * 计划内快照与执行页额外带实际结果与步骤结果。
 *
 * @author pmhub
 */
@Data
public class TestStepDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Integer stepNo;

    private String action;

    private String expected;

    /** 实际结果（执行页填写） */
    private String actual;

    /** 步骤结果：PASS/FAIL/BLOCKED/SKIPPED，可空表示未评 */
    private String result;
}
