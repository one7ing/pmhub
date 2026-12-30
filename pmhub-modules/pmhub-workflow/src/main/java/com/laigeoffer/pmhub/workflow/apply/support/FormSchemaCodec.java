package com.laigeoffer.pmhub.workflow.apply.support;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.FormFieldDTO;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 审批类型 JSON 字段编解码器。
 * <p>
 * 实体里的 formSchema / postConfig 均按字符串存库，由本组件统一转成 DTO / Map，
 * 避免依赖 MyBatis JSON TypeHandler 的全局配置。
 *
 * @author pmhub
 */
@Component
public class FormSchemaCodec {

    private static final TypeReference<List<FormFieldDTO>> SCHEMA_TYPE = new TypeReference<List<FormFieldDTO>>() {
    };

    private static final TypeReference<Map<String, Object>> CONFIG_TYPE = new TypeReference<Map<String, Object>>() {
    };

    private final ObjectMapper objectMapper;

    public FormSchemaCodec(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 解析表单结构 JSON。
     *
     * @param json 表单结构 JSON 字符串
     * @return 字段列表，空串返回空列表
     */
    public List<FormFieldDTO> readSchema(String json) {
        // 未配置表单时返回空列表，调用方可以直接遍历
        if (StringUtils.isBlank(json)) {
            return new ArrayList<>();
        }
        try {
            List<FormFieldDTO> schema = objectMapper.readValue(json, SCHEMA_TYPE);
            // JSON null 也按空表单处理
            return schema == null ? new ArrayList<>() : schema;
        } catch (JsonProcessingException e) {
            throw new ServiceException("表单配置格式错误，请检查 JSON 是否合法");
        }
    }

    /**
     * 序列化表单结构。
     *
     * @param schema 字段列表
     * @return JSON 字符串，空列表返回 null
     */
    public String writeSchema(List<FormFieldDTO> schema) {
        // 空表单无需落库 JSON 字符串
        if (schema == null || schema.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(schema);
        } catch (JsonProcessingException e) {
            throw new ServiceException("表单配置序列化失败");
        }
    }

    /**
     * 解析通用表单值 JSON。
     *
     * @param json 表单值 JSON 字符串
     * @return 表单值 Map，空串返回空 Map
     */
    public Map<String, Object> readFormData(String json) {
        // 未填写表单时返回空 Map，前端渲染不用判空
        if (StringUtils.isBlank(json)) {
            return new java.util.LinkedHashMap<>();
        }
        try {
            Map<String, Object> data = objectMapper.readValue(json, CONFIG_TYPE);
            return data == null ? new java.util.LinkedHashMap<>() : data;
        } catch (JsonProcessingException e) {
            throw new ServiceException("表单填写内容格式错误，请重新编辑");
        }
    }

    /**
     * 序列化通用表单值。
     *
     * @param formData 表单值 Map
     * @return JSON 字符串，null 或空 Map 返回 null
     */
    public String writeFormData(Map<String, Object> formData) {
        // 空表单不写 JSON，列表和详情按空值处理
        if (formData == null || formData.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(formData);
        } catch (JsonProcessingException e) {
            throw new ServiceException("表单填写内容序列化失败");
        }
    }

    /**
     * 解析终审动作参数 JSON。
     *
     * @param json 动作参数 JSON 字符串
     * @return 参数 Map，空串返回 null
     */
    public Map<String, Object> readConfig(String json) {
        // 无配置返回 null，与 NONE 动作保持一致
        if (StringUtils.isBlank(json)) {
            return null;
        }
        try {
            return objectMapper.readValue(json, CONFIG_TYPE);
        } catch (JsonProcessingException e) {
            throw new ServiceException("终审动作配置格式错误，请检查 JSON 是否合法");
        }
    }

    /**
     * 序列化终审动作参数。
     *
     * @param config 参数 Map
     * @return JSON 字符串，null 或空 Map 返回 null
     */
    public String writeConfig(Map<String, Object> config) {
        // NONE 动作或没有参数时不写 JSON
        if (config == null || config.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(config);
        } catch (JsonProcessingException e) {
            throw new ServiceException("终审动作配置序列化失败");
        }
    }

    /**
     * 深拷贝字段列表，避免校验过程修改调用方入参。
     *
     * @param schema 原字段列表
     * @return 不可变视图，仅用于比较
     */
    public List<FormFieldDTO> emptyIfNull(List<FormFieldDTO> schema) {
        return schema == null ? Collections.emptyList() : schema;
    }
}