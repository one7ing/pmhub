package com.laigeoffer.pmhub.project.domain.vo.project.task;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import com.laigeoffer.pmhub.base.core.annotation.Excel;
import lombok.Data;

/**
 * 任务导入失败行报告。
 *
 * @author pmhub
 */
@Data
@ColumnWidth(18)
public class TaskImportErrorVO {

    @Excel(name = "Excel行号")
    @ExcelProperty(value = "Excel行号", index = 0)
    @ColumnWidth(10)
    private Integer rowNum;

    @Excel(name = "项目编码(必填)")
    @ExcelProperty(value = "项目编码(必填)", index = 1)
    private String projectCode;

    @Excel(name = "任务名称(必填)")
    @ExcelProperty(value = "任务名称(必填)", index = 2)
    private String taskName;

    @Excel(name = "优先级(必填)")
    @ExcelProperty(value = "优先级(必填)", index = 3)
    private String taskPriority;

    @Excel(name = "执行人(必填)")
    @ExcelProperty(value = "执行人(必填)", index = 4)
    private String username;

    @Excel(name = "开始时间")
    @ExcelProperty(value = "开始时间", index = 5)
    private String beginTime;

    @Excel(name = "结束时间")
    @ExcelProperty(value = "结束时间", index = 6)
    private String endTime;

    @Excel(name = "截止时间")
    @ExcelProperty(value = "截止时间", index = 7)
    private String closeTime;

    @Excel(name = "失败原因", width = 40)
    @ExcelProperty(value = "失败原因", index = 8)
    @ColumnWidth(40)
    private String errorMessage;
}
