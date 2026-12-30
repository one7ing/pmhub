package com.laigeoffer.pmhub.workflow.apply.domain.vo;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

/**
 * 首页工作台数据。
 * <p>
 * 一个接口把首页要的东西全给出去，而不是让前端并发发五个请求：
 * 首页是登录后第一个页面，五个请求各自 200ms，最慢的那个决定白屏时间。
 * <p>
 * 所有数字都按当前登录人的数据范围算（学生=自己、辅导员/学院领导=本学院、校领导=全校），
 * 前端不传任何筛选参数，想改范围只能改角色。
 *
 * @author pmhub
 */
@Data
public class ApplyDashboardVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 范围内的申报单总数 */
    private Long total;

    /** 草稿数 */
    private Long draft;

    /** 审批中（三级里的任意一级） */
    private Long pending;

    /** 已通过 */
    private Long approved;

    /** 已驳回 */
    private Long rejected;

    /** 申请经费合计（元） */
    private BigDecimal budget;

    /** 待我审批的单数，和学生看到的「待办」是同一口径 */
    private Long todoCount;

    /** 发件箱里还没发出去的通知数 */
    private Long outboxWait;

    /** 发件箱里重试耗尽、等人工处理的通知数 */
    private Long outboxManual;

    /** 按状态分组，饼图用。name 是状态码，前端按字典翻中文 */
    private List<CountItemVO> statusStats;

    /** 按提交月份分组，柱状图用。只返回有数据的月份，缺的月份前端补 0 */
    private List<CountItemVO> monthStats;

    /** 最近 5 条申报，直接复用列表接口的查询 */
    private List<ApplyVO> recent;
}
