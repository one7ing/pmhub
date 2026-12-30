package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * 用例保存/修改入参。id 为空即新增；步骤、关联工作项整组提交、整组重写。
 *
 * @author pmhub
 */
@Data
public class TestCaseSaveDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;

    private String libraryId;

    private String moduleId;

    private String title;

    private String priority;

    private String caseType;

    private String precondition;

    private String remark;

    private Long maintainerId;

    private String maintainerName;

    /** 步骤：按数组顺序重写 step_no */
    private List<TestStepDTO> steps;

    /** 关联工作项/缺陷 ID（pmhub_project_task.id） */
    private List<String> workItemIds;

    /** 自定义属性值：propertyId -> value */
    private Map<String, String> propertyValues;
}
