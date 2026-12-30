package com.laigeoffer.pmhub.workflow.apply.domain.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 一个「名字 + 数量」的统计项，给首页图表用。
 * <p>
 * 柱状图和饼图需要的结构一模一样（一组 name/value），
 * 就用同一个类，不为两个图各造一个 VO。
 *
 * @author pmhub
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CountItemVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 维度名：状态码（DRAFT/PENDING_COUNSELOR...）或月份（2026-10） */
    private String name;

    /** 数量 */
    private Integer value;
}
