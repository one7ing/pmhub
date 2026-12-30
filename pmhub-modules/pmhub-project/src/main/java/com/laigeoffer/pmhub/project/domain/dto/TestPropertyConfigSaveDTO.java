package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 用例属性配置保存入参。
 *
 * @author pmhub
 */
@Data
public class TestPropertyConfigSaveDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;

    private String name;

    private List<String> propertyIds;
}
