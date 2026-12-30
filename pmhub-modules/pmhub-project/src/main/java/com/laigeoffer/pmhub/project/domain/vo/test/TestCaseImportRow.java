package com.laigeoffer.pmhub.project.domain.vo.test;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Data;

/**
 * 用例导入 Excel 行（一行 = 一个步骤，连续相同「模块路径 + 用例名称」归并为一条用例）。
 *
 * @author pmhub
 */
@Data
@ColumnWidth(18)
public class TestCaseImportRow {

    @ExcelProperty(value = "模块路径", index = 0)
    private String modulePath;

    @ExcelProperty(value = "用例名称*", index = 1)
    @ColumnWidth(28)
    private String title;

    @ExcelProperty(value = "优先级", index = 2)
    private String priority;

    @ExcelProperty(value = "用例类型", index = 3)
    private String caseType;

    @ExcelProperty(value = "前置条件", index = 4)
    @ColumnWidth(28)
    private String precondition;

    @ExcelProperty(value = "备注", index = 5)
    @ColumnWidth(28)
    private String remark;

    @ExcelProperty(value = "步骤序号", index = 6)
    private String stepNo;

    @ExcelProperty(value = "步骤描述", index = 7)
    @ColumnWidth(28)
    private String action;

    @ExcelProperty(value = "预期结果", index = 8)
    @ColumnWidth(28)
    private String expected;

    @ExcelProperty(value = "维护人", index = 9)
    private String maintainerName;
}