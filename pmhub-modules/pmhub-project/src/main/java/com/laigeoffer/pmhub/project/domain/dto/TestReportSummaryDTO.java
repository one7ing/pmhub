package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 报告总结保存入参。
 *
 * @author pmhub
 */
@Data
public class TestReportSummaryDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;

    private String summary;
}
