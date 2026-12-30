package com.laigeoffer.pmhub.workflow.apply.domain.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import java.io.Serializable;

/**
 * 申报附件删除入参。
 *
 * @author pmhub
 */
@Data
public class ApplyFileDeleteDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotBlank(message = "附件ID不能为空")
    private String fileId;
}
