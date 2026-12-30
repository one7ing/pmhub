package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 批量 ID 入参（回收站还原/彻底删除、批量关联计划等）。
 *
 * @author pmhub
 */
@Data
public class TestCaseIdsDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private List<String> ids;
}
