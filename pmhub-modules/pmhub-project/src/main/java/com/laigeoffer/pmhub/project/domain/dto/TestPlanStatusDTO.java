package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 计划状态流转入参。
 *
 * @author pmhub
 */
@Data
public class TestPlanStatusDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String planId;

    private String status;
}
