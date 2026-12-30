package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 往计划里批量加入用例。加入时按 tc_case 的当前内容生成快照。
 *
 * @author pmhub
 */
@Data
public class TestPlanAddDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String planId;

    private List<String> caseIds;
}
