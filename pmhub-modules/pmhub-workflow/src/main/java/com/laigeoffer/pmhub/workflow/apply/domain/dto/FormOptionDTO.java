package com.laigeoffer.pmhub.workflow.apply.domain.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 动态表单字段选项。
 *
 * @author pmhub
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FormOptionDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 展示文案 */
    private String label;

    /** 提交值 */
    private String value;
}