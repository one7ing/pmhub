package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 用例导出/批量关联计划入参。
 *
 * @author pmhub
 */
@Data
public class TestCaseExportDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String libraryId;

    private List<String> ids;

    private String moduleId;

    private Boolean includeSub;
}
