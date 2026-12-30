package com.laigeoffer.pmhub.workflow.apply.domain.dto;

import lombok.Data;

import javax.validation.constraints.Size;
import java.io.Serializable;
import java.util.Map;

/**
 * 保存草稿的通用入参。
 * <p>
 * 不同审批类型字段不同，统一放在 formData 里按类型 schema 校验，
 * 不再为某一种申报单独定义字段。
 *
 * @author pmhub
 */
@Data
public class ApplySaveDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 有值就是改草稿，没值就是新建 */
    private String id;

    /** 审批类型编码，新建必填，修改时不可变更 */
    private String typeCode;

    /** 列表标题，可空由后端按类型生成 */
    @Size(max = 200, message = "标题不能超过 200 个字符")
    private String title;

    /** 动态表单填写值 */
    private Map<String, Object> formData;

    /** 兼容保留的附件 id 串，动态表单 upload 字段也会收集绑定 */
    private String attachmentIds;
}