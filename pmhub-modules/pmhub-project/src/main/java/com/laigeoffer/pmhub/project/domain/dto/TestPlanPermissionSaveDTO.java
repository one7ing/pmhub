package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 计划权限保存入参（整组重写）。
 *
 * @author pmhub
 */
@Data
public class TestPlanPermissionSaveDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String planId;

    private List<TestSubjectDTO> items;
}
