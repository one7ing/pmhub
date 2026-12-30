package com.laigeoffer.pmhub.project.service.test;

import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.project.domain.TcCaseProperty;
import com.laigeoffer.pmhub.project.domain.TcCasePropertyConfig;
import com.laigeoffer.pmhub.project.domain.TcLibrary;
import com.laigeoffer.pmhub.project.domain.dto.TestPropertyConfigSaveDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestPropertySaveDTO;
import com.laigeoffer.pmhub.project.mapper.TcCasePropertyConfigMapper;
import com.laigeoffer.pmhub.project.mapper.TcCasePropertyMapper;
import com.laigeoffer.pmhub.project.mapper.TcLibraryMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 用例属性与属性配置（原 ONES 配置中心收编到用例库设置）。
 *
 * @author pmhub
 */
@Service
@RequiredArgsConstructor
public class TestCasePropertyService {

    private static final List<String> CUSTOM_TYPES = List.of(
            "TEXT", "LONGTEXT", "RICHTEXT", "USER", "SELECT", "MULTI_SELECT", "DATETIME", "NUMBER");
    private static final List<String> OPTION_TYPES = List.of("SELECT", "MULTI_SELECT");

    private final TcCasePropertyMapper propertyMapper;
    private final TcCasePropertyConfigMapper configMapper;
    private final TcLibraryMapper libraryMapper;
    private final TestAccessGuard accessGuard;

    /**
     * 全部未删除属性，带解析后的选项与引用它的配置名称。
     */
    public List<TcCaseProperty> listProperties() {
        List<TcCaseProperty> properties = propertyMapper.selectList(new LambdaQueryWrapper<TcCaseProperty>()
                .eq(TcCaseProperty::getDeleted, 0)
                .orderByAsc(TcCaseProperty::getSortNo));
        if (properties == null) {
            return Collections.emptyList();
        }
        List<TcCasePropertyConfig> configs = listConfigEntities();
        for (TcCaseProperty property : properties) {
            property.setOptions(parseOptions(property.getOptionsJson()));
            List<String> names = new ArrayList<>();
            for (TcCasePropertyConfig config : configs) {
                if (parseIdList(config.getPropertyIdsJson()).contains(property.getId())) {
                    names.add(config.getName());
                }
            }
            property.setUsedConfigNames(names);
        }
        return properties;
    }

    /**
     * 保存属性：系统属性只允许改展示名、选项、必填与启用；自定义属性可新建。
     */
    @Transactional(rollbackFor = Exception.class)
    public String saveProperty(TestPropertySaveDTO dto) {
        if (dto == null) {
            throw new ServiceException("属性信息不能为空");
        }
        String name = trim(dto.getName());
        if (name.isEmpty()) {
            throw new ServiceException("属性名称不能为空");
        }
        if (name.length() > 64) {
            throw new ServiceException("属性名称不能超过 64 个字符");
        }
        TcCaseProperty property;
        boolean creating = dto.getId() == null || dto.getId().isBlank();
        if (creating) {
            assertAdmin();
            property = new TcCaseProperty();
            property.setPropKey("c_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12));
            property.setSystemFlag(0);
            property.setDeleted(0);
            property.setEnabled(1);
            property.setSortNo(dto.getSortNo() == null ? 100 : dto.getSortNo());
            property.setCreatedBy(accessGuard.currentUsername());
            property.setCreatedTime(new Date());
        } else {
            property = requireProperty(dto.getId());
            if (property.getSystemFlag() != null && property.getSystemFlag() == 1) {
                assertAdmin();
            } else {
                assertAdmin();
            }
        }
        String propType = dto.getPropType() == null ? null : dto.getPropType().trim().toUpperCase();
        if (creating) {
            if (propType == null || !CUSTOM_TYPES.contains(propType)) {
                throw new ServiceException("属性类型不合法");
            }
            property.setPropType(propType);
        } else if (property.getSystemFlag() == null || property.getSystemFlag() == 0) {
            if (propType != null && !CUSTOM_TYPES.contains(propType)) {
                throw new ServiceException("属性类型不合法");
            }
            if (propType != null) {
                property.setPropType(propType);
            }
        }
        String effectiveType = property.getPropType();
        if (OPTION_TYPES.contains(effectiveType)) {
            List<Map<String, Object>> options = normalizeOptions(dto.getOptions());
            if (options.isEmpty()) {
                throw new ServiceException("单选/多选菜单属性至少需要一个选项");
            }
            property.setOptionsJson(JSON.toJSONString(options));
        } else if (dto.getOptions() != null && !dto.getOptions().isEmpty()) {
            property.setOptionsJson(JSON.toJSONString(normalizeOptions(dto.getOptions())));
        }
        property.setName(name);
        property.setRequired(dto.getRequired() == null ? property.getRequired() : (dto.getRequired() == 1 ? 1 : 0));
        if (dto.getRequired() == null && property.getRequired() == null) {
            property.setRequired(0);
        }
        if (dto.getSortNo() != null) {
            property.setSortNo(dto.getSortNo());
        }
        if (dto.getEnabled() != null) {
            property.setEnabled(dto.getEnabled() == 1 ? 1 : 0);
        }
        property.setUpdatedBy(accessGuard.currentUsername());
        property.setUpdatedTime(new Date());
        if (creating) {
            propertyMapper.insert(property);
        } else {
            propertyMapper.updateById(property);
        }
        return property.getId();
    }

    /**
     * 删除自定义属性，并从属性配置中一并移除引用。
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteProperty(String id) {
        assertAdmin();
        TcCaseProperty property = requireProperty(id);
        if (property.getSystemFlag() != null && property.getSystemFlag() == 1) {
            throw new ServiceException("系统属性不可删除，只能停用或修改选项");
        }
        property.setDeleted(1);
        property.setUpdatedBy(accessGuard.currentUsername());
        property.setUpdatedTime(new Date());
        propertyMapper.updateById(property);

        for (TcCasePropertyConfig config : listConfigEntities()) {
            List<String> ids = parseIdList(config.getPropertyIdsJson());
            if (ids.remove(property.getId())) {
                config.setPropertyIdsJson(JSON.toJSONString(ids));
                config.setUpdatedBy(accessGuard.currentUsername());
                config.setUpdatedTime(new Date());
                configMapper.updateById(config);
            }
        }
    }

    /**
     * 属性配置列表：带属性数量与被哪些用例库使用。
     */
    public List<Map<String, Object>> listConfigs() {
        List<TcCasePropertyConfig> configs = listConfigEntities();
        List<TcLibrary> libraries = libraryMapper.selectList(new LambdaQueryWrapper<TcLibrary>()
                .eq(TcLibrary::getDeleted, 0));
        List<Map<String, Object>> list = new ArrayList<>();
        for (TcCasePropertyConfig config : configs) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", config.getId());
            row.put("name", config.getName());
            row.put("propertyCount", parseIdList(config.getPropertyIdsJson()).size());
            row.put("propertyIds", parseIdList(config.getPropertyIdsJson()));
            row.put("systemFlag", config.getSystemFlag());
            row.put("updatedTime", config.getUpdatedTime());
            List<String> used = new ArrayList<>();
            if (libraries != null) {
                for (TcLibrary library : libraries) {
                    if (config.getId().equals(library.getPropertyConfigId())) {
                        used.add(library.getName());
                    }
                }
            }
            row.put("usedLibraries", used);
            list.add(row);
        }
        return list;
    }

    /**
     * 属性配置详情：配置本身 + 包含的属性（按配置内顺序）。
     */
    public Map<String, Object> configDetail(String id) {
        TcCasePropertyConfig config = requireConfig(id);
        List<String> ids = parseIdList(config.getPropertyIdsJson());
        List<TcCaseProperty> all = listProperties();
        Map<String, TcCaseProperty> map = new LinkedHashMap<>();
        for (TcCaseProperty property : all) {
            map.put(property.getId(), property);
        }
        List<TcCaseProperty> selected = new ArrayList<>();
        for (String propertyId : ids) {
            TcCaseProperty property = map.get(propertyId);
            if (property != null) {
                selected.add(property);
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", config.getId());
        result.put("name", config.getName());
        result.put("systemFlag", config.getSystemFlag());
        result.put("propertyIds", ids);
        result.put("properties", selected);
        return result;
    }

    /**
     * 保存属性配置（新建或修改）。
     */
    @Transactional(rollbackFor = Exception.class)
    public String saveConfig(TestPropertyConfigSaveDTO dto) {
        assertAdmin();
        if (dto == null) {
            throw new ServiceException("属性配置不能为空");
        }
        String name = trim(dto.getName());
        if (name.isEmpty()) {
            throw new ServiceException("配置名称不能为空");
        }
        if (name.length() > 64) {
            throw new ServiceException("配置名称不能超过 64 个字符");
        }
        List<String> propertyIds = dto.getPropertyIds();
        if (propertyIds == null || propertyIds.isEmpty()) {
            throw new ServiceException("请至少选择一个属性");
        }
        Set<String> validIds = new LinkedHashSet<>();
        for (TcCaseProperty property : listProperties()) {
            validIds.add(property.getId());
        }
        List<String> cleaned = new ArrayList<>();
        for (String id : propertyIds) {
            if (id != null && !id.isBlank()) {
                if (!validIds.contains(id)) {
                    throw new ServiceException("所选属性不存在或已删除");
                }
                if (!cleaned.contains(id)) {
                    cleaned.add(id);
                }
            }
        }
        if (cleaned.isEmpty()) {
            throw new ServiceException("请至少选择一个属性");
        }
        boolean creating = dto.getId() == null || dto.getId().isBlank();
        TcCasePropertyConfig config;
        if (creating) {
            config = new TcCasePropertyConfig();
            config.setSystemFlag(0);
            config.setDeleted(0);
            config.setCreatedBy(accessGuard.currentUsername());
            config.setCreatedTime(new Date());
        } else {
            config = requireConfig(dto.getId());
        }
        ensureConfigNameUnique(name, config.getId());
        config.setName(name);
        config.setPropertyIdsJson(JSON.toJSONString(cleaned));
        config.setUpdatedBy(accessGuard.currentUsername());
        config.setUpdatedTime(new Date());
        if (creating) {
            configMapper.insert(config);
        } else {
            configMapper.updateById(config);
        }
        return config.getId();
    }

    /**
     * 复制属性配置。
     */
    @Transactional(rollbackFor = Exception.class)
    public String copyConfig(String id) {
        assertAdmin();
        TcCasePropertyConfig source = requireConfig(id);
        TcCasePropertyConfig copy = new TcCasePropertyConfig();
        copy.setName(generateCopyName(source.getName()));
        copy.setPropertyIdsJson(source.getPropertyIdsJson());
        copy.setSystemFlag(0);
        copy.setDeleted(0);
        copy.setCreatedBy(accessGuard.currentUsername());
        copy.setCreatedTime(new Date());
        copy.setUpdatedBy(accessGuard.currentUsername());
        copy.setUpdatedTime(new Date());
        configMapper.insert(copy);
        return copy.getId();
    }

    /**
     * 删除属性配置：内置配置或正被用例库使用的配置不可删。
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteConfig(String id) {
        assertAdmin();
        TcCasePropertyConfig config = requireConfig(id);
        if (config.getSystemFlag() != null && config.getSystemFlag() == 1) {
            throw new ServiceException("内置默认配置不可删除");
        }
        Long used = libraryMapper.selectCount(new LambdaQueryWrapper<TcLibrary>()
                .eq(TcLibrary::getPropertyConfigId, id)
                .eq(TcLibrary::getDeleted, 0));
        if (used != null && used > 0) {
            throw new ServiceException("该属性配置正被用例库使用，无法删除");
        }
        config.setDeleted(1);
        config.setUpdatedBy(accessGuard.currentUsername());
        config.setUpdatedTime(new Date());
        configMapper.updateById(config);
    }

    /**
     * 取某配置包含的属性（供用例库详情和属性必填校验使用）。
     */
    public List<TcCaseProperty> propertiesOfConfig(String configId) {
        String effectiveId = configId == null || configId.isBlank()
                ? TestConstants.DEFAULT_PROPERTY_CONFIG_ID : configId;
        TcCasePropertyConfig config = configMapper.selectById(effectiveId);
        if (config == null || config.getDeleted() != null && config.getDeleted() == 1) {
            config = configMapper.selectById(TestConstants.DEFAULT_PROPERTY_CONFIG_ID);
        }
        if (config == null) {
            return listProperties();
        }
        Set<String> allowed = new LinkedHashSet<>(parseIdList(config.getPropertyIdsJson()));
        List<TcCaseProperty> result = new ArrayList<>();
        for (TcCaseProperty property : listProperties()) {
            if (allowed.isEmpty() || allowed.contains(property.getId())) {
                result.add(property);
            }
        }
        return result;
    }

    public TcCaseProperty requireProperty(String id) {
        if (id == null || id.isBlank()) {
            throw new ServiceException("属性 ID 不能为空");
        }
        TcCaseProperty property = propertyMapper.selectById(id);
        if (property == null || property.getDeleted() != null && property.getDeleted() == 1) {
            throw new ServiceException("属性不存在或已删除");
        }
        return property;
    }

    public TcCasePropertyConfig requireConfig(String id) {
        if (id == null || id.isBlank()) {
            throw new ServiceException("属性配置 ID 不能为空");
        }
        TcCasePropertyConfig config = configMapper.selectById(id);
        if (config == null || config.getDeleted() != null && config.getDeleted() == 1) {
            throw new ServiceException("属性配置不存在或已删除");
        }
        return config;
    }

    private List<TcCasePropertyConfig> listConfigEntities() {
        List<TcCasePropertyConfig> list = configMapper.selectList(new LambdaQueryWrapper<TcCasePropertyConfig>()
                .eq(TcCasePropertyConfig::getDeleted, 0)
                .orderByDesc(TcCasePropertyConfig::getSystemFlag)
                .orderByAsc(TcCasePropertyConfig::getCreatedTime));
        return list == null ? Collections.emptyList() : list;
    }

    private void ensureConfigNameUnique(String name, String excludeId) {
        for (TcCasePropertyConfig config : listConfigEntities()) {
            if (config.getName().equals(name) && (excludeId == null || !config.getId().equals(excludeId))) {
                throw new ServiceException("已存在同名属性配置：" + name);
            }
        }
    }

    private String generateCopyName(String base) {
        String baseName = base == null ? "配置" : base.replaceAll("\\s*副本(\\d*)$", "");
        for (int i = 1; i < 100; i++) {
            String candidate = baseName + " 副本" + (i == 1 ? "" : String.valueOf(i));
            boolean exists = false;
            for (TcCasePropertyConfig config : listConfigEntities()) {
                if (config.getName().equals(candidate)) {
                    exists = true;
                    break;
                }
            }
            if (!exists) {
                return candidate;
            }
        }
        return baseName + " 副本" + System.currentTimeMillis();
    }

    private List<Map<String, Object>> normalizeOptions(List<Map<String, Object>> options) {
        List<Map<String, Object>> result = new ArrayList<>();
        if (options == null) {
            return result;
        }
        Set<String> used = new LinkedHashSet<>();
        for (Map<String, Object> option : options) {
            if (option == null) {
                continue;
            }
            String value = trim(option.get("value") == null ? null : String.valueOf(option.get("value")));
            String label = trim(option.get("label") == null ? null : String.valueOf(option.get("label")));
            if (value.isEmpty()) {
                if (label.isEmpty()) {
                    continue;
                }
                value = label;
            }
            if (label.isEmpty()) {
                label = value;
            }
            if (value.length() > 64 || label.length() > 64) {
                throw new ServiceException("选项值和名称不能超过 64 个字符");
            }
            if (!used.add(value)) {
                throw new ServiceException("选项值重复：" + value);
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("value", value);
            item.put("label", label);
            result.add(item);
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    public List<Object> parseOptions(String optionsJson) {
        if (optionsJson == null || optionsJson.isBlank()) {
            return new ArrayList<>();
        }
        try {
            List<Object> list = JSON.parseArray(optionsJson, Object.class);
            return list == null ? new ArrayList<>() : list;
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    public List<String> parseIdList(String idsJson) {
        if (idsJson == null || idsJson.isBlank()) {
            return new ArrayList<>();
        }
        try {
            List<String> list = JSON.parseArray(idsJson, String.class);
            return list == null ? new ArrayList<>() : new ArrayList<>(list);
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private void assertAdmin() {
        if (!accessGuard.isAdmin()) {
            throw new ServiceException("只有系统管理员可以维护用例属性与属性配置");
        }
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }
}