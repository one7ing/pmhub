package com.laigeoffer.pmhub.workflow.apply.support;

import com.laigeoffer.pmhub.workflow.apply.domain.dto.FormFieldDTO;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 通用表单校验与字段映射结果。
 * <p>
 * ApplyFormService 只负责把动态表单翻译成可落库的通用列与兼容列，
 * ApplyServiceImpl 负责把本结果写入实体，避免保存逻辑与校验逻辑搅在一起。
 *
 * @author pmhub
 */
@Data
public class ApplyFormContext implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 审批类型编码 */
    private String flowKey;

    /** 审批类型名称 */
    private String typeName;

    /** 列表标题 */
    private String title;

    /** 标准化后的表单值 */
    private Map<String, Object> formData = new LinkedHashMap<>();

    /** 表单值 JSON */
    private String formDataJson;

    /** 表单结构快照 JSON */
    private String formSchemaSnapshot;

    /** 当前字段定义 */
    private List<FormFieldDTO> schema = new ArrayList<>();

    /** 终审后动作 */
    private String postAction;

    /** upload 字段 -> 文件 id 列表，绑定附件时按 fieldKey 写入 */
    private Map<String, List<String>> uploadFieldFiles = new LinkedHashMap<>();

    /** 附件 id 汇总，兼容旧 attachment_ids 列 */
    private String attachmentIds;

    /** 项目申报兼容列 */
    private String projectName;

    private String description;

    private Long collegeId;

    private String collegeName;

    private BigDecimal budget;

    private Date beginTime;

    private Date endTime;

    /** 预算申报关联项目快照 */
    private String bizProjectId;

    private String bizProjectName;
}