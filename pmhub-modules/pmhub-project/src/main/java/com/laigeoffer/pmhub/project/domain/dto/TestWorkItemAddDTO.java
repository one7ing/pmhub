package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 执行结果关联工作项入参。
 *
 * @author pmhub
 */
@Data
public class TestWorkItemAddDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String planCaseId;

    private List<String> workItemIds;
}
