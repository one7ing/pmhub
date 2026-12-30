package com.laigeoffer.pmhub.workflow.apply.domain.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 审批人候选。
 * <p>
 * 学生提交时，前端拿这个列表渲染下拉框：
 * 只给他看本学院、指定角色的在职人员。
 * 后端在提交时还会再校验一次——不能因为前端下拉框里没有，就假设别人不会拼请求。
 *
 * @author pmhub
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ApproverVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long userId;

    private String nickName;

    private Long deptId;

    private String deptName;

    /** 角色标识，方便前端在混合列表里区分 */
    private String roleKey;
}
