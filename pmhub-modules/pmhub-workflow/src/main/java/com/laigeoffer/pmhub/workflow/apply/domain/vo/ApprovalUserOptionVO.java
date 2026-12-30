package com.laigeoffer.pmhub.workflow.apply.domain.vo;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 指定人员下拉选项。
 *
 * @author pmhub
 */
@Data
public class ApprovalUserOptionVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long userId;

    private String userName;

    private String nickName;

    private Long deptId;

    private String deptName;

    /** 用户拥有的角色标识，供前端按角色估算可选人数 */
    private List<String> roleKeys = new ArrayList<>();
}