package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 执行页提缺陷入参。
 *
 * @author pmhub
 */
@Data
public class TestDefectCreateDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String planCaseId;

    private String title;

    /** 0 最高 ~ 4 最低，默认 2 普通 */
    private Integer priority;

    /** 处理人用户 ID，可空 */
    private Long assignTo;

    private String description;
}
