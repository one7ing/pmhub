package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 用例库保存入参。
 *
 * @author pmhub
 */
@Data
public class TestLibrarySaveDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;

    private String name;

    private String propertyConfigId;
}
