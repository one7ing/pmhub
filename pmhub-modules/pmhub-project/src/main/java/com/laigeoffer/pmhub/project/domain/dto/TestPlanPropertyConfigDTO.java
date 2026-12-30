package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 测试计划属性配置保存入参（测试阶段选项 + 自定义属性）。
 *
 * @author pmhub
 */
@Data
public class TestPlanPropertyConfigDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private List<TestStageOptionDTO> stageOptions;

    private List<TestPlanPropertyItemDTO> properties;
}