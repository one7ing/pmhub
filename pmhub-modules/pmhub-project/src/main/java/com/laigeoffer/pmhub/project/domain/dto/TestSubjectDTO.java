package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 权限授权对象：ROLE 角色 / USER 成员。
 *
 * @author pmhub
 */
@Data
public class TestSubjectDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String subjectType;

    private String subjectId;

    private String subjectName;
}
