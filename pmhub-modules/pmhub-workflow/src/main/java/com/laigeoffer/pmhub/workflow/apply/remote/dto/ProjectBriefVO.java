package com.laigeoffer.pmhub.workflow.apply.remote.dto;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * workflow 调 project 服务返回的项目简要信息。
 *
 * @author pmhub
 */
@Data
public class ProjectBriefVO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 项目 id */
    private String id;

    /** 项目名称 */
    private String projectName;

    /** 当前项目预算 */
    private BigDecimal budget;
}