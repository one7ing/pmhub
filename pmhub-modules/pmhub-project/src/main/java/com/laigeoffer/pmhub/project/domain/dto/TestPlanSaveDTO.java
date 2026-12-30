package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * 测试计划保存入参。
 *
 * @author pmhub
 */
@Data
public class TestPlanSaveDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;

    private String projectId;

    private String name;

    private List<Long> ownerIds;

    private List<String> ownerNames;

    private String stage;

    private String startDate;

    private String endDate;

    private String remark;

    /** 自定义计划属性值：propertyId -> value（不传表示编辑时保留已有值） */
    private Map<String, String> propertyValues;
}
