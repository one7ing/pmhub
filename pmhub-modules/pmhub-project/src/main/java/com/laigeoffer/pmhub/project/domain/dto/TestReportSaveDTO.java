package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 测试报告保存入参。
 *
 * @author pmhub
 */
@Data
public class TestReportSaveDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;

    private String projectId;

    private String name;

    private String templateId;

    private List<String> planIds;

    private String testerName;

    private String startDate;

    private String endDate;

    private String summary;
}
