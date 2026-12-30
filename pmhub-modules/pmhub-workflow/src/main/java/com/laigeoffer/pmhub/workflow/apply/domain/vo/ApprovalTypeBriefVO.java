package com.laigeoffer.pmhub.workflow.apply.domain.vo;

import com.laigeoffer.pmhub.workflow.apply.domain.dto.FormFieldDTO;
import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 启用的审批类型简要视图，给发起申报下拉使用。
 *
 * @author pmhub
 */
@Data
public class ApprovalTypeBriefVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String flowKey;

    private String flowName;

    private List<FormFieldDTO> formSchema = new ArrayList<>();

    private Integer builtIn;

    private String postAction;
}