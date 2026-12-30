package com.laigeoffer.pmhub.project.domain.vo.project;

import com.alibaba.excel.annotation.ExcelProperty;
import com.laigeoffer.pmhub.base.core.annotation.Excel;
import lombok.Data;

import java.io.Serializable;

/**
 * 项目列表导出行，列与项目列表页展示列保持一致。
 *
 * @author pmhub
 */
@Data
public class ProjectExportVO implements Serializable {

    private static final long serialVersionUID = 1L;

    @Excel(name = "项目编号")
    @ExcelProperty("项目编号")
    private String projectCode;

    @Excel(name = "项目名称")
    @ExcelProperty("项目名称")
    private String projectName;

    @Excel(name = "执行阶段")
    @ExcelProperty("执行阶段")
    private String runStageName;

    @Excel(name = "负责人")
    @ExcelProperty("负责人")
    private String leaderName;

    @Excel(name = "所属部门")
    @ExcelProperty("所属部门")
    private String collegeName;

    @Excel(name = "开始时间")
    @ExcelProperty("开始时间")
    private String closeBeginTime;

    @Excel(name = "结束时间")
    @ExcelProperty("结束时间")
    private String closeEndTime;

    @Excel(name = "进度")
    @ExcelProperty("进度")
    private String progress;

    @Excel(name = "工作项数")
    @ExcelProperty("工作项数")
    private Integer taskCount;
}