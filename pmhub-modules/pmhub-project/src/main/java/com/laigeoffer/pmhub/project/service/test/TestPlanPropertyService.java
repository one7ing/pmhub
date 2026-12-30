package com.laigeoffer.pmhub.project.service.test;

import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.project.domain.TcPlanProperty;
import com.laigeoffer.pmhub.project.domain.TcPlanPropertyValue;
import com.laigeoffer.pmhub.project.domain.dto.TestPlanPropertyConfigDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestPlanPropertyItemDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestStageOptionDTO;
import com.laigeoffer.pmhub.project.mapper.TcPlanPropertyMapper;
import com.laigeoffer.pmhub.project.mapper.TcPlanPropertyValueMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 测试计划属性：测试阶段选项可配置 + 轻量自定义属性定义与计划属性值。
 * <p>
 * 收编自 ONES 配置中心「测试计划属性」，仅管理员可修改全局配置；
 * 计划负责人/可编辑成员在保存计划时维护本计划的自定义属性值。
 *
 * @author pmhub
 */
@Service
@RequiredArgsConstructor
public class TestPlanPropertyService {

    /** 系统属性：测试阶段 */
    public static final String STAGE_PROP_KEY = "stage";
    private static final int MAX_STAGE_OPTIONS = 20;
    private static final int MAX_CUSTOM_PROPERTIES = 30;
    private static final int MAX_PROPERTY_NAME_LENGTH = 30;
    private static final int MAX_SELECT_OPTIONS = 50;
    private static final int MAX_OPTION_LENGTH = 40;
    private static final int MAX_VALUE_LENGTH = 1000;
    private static final List<String> CUSTOM_TYPES = List.of("TEXT", "NUMBER", "SELECT");

    private final TcPlanPropertyMapper propertyMapper;
    private final TcPlanPropertyValueMapper valueMapper;
    private final TestAccessGuard accessGuard;

