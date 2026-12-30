package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 计划用例导出/移除用例入参。
 *
 * @author pmhub
 */
@Data
public class TestPlanExportDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String planId;

    private List<String> planCaseIds;
}
