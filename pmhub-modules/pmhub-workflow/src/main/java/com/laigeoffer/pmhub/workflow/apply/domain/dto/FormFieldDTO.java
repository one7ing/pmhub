package com.laigeoffer.pmhub.workflow.apply.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 动态表单单个字段定义。
 *
 * @author pmhub
 */
@Data
public class FormFieldDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 字段标识，formData 的 key */
    private String key;

    /** 字段名称 */
    private String label;

    /** 字段类型，见 FormFieldTypeEnum */
    private String type;

    /** 是否必填 */
    private Boolean required;

    /** 输入提示 */
    private String placeholder;

    /** 最大长度，仅 input / textarea 有效 */
    private Integer maxLength;

    /**
     * 动态选项来源。
     * PROJECT：预算申报的关联项目字段从项目列表动态加载；
     * DEPT：项目申报的承担部门字段从系统部门目录动态加载；两种来源 options 均可为空。
     */
    private String optionSource;

    /** 选项列表，select / multiSelect 使用 */
    private List<FormOptionDTO> options = new ArrayList<>();
}