    /**
     * 计划属性配置：阶段选项、自定义属性定义以及当前用户是否可管理全局配置。
     */
    public Map<String, Object> getConfig() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("stageOptions", getStageOptions());
        result.put("properties", listEnabledProperties());
        result.put("canManage", accessGuard.isAdmin());
        return result;
    }

    /**
     * 保存计划属性配置（仅管理员）：更新测试阶段选项并同步自定义属性定义。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> saveConfig(TestPlanPropertyConfigDTO dto) {
        if (!accessGuard.isAdmin()) {
            throw new ServiceException("仅管理员可修改计划属性配置");
        }
        if (dto == null) {
            throw new ServiceException("计划属性配置不能为空");
        }
        List<TestStageOptionDTO> stageOptions = normalizeOptions(dto.getStageOptions(), "测试阶段", MAX_STAGE_OPTIONS);
        String username = accessGuard.currentUsername();
        Date now = new Date();
        saveStageProperty(stageOptions, username, now);
        saveCustomProperties(dto.getProperties(), username, now);
        return getConfig();
    }

    /**
     * 校验并归一化测试阶段：为空取配置中的第一项，旧计划保留未删阶段值以兼容历史数据。
     */
    public String resolveStage(String stage, String currentStage) {
        List<TestStageOptionDTO> options = getStageOptions();
        String fallback = options.isEmpty() ? "SYSTEM" : options.get(0).getValue();
        String target = stage == null || stage.isBlank() ? fallback : stage.trim();
        for (TestStageOptionDTO option : options) {
            if (option.getValue().equals(target)) {
                return target;
            }
        }
        // 历史计划保存时阶段选项可能已被管理员删除，未改动阶段时允许原值继续保存
        if (currentStage != null && currentStage.equals(target)) {
            return target;
        }
        throw new ServiceException("测试阶段不合法");
    }

    /**
     * 启用的自定义属性定义（不含测试阶段系统属性），按排序号升序。
     */
    public List<Map<String, Object>> listEnabledProperties() {
        List<TcPlanProperty> rows = propertyMapper.selectList(new LambdaQueryWrapper<TcPlanProperty>()
                .eq(TcPlanProperty::getSystemFlag, 0)
                .eq(TcPlanProperty::getEnabled, 1)
                .eq(TcPlanProperty::getDeleted, 0)
                .orderByAsc(TcPlanProperty::getSortNo)
                .orderByAsc(TcPlanProperty::getCreatedTime));
        List<Map<String, Object>> list = new ArrayList<>();
        if (rows == null) {
            return list;
        }
        for (TcPlanProperty row : rows) {
            list.add(toPropertyView(row));
        }
        return list;
    }

    /**
     * 查询计划已保存的自定义属性值：propertyId -> value。
     */
    public Map<String, String> getValues(String planId) {
        Map<String, String> values = new LinkedHashMap<>();
        if (planId == null || planId.isBlank()) {
            return values;
        }
        List<TcPlanPropertyValue> rows = valueMapper.selectList(new LambdaQueryWrapper<TcPlanPropertyValue>()
                .eq(TcPlanPropertyValue::getPlanId, planId));
        if (rows == null) {
            return values;
        }
        for (TcPlanPropertyValue row : rows) {
            if (row.getPropertyId() != null) {
                values.put(row.getPropertyId(), row.getValueText() == null ? "" : row.getValueText());
            }
        }
        return values;
    }

    /**
     * 校验自定义属性值，返回清理后的 propertyId -> value（空值不写入）。
     * requireAll=true 时必填属性必须存在，用于新建计划；编辑计划仅在显式提交属性时调用。
     */
    public Map<String, String> validateValues(Map<String, String> input, boolean requireAll) {
        Map<String, String> raw = input == null ? Collections.emptyMap() : input;
        Map<String, String> cleaned = new LinkedHashMap<>();
        for (Map<String, Object> prop : listEnabledProperties()) {
            String propertyId = String.valueOf(prop.get("id"));
            String propertyName = String.valueOf(prop.get("name"));
            boolean required = Boolean.TRUE.equals(prop.get("required"));
            String rawValue = raw.get(propertyId);
            String value = rawValue == null ? "" : rawValue.trim();
            if (value.isEmpty()) {
                if (required && requireAll) {
                    throw new ServiceException("请填写计划属性「" + propertyName + "」");
                }
                continue;
            }
            if (value.length() > MAX_VALUE_LENGTH) {
                throw new ServiceException("计划属性「" + propertyName + "」不能超过 " + MAX_VALUE_LENGTH + " 个字符");
            }
            String propType = String.valueOf(prop.get("propType"));
            if ("NUMBER".equals(propType)) {
                try {
                    new BigDecimal(value);
                } catch (NumberFormatException ex) {
                    throw new ServiceException("计划属性「" + propertyName + "」需为数字");
                }
            }
            if ("SELECT".equals(propType)) {
                List<TestStageOptionDTO> options = parseOptions(prop.get("options"));
                boolean matched = options.stream().anyMatch(o -> value.equals(o.getValue()));
                if (!matched) {
                    throw new ServiceException("计划属性「" + propertyName + "」的选项不合法");
                }
            }
            cleaned.put(propertyId, value);
        }
        return cleaned;
    }

    /**
     * 重写保存计划自定义属性值（先删后插，保证同一计划每个属性只有一条值）。
     */
    public void saveValues(String planId, Map<String, String> input, boolean requireAll) {
        if (planId == null || planId.isBlank()) {
            throw new ServiceException("测试计划 ID 不能为空");
        }
        Map<String, String> values = validateValues(input, requireAll);
        valueMapper.delete(new LambdaQueryWrapper<TcPlanPropertyValue>()
                .eq(TcPlanPropertyValue::getPlanId, planId));
        Date now = new Date();
        for (Map.Entry<String, String> entry : values.entrySet()) {
            TcPlanPropertyValue row = new TcPlanPropertyValue();
            row.setPlanId(planId);
            row.setPropertyId(entry.getKey());
            row.setValueText(entry.getValue());
            row.setCreatedTime(now);
            row.setUpdatedTime(now);
            valueMapper.insert(row);
        }
    }

    /**
     * 当前生效的测试阶段选项，数据库缺失或配置为空时回退内置 5 项。
     */
    public List<TestStageOptionDTO> getStageOptions() {
        TcPlanProperty stage = findStageProperty();
        List<TestStageOptionDTO> options = stage == null ? new ArrayList<>() : parseOptions(stage.getOptionsJson());
        if (options.isEmpty()) {
            return defaultStageOptions();
        }
        return options;
    }

    // ==================================================================
    // 内部方法
    // ==================================================================

    private TcPlanProperty findStageProperty() {
        List<TcPlanProperty> rows = propertyMapper.selectList(new LambdaQueryWrapper<TcPlanProperty>()
                .eq(TcPlanProperty::getPropKey, STAGE_PROP_KEY)
                .eq(TcPlanProperty::getDeleted, 0)
                .last("LIMIT 1"));
        return rows == null || rows.isEmpty() ? null : rows.get(0);
    }

    private void saveStageProperty(List<TestStageOptionDTO> options, String username, Date now) {
        TcPlanProperty stage = findStageProperty();
        boolean creating = stage == null;
        if (creating) {
            stage = new TcPlanProperty();
            stage.setPropKey(STAGE_PROP_KEY);
            stage.setName("测试阶段");
            stage.setPropType("SELECT");
            stage.setSystemFlag(1);
            stage.setRequired(1);
            stage.setEnabled(1);
            stage.setSortNo(1);
            stage.setDeleted(0);
            stage.setCreatedBy(username);
            stage.setCreatedTime(now);
        }
        stage.setOptionsJson(JSON.toJSONString(options));
        stage.setUpdatedBy(username);
        stage.setUpdatedTime(now);
        if (creating) {
            propertyMapper.insert(stage);
        } else {
            propertyMapper.updateById(stage);
        }
    }

    private void saveCustomProperties(List<TestPlanPropertyItemDTO> items, String username, Date now) {
        List<TestPlanPropertyItemDTO> incoming = items == null ? Collections.emptyList() : items;
        if (incoming.size() > MAX_CUSTOM_PROPERTIES) {
            throw new ServiceException("自定义属性最多 " + MAX_CUSTOM_PROPERTIES + " 个");
        }
        List<TcPlanProperty> existingRows = propertyMapper.selectList(new LambdaQueryWrapper<TcPlanProperty>()
                .eq(TcPlanProperty::getSystemFlag, 0)
                .eq(TcPlanProperty::getDeleted, 0));
        Map<String, TcPlanProperty> existing = new LinkedHashMap<>();
        if (existingRows != null) {
            for (TcPlanProperty row : existingRows) {
                existing.put(row.getId(), row);
            }
        }
        Set<String> keepIds = new HashSet<>();
        Set<String> names = new HashSet<>();
        for (int i = 0; i < incoming.size(); i++) {
            TestPlanPropertyItemDTO item = incoming.get(i);
            TcPlanProperty row;
            boolean creating = item == null || item.getId() == null || item.getId().isBlank();
            if (creating) {
                row = new TcPlanProperty();
                row.setPropKey("custom_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12));
                row.setSystemFlag(0);
                row.setDeleted(0);
                row.setCreatedBy(username);
                row.setCreatedTime(now);
            } else {
                row = existing.get(item.getId());
                if (row == null) {
                    throw new ServiceException("自定义属性不存在或已删除");
                }
                if (!keepIds.add(row.getId())) {
                    throw new ServiceException("自定义属性重复提交");
                }
            }
            String name = item.getName() == null ? "" : item.getName().trim();
            if (name.isEmpty()) {
                throw new ServiceException("自定义属性名称不能为空");
            }
            if (name.length() > MAX_PROPERTY_NAME_LENGTH) {
                throw new ServiceException("自定义属性名称不能超过 " + MAX_PROPERTY_NAME_LENGTH + " 个字符");
            }
            if ("测试阶段".equals(name) || "测试计划名称".equals(name)) {
                throw new ServiceException("自定义属性名称不能与系统属性重名");
            }
            if (!names.add(name)) {
                throw new ServiceException("自定义属性名称不能重复：" + name);
            }
            String propType = item.getPropType() == null ? "" : item.getPropType().trim().toUpperCase();
            if (!CUSTOM_TYPES.contains(propType)) {
                throw new ServiceException("自定义属性类型不合法");
            }
            boolean enabled = item.getEnabled() == null || item.getEnabled();
            boolean required = enabled && Boolean.TRUE.equals(item.getRequired());
            String optionsJson = null;
            if ("SELECT".equals(propType)) {
                // 禁用状态下仍保存已有选项，避免仅关闭启用就丢失下拉配置
                optionsJson = JSON.toJSONString(normalizeOptions(item.getOptions(), "自定义属性「" + name + "」", MAX_SELECT_OPTIONS));
            }
            row.setName(name);
            row.setPropType(propType);
            row.setOptionsJson(optionsJson);
            row.setRequired(required ? 1 : 0);
            row.setEnabled(enabled ? 1 : 0);
            row.setSortNo(i + 1);
            row.setUpdatedBy(username);
            row.setUpdatedTime(now);
            if (creating) {
                propertyMapper.insert(row);
            } else {
                propertyMapper.updateById(row);
            }
            if (!creating) {
                keepIds.add(row.getId());
            }
        }
        // 未出现在本次提交中的自定义属性做逻辑删除，历史计划值保留不展示
        for (TcPlanProperty row : existing.values()) {
            if (!keepIds.contains(row.getId())) {
                row.setDeleted(1);
                row.setEnabled(0);
                row.setUpdatedBy(username);
                row.setUpdatedTime(now);
                propertyMapper.updateById(row);
            }
        }
    }

    private List<TestStageOptionDTO> normalizeOptions(List<TestStageOptionDTO> input, String fieldName, int maxSize) {
        if (input == null || input.isEmpty()) {
            throw new ServiceException(fieldName + "选项不能为空");
        }
        if (input.size() > maxSize) {
            throw new ServiceException(fieldName + "选项最多 " + maxSize + " 项");
        }
        List<TestStageOptionDTO> result = new ArrayList<>();
        Set<String> values = new HashSet<>();
        Set<String> labels = new HashSet<>();
        for (TestStageOptionDTO item : input) {
            if (item == null) {
                throw new ServiceException(fieldName + "选项不能为空");
            }
            String value = item.getValue() == null ? "" : item.getValue().trim();
            String label = item.getLabel() == null ? "" : item.getLabel().trim();
            if (value.isEmpty() || label.isEmpty()) {
                throw new ServiceException(fieldName + "选项的编码和名称不能为空");
            }
            if (value.length() > MAX_OPTION_LENGTH || label.length() > MAX_OPTION_LENGTH) {
                throw new ServiceException(fieldName + "选项不能超过 " + MAX_OPTION_LENGTH + " 个字符");
            }
            if (!value.matches("[A-Za-z0-9_\\-]+")) {
                throw new ServiceException(fieldName + "选项编码仅支持字母、数字、下划线和短横线");
            }
            if (!values.add(value)) {
                throw new ServiceException(fieldName + "选项编码不能重复：" + value);
            }
            if (!labels.add(label)) {
                throw new ServiceException(fieldName + "选项名称不能重复：" + label);
            }
            TestStageOptionDTO clean = new TestStageOptionDTO();
            clean.setValue(value);
            clean.setLabel(label);
            result.add(clean);
        }
        return result;
    }

    private List<TestStageOptionDTO> parseOptions(String json) {
        List<TestStageOptionDTO> result = new ArrayList<>();
        if (json == null || json.isBlank()) {
            return result;
        }
        try {
            List<TestStageOptionDTO> parsed = JSON.parseArray(json, TestStageOptionDTO.class);
            if (parsed != null) {
                for (TestStageOptionDTO item : parsed) {
                    if (item != null && item.getValue() != null && !item.getValue().isBlank()
                            && item.getLabel() != null && !item.getLabel().isBlank()) {
                        result.add(item);
                    }
                }
            }
        } catch (Exception ignored) {
            // 历史脏数据按空处理，由调用方回退默认选项
        }
        return result;
    }

    private List<TestStageOptionDTO> parseOptions(Object raw) {
        if (raw instanceof String s) {
            return parseOptions(s);
        }
        if (raw instanceof List<?> list) {
            List<TestStageOptionDTO> result = new ArrayList<>();
            for (Object item : list) {
                if (item instanceof TestStageOptionDTO option) {
                    result.add(option);
                } else if (item instanceof Map<?, ?> map) {
                    TestStageOptionDTO option = new TestStageOptionDTO();
                    option.setValue(map.get("value") == null ? null : String.valueOf(map.get("value")));
                    option.setLabel(map.get("label") == null ? null : String.valueOf(map.get("label")));
                    result.add(option);
                }
            }
            return result;
        }
        return new ArrayList<>();
    }

    private List<TestStageOptionDTO> defaultStageOptions() {
        Map<String, String> defaults = new LinkedHashMap<>();
        defaults.put("UNIT", "单元测试");
        defaults.put("INTEGRATION", "集成测试");
        defaults.put("SYSTEM", "系统测试");
        defaults.put("RELEASE", "验收测试");
        defaults.put("REGRESSION", "回归测试");
        List<TestStageOptionDTO> list = new ArrayList<>();
        for (Map.Entry<String, String> entry : defaults.entrySet()) {
            TestStageOptionDTO option = new TestStageOptionDTO();
            option.setValue(entry.getKey());
            option.setLabel(entry.getValue());
            list.add(option);
        }
        return list;
    }

    private Map<String, Object> toPropertyView(TcPlanProperty row) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", row.getId());
        item.put("name", row.getName());
        item.put("propType", row.getPropType());
        item.put("options", parseOptions(row.getOptionsJson()));
        item.put("required", row.getRequired() != null && row.getRequired() == 1);
        item.put("enabled", row.getEnabled() != null && row.getEnabled() == 1);
        item.put("sortNo", row.getSortNo());
        return item;
    }
}