package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 用例批量操作入参：MOVE / COPY / DELETE / LINK_PLAN。
 *
 * @author pmhub
 */
@Data
public class TestCaseBatchDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String action;

    private List<String> ids;

    private String moduleId;

    private String libraryId;

    private String planId;
}
