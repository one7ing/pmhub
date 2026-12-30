package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 报告重命名入参。
 *
 * @author pmhub
 */
@Data
public class TestReportRenameDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;

    private String name;
}
