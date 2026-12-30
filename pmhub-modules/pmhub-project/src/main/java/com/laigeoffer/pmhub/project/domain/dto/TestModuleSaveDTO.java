package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 模块保存入参。
 *
 * @author pmhub
 */
@Data
public class TestModuleSaveDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;

    private String libraryId;

    private String parentId;

    private String name;

    private Integer sortNo;
}
