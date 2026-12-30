package com.laigeoffer.pmhub.workflow.apply.domain.dto;

import lombok.Data;

import javax.validation.constraints.Size;
import java.io.Serializable;

/**
 * 通过 / 驳回的入参。
 * <p>
 * 两个动作共用一个 DTO，区别只在 Service 里：
 * 通过时意见可空，驳回时必须填（不写原因学生不知道改什么）。
 *
 * @author pmhub
 */
@Data
public class ApproveDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 审批意见。驳回时必填 */
    @Size(max = 500, message = "审批意见不能超过 500 个字符")
    private String comment;
}
