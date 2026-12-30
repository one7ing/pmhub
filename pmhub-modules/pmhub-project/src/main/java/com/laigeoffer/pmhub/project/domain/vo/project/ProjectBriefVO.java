package com.laigeoffer.pmhub.project.domain.vo.project;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 项目简要信息，供审批服务校验关联项目与预算使用。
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