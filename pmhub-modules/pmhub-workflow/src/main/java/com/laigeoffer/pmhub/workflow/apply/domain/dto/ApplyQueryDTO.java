package com.laigeoffer.pmhub.workflow.apply.domain.dto;

import com.laigeoffer.pmhub.base.core.core.domain.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 申报单列表查询条件。
 * <p>
 * 数据范围仍由后端按登录人角色计算，前端只能传页面筛选条件。
 *
 * @author pmhub
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ApplyQueryDTO extends PageQuery {

    private static final long serialVersionUID = 1L;

    /** 审批类型编码，精确筛选 */
    private String typeCode;

    /** 关键词，模糊匹配标题、单号、关联项目 */
    private String keyword;

    /** 项目名称，模糊查（兼容旧调用） */
    private String projectName;

    /** 状态，精确查 */
    private String status;

    /** 申报编号，精确查 */
    private String applyNo;
}