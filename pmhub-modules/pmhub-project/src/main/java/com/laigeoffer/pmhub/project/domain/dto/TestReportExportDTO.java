package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 报告导出/删除入参。
 *
 * @author pmhub
 */
@Data
public class TestReportExportDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;
}
