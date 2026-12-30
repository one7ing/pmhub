package com.laigeoffer.pmhub.project.domain.vo.test;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Data;

/**
 * 用例导出 Excel 行。
 *
 * @author pmhub
 */
@Data
@ColumnWidth(18)
public class TestCaseExportVO {

    @ExcelProperty(value = "编号", index = 0)
    private String caseNo;

    @ExcelProperty(value = "模块路径", index = 1)
    private String modulePath;

    @ExcelProperty(value = "用例名称*", index = 2)
    @ColumnWidth(28)
    private String title;

    @ExcelProperty(value = "优先级", index = 3)
    private String priority;

    @ExcelProperty(value = "用例类型", index = 4)
    private String caseType;

    @ExcelProperty(value = "前置条件", index = 5)
    @ColumnWidth(28)
    private String precondition;

    @ExcelProperty(value = "备注", index = 6)
    @ColumnWidth(28)
    private String remark;

    @ExcelProperty(value = "步骤序号", index = 7)
    private String stepNo;

    @ExcelProperty(value = "步骤描述", index = 8)
    @ColumnWidth(28)
    private String action;

    @ExcelProperty(value = "预期结果", index = 9)
    @ColumnWidth(28)
    private String expected;

    @ExcelProperty(value = "维护人", index = 10)
    private String maintainerName;

    @ExcelProperty(value = "关联工作项", index = 11)
    @ColumnWidth(28)
    private String workItems;

    @ExcelProperty(value = "关联缺陷", index = 12)
    @ColumnWidth(28)
    private String defects;
}