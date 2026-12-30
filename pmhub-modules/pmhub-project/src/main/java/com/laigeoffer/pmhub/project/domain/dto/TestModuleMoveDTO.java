package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 模块移动/排序入参。
 *
 * @author pmhub
 */
@Data
public class TestModuleMoveDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;

    private String parentId;

    private Integer sortNo;
}
