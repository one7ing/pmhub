package com.laigeoffer.pmhub.workflow.apply.domain.vo;

import com.laigeoffer.pmhub.base.core.annotation.Excel;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 申报列表导出行。只放评审台账要看的列，内部字段（version/round/sync 状态）不导。
 *
 * @author pmhub
 */
@Data
public class ApplyExportVO implements Serializable {

    private static final long serialVersionUID = 1L;

    @Excel(name = "申报编号")
    private String applyNo;

    @Excel(name = "标题")
    private String title;

    @Excel(name = "审批类型")
    private String typeName;

    @Excel(name = "关联项目")
    private String bizProjectName;

    @Excel(name = "项目名称")
    private String projectName;

    @Excel(name = "所属学院")
    private String collegeName;

    @Excel(name = "负责人")
    private String leaderName;

    @Excel(name = "申请经费", suffix = "元")
    private BigDecimal budget;

    @Excel(name = "状态")
    private String statusLabel;

    @Excel(name = "提交时间")
    private String submittedTime;

    @Excel(name = "审结时间")
    private String finishedTime;
}
