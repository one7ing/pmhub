package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 测试计划自定义属性定义入参。
 *
 * @author pmhub
 */
@Data
public class TestPlanPropertyItemDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;

    private String name;

    /** TEXT / NUMBER / SELECT */
    private String propType;

    private List<TestStageOptionDTO> options;

    private Boolean required;

    private Boolean enabled;
}