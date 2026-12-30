package com.laigeoffer.pmhub.workflow.apply.domain.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;

/**
 * 申报附件绑定入参。
 *
 * @author pmhub
 */
@Data
public class ApplyFileBindDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "申报单ID不能为空")
    private String applyId;

    /** 本次申报单保留的附件 ID，多个 ID 用英文逗号分隔；空字符串表示清空附件。 */
    private String attachmentIds;
}
