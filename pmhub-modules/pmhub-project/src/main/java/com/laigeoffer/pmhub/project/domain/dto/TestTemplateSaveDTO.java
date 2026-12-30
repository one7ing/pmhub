package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * 报告模板保存入参。
 *
 * @author pmhub
 */
@Data
public class TestTemplateSaveDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;

    private String name;

    /** [{type,title,content}] */
    private List<Map<String, Object>> components;
}
