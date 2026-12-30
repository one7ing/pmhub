package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 测试阶段选项。
 *
 * @author pmhub
 */
@Data
public class TestStageOptionDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 阶段编码，计划表 tc_plan.stage 保存该值 */
    private String value;

    /** 阶段展示名 */
    private String label;
}