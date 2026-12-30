package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * 用例属性保存入参。
 *
 * @author pmhub
 */
@Data
public class TestPropertySaveDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;

    private String name;

    private String propType;

    /** [{value,label}] */
    private List<Map<String, Object>> options;

    private Integer required;

    private Integer sortNo;

    private Integer enabled;
}
