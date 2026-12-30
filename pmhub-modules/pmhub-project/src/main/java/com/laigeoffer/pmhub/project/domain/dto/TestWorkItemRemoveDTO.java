package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * 解除工作项关联入参。
 *
 * @author pmhub
 */
@Data
public class TestWorkItemRemoveDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String linkId;
}
