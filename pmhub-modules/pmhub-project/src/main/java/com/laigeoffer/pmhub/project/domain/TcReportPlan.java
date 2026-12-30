package com.laigeoffer.pmhub.project.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

/**
 * 测试报告与测试计划的关联。
 * <p>
 * 一份报告可以汇总多个计划（一期就支持 1..N）：验收时通常既看系统测试也看回归，
 * 让用户出两份再手工合并不现实。planName 存快照，避免计划改名后旧报告显示新名字。
 *
 * @author pmhub
 */
@TableName("tc_report_plan")
@Data
public class TcReportPlan implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    private String reportId;

    private String planId;

    private String planName;
}
