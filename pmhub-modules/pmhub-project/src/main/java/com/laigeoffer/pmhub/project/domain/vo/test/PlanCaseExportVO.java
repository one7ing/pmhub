package com.laigeoffer.pmhub.project.domain.vo.test;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import lombok.Data;

/**
 * 计划内用例导出 Excel 行。
 *
 * @author pmhub
 */
@Data
@ColumnWidth(18)
public class PlanCaseExportVO {

    @ExcelProperty(value = "编号", index = 0)
    private String caseNo;

    @ExcelProperty(value = "用例名称", index = 1)
    @ColumnWidth(28)
    private String caseTitle;

    @ExcelProperty(value = "优先级", index = 2)
    private String priority;

    @ExcelProperty(value = "类型", index = 3)
    private String caseType;

    @ExcelProperty(value = "执行人", index = 4)
    private String executorName;

    @ExcelProperty(value = "执行结果", index = 5)
    private String resultName;

    @ExcelProperty(value = "最后执行时间", index = 6)
    private String executedAt;

    @ExcelProperty(value = "实际结果", index = 7)
    @ColumnWidth(28)
    private String actualResult;

    @ExcelProperty(value = "执行结果备注", index = 8)
    @ColumnWidth(28)
    private String resultRemark;
}