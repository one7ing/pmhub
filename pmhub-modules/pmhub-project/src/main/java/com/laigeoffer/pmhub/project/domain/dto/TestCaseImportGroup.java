package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 用例导入时按「模块路径 + 用例名称」归并出的一条用例（含多个步骤）。
 *
 * @author pmhub
 */
@Data
public class TestCaseImportGroup implements Serializable {

    private static final long serialVersionUID = 1L;

    private String modulePath;

    private TestCaseSaveDTO data;

    /** 该用例占用的 Excel 行号（失败时回写错误报告） */
    private List<Integer> rowNums = new ArrayList<>();
}