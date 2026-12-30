package com.laigeoffer.pmhub.project.domain.vo.ledger;

import com.alibaba.excel.annotation.ExcelProperty;
import com.laigeoffer.pmhub.base.core.annotation.Excel;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 台账导出行，与台账汇总列保持一致，不含审核相关字段。
 *
 * @author pmhub
 */
@Data
public class LedgerExportVO implements Serializable {

    private static final long serialVersionUID = 1L;

    @Excel(name = "项目编号")
    @ExcelProperty("项目编号")
    private String projectCode;

    @Excel(name = "项目名称")
    @ExcelProperty("项目名称")
    private String projectName;

    @Excel(name = "所属部门")
    @ExcelProperty("所属部门")
    private String collegeName;

    @Excel(name = "负责人")
    @ExcelProperty("负责人")
    private String leaderName;

    @Excel(name = "经费预算", suffix = "元")
    @ExcelProperty("经费预算(元)")
    private BigDecimal budget;

    @Excel(name = "已支出", suffix = "元")
    @ExcelProperty("已支出(元)")
    private BigDecimal spent;

    @Excel(name = "执行率", suffix = "%")
    @ExcelProperty("执行率(%)")
    private BigDecimal executeRate;

    @Excel(name = "工作项完成")
    @ExcelProperty("工作项完成")
    private String workItemProgress;

    @Excel(name = "完成度", suffix = "%")
    @ExcelProperty("完成度(%)")
    private BigDecimal progress;

    @Excel(name = "执行阶段")
    @ExcelProperty("执行阶段")
    private String runStageName;

    @Excel(name = "开始时间")
    @ExcelProperty("开始时间")
    private String beginTime;

    @Excel(name = "结束时间")
    @ExcelProperty("结束时间")
    private String endTime;
}