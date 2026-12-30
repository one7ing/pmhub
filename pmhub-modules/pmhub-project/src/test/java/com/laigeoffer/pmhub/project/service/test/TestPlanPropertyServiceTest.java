package com.laigeoffer.pmhub.project.service.test;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.project.domain.TcPlanProperty;
import com.laigeoffer.pmhub.project.domain.TcPlanPropertyValue;
import com.laigeoffer.pmhub.project.domain.dto.TestPlanPropertyConfigDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestPlanPropertyItemDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestStageOptionDTO;
import com.laigeoffer.pmhub.project.mapper.TcPlanPropertyMapper;
import com.laigeoffer.pmhub.project.mapper.TcPlanPropertyValueMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link TestPlanPropertyService} 计划属性配置、测试阶段与自定义属性值校验测试。
 */
@ExtendWith(MockitoExtension.class)
class TestPlanPropertyServiceTest {

    @Mock
    private TcPlanPropertyMapper propertyMapper;
    @Mock
    private TcPlanPropertyValueMapper valueMapper;
    @Mock
    private TestAccessGuard accessGuard;

    private TestPlanPropertyService service;

    @BeforeAll
    static void initMybatisTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        assistant.setCurrentNamespace("com.laigeoffer.pmhub.project.mapper.TcPlanPropertyMapper");
        TableInfoHelper.initTableInfo(assistant, TcPlanProperty.class);
        TableInfoHelper.initTableInfo(assistant, TcPlanPropertyValue.class);
    }

    @BeforeEach
    void setUp() {
        service = new TestPlanPropertyService(propertyMapper, valueMapper, accessGuard);
    }

    @Test
    void getConfig_withoutStageRow_shouldFallbackToFiveDefaultOptions() {
        when(propertyMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(accessGuard.isAdmin()).thenReturn(false);

        Map<String, Object> config = service.getConfig();

        @SuppressWarnings("unchecked")
        List<TestStageOptionDTO> options = (List<TestStageOptionDTO>) config.get("stageOptions");
        assertEquals(5, options.size());
        assertEquals("UNIT", options.get(0).getValue());
        assertEquals("单元测试", options.get(0).getLabel());
        assertEquals(Boolean.FALSE, config.get("canManage"));
        assertTrue(((List<?>) config.get("properties")).isEmpty());
    }

    @Test
    void saveConfig_whenNotAdmin_shouldThrow() {
        when(accessGuard.isAdmin()).thenReturn(false);
        TestPlanPropertyConfigDTO dto = new TestPlanPropertyConfigDTO();

        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveConfig(dto));
        assertEquals("仅管理员可修改计划属性配置", ex.getMessage());
        verify(propertyMapper, never()).insert(any());
    }

    @Test
    void saveConfig_nullDto_shouldThrow() {
        when(accessGuard.isAdmin()).thenReturn(true);
        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveConfig(null));
        assertEquals("计划属性配置不能为空", ex.getMessage());
    }

    @Test
    void saveConfig_blankStageOptions_shouldThrow() {
        when(accessGuard.isAdmin()).thenReturn(true);
        TestPlanPropertyConfigDTO dto = new TestPlanPropertyConfigDTO();
        dto.setStageOptions(Collections.emptyList());

        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveConfig(dto));
        assertEquals("测试阶段选项不能为空", ex.getMessage());
    }

    @Test
    void saveConfig_duplicateStageCodeOrBadPattern_shouldThrow() {
        when(accessGuard.isAdmin()).thenReturn(true);
        TestPlanPropertyConfigDTO duplicate = new TestPlanPropertyConfigDTO();
        duplicate.setStageOptions(List.of(option("SMOKE", "冒烟测试"), option("SMOKE", "回归测试")));

        ServiceException ex1 = assertThrows(ServiceException.class, () -> service.saveConfig(duplicate));
        assertTrue(ex1.getMessage().contains("编码不能重复"));

        TestPlanPropertyConfigDTO badCode = new TestPlanPropertyConfigDTO();
        badCode.setStageOptions(List.of(option("冒烟", "冒烟测试")));
        ServiceException ex2 = assertThrows(ServiceException.class, () -> service.saveConfig(badCode));
        assertTrue(ex2.getMessage().contains("仅支持字母"));
    }

    @Test
    void saveConfig_customPropertyValidation_shouldRejectUnknownTypeAndDuplicateNames() {
        when(accessGuard.isAdmin()).thenReturn(true);
        when(accessGuard.currentUsername()).thenReturn("admin");
        when(propertyMapper.selectList(any())).thenReturn(Collections.emptyList(), Collections.emptyList());
        TestPlanPropertyConfigDTO dto = new TestPlanPropertyConfigDTO();
        dto.setStageOptions(List.of(option("SYSTEM", "系统测试")));
        TestPlanPropertyItemDTO bad = new TestPlanPropertyItemDTO();
        bad.setName("环境");
        bad.setPropType("DATE");
        dto.setProperties(List.of(bad));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveConfig(dto));
        assertTrue(ex.getMessage().contains("类型不合法"));
    }

    @Test
    void saveConfig_selectPropertyWithoutOptions_shouldReject() {
        when(accessGuard.isAdmin()).thenReturn(true);
        TcPlanProperty stage = stageRow("[]");
        List<TcPlanProperty> rows = new ArrayList<>();
        rows.add(stage);
        when(propertyMapper.selectList(any())).thenReturn(rows, Collections.emptyList());
        TestPlanPropertyConfigDTO dto = new TestPlanPropertyConfigDTO();
        dto.setStageOptions(List.of(option("SYSTEM", "系统测试")));
        TestPlanPropertyItemDTO prop = new TestPlanPropertyItemDTO();
        prop.setName("测试环境");
        prop.setPropType("SELECT");
        prop.setOptions(Collections.emptyList());
        dto.setProperties(List.of(prop));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveConfig(dto));
        assertTrue(ex.getMessage().contains("选项不能为空"));
        verify(propertyMapper, never()).insert(any());
    }

    @Test
    void saveConfig_valid_shouldUpdateStageAndInsertCustomProperty() {
        when(accessGuard.isAdmin()).thenReturn(true);
        when(accessGuard.currentUsername()).thenReturn("admin");
        TcPlanProperty stage = stageRow("[{\"value\":\"UNIT\",\"label\":\"单元测试\"}]");
        List<TcPlanProperty> insertedRows = new ArrayList<>();
        java.util.concurrent.atomic.AtomicInteger selectCalls = new java.util.concurrent.atomic.AtomicInteger();
        when(propertyMapper.selectList(any())).thenAnswer(inv -> {
            int call = selectCalls.incrementAndGet();
            if (call == 1 || call == 3) {
                return List.of(stage);
            }
            if (call == 2) {
                return Collections.emptyList();
            }
            return new ArrayList<>(insertedRows);
        });
        when(propertyMapper.updateById(any(TcPlanProperty.class))).thenReturn(1);
        doAnswer(inv -> {
            TcPlanProperty inserted = inv.getArgument(0);
            inserted.setId("prop_env");
            insertedRows.add(inserted);
            return 1;
        }).when(propertyMapper).insert(any(TcPlanProperty.class));

        TestPlanPropertyConfigDTO dto = new TestPlanPropertyConfigDTO();
        dto.setStageOptions(List.of(option("SMOKE", "冒烟测试"), option("REGRESSION", "回归测试")));
        TestPlanPropertyItemDTO prop = new TestPlanPropertyItemDTO();
        prop.setName("测试环境");
        prop.setPropType("SELECT");
        prop.setOptions(List.of(option("DEV", "开发环境"), option("TEST", "测试环境")));
        prop.setRequired(true);
        dto.setProperties(List.of(prop));

        Map<String, Object> result = service.saveConfig(dto);

        assertTrue(stage.getOptionsJson().contains("SMOKE"));
        assertTrue(stage.getOptionsJson().contains("回归测试"));
        verify(propertyMapper).updateById(stage);
        @SuppressWarnings("unchecked")
        List<TestStageOptionDTO> stageOptions = (List<TestStageOptionDTO>) result.get("stageOptions");
        assertEquals(2, stageOptions.size());
        assertEquals("SMOKE", stageOptions.get(0).getValue());
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> properties = (List<Map<String, Object>>) result.get("properties");
        assertEquals(1, properties.size());
        assertEquals("测试环境", properties.get(0).get("name"));
        assertEquals(Boolean.TRUE, properties.get(0).get("required"));
        @SuppressWarnings("unchecked")
        List<TestStageOptionDTO> propOptions = (List<TestStageOptionDTO>) properties.get(0).get("options");
        assertEquals(2, propOptions.size());
    }

    @Test
    void saveConfig_removedCustomProperty_shouldBeSoftDeleted() {
        when(accessGuard.isAdmin()).thenReturn(true);
        when(accessGuard.currentUsername()).thenReturn("admin");
        TcPlanProperty stage = stageRow("[{\"value\":\"SYSTEM\",\"label\":\"系统测试\"}]");
        TcPlanProperty custom = customProp("prop_old", "旧属性", "TEXT", false, null);
        when(propertyMapper.selectList(any())).thenReturn(List.of(stage, custom));
        when(propertyMapper.updateById(any(TcPlanProperty.class))).thenReturn(1);

        TestPlanPropertyConfigDTO dto = new TestPlanPropertyConfigDTO();
        dto.setStageOptions(List.of(option("SYSTEM", "系统测试")));
        dto.setProperties(Collections.emptyList());

        service.saveConfig(dto);

        assertEquals(1, custom.getDeleted());
        assertEquals(0, custom.getEnabled());
        verify(propertyMapper).updateById(custom);
    }

    @Test
    void resolveStage_blankOrUnknownOrLegacy_shouldFollowConfig() {
        TcPlanProperty stage = stageRow("[{\"value\":\"SMOKE\",\"label\":\"冒烟测试\"},{\"value\":\"FULL\",\"label\":\"全量测试\"}]");
        when(propertyMapper.selectList(any())).thenReturn(List.of(stage));

        assertEquals("SMOKE", service.resolveStage(null, null));
        assertEquals("FULL", service.resolveStage("FULL", null));
        assertEquals("OLD", service.resolveStage("OLD", "OLD"));
        ServiceException ex = assertThrows(ServiceException.class, () -> service.resolveStage("OLD", "SYSTEM"));
        assertEquals("测试阶段不合法", ex.getMessage());
    }

    @Test
    void validateValues_requiredMissing_shouldThrow() {
        when(propertyMapper.selectList(any())).thenReturn(List.of(customProp("p1", "测试环境", "SELECT", true,
                "[{\"value\":\"DEV\",\"label\":\"开发\"}]")));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.validateValues(Collections.emptyMap(), true));
        assertEquals("请填写计划属性「测试环境」", ex.getMessage());
        // 编辑计划时非强制必填，空值直接跳过
        assertTrue(service.validateValues(Collections.emptyMap(), false).isEmpty());
    }

    @Test
    void validateValues_invalidNumberAndSelect_shouldThrow() {
        TcPlanProperty numberProp = customProp("p_num", "预算", "NUMBER", false, null);
        when(propertyMapper.selectList(any())).thenReturn(List.of(numberProp));
        ServiceException ex1 = assertThrows(ServiceException.class,
                () -> service.validateValues(Map.of("p_num", "abc"), true));
        assertEquals("计划属性「预算」需为数字", ex1.getMessage());

        TcPlanProperty selectProp = customProp("p_sel", "环境", "SELECT", false,
                "[{\"value\":\"DEV\",\"label\":\"开发\"}]");
        when(propertyMapper.selectList(any())).thenReturn(List.of(selectProp));
        ServiceException ex2 = assertThrows(ServiceException.class,
                () -> service.validateValues(Map.of("p_sel", "PROD"), true));
        assertEquals("计划属性「环境」的选项不合法", ex2.getMessage());
    }

    @Test
    void validateValues_normal_shouldTrimAndIgnoreUnknownIds() {
        TcPlanProperty textProp = customProp("p_text", "备注", "TEXT", true, null);
        when(propertyMapper.selectList(any())).thenReturn(List.of(textProp));
        Map<String, String> input = new LinkedHashMap<>();
        input.put("p_text", "  预发环境 ");
        input.put("unknown", "ignored");

        Map<String, String> cleaned = service.validateValues(input, true);
        assertEquals(1, cleaned.size());
        assertEquals("预发环境", cleaned.get("p_text"));
        assertFalse(cleaned.containsKey("unknown"));
    }

    @Test
    void validateValues_tooLong_shouldThrow() {
        TcPlanProperty textProp = customProp("p_text", "备注", "TEXT", false, null);
        when(propertyMapper.selectList(any())).thenReturn(List.of(textProp));
        String longValue = "a".repeat(1001);
        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.validateValues(Map.of("p_text", longValue), true));
        assertTrue(ex.getMessage().contains("不能超过 1000 个字符"));
    }

    @Test
    void saveValues_shouldDeleteThenInsertCleanedValues() {
        TcPlanProperty textProp = customProp("p_text", "备注", "TEXT", false, null);
        when(propertyMapper.selectList(any())).thenReturn(List.of(textProp));

        service.saveValues("plan1", Map.of("p_text", " 值 "), true);

        verify(valueMapper).delete(any());
        verify(valueMapper).insert(any(TcPlanPropertyValue.class));
    }

    @Test
    void getValues_shouldMapPropertyIdToValue() {
        TcPlanPropertyValue row = new TcPlanPropertyValue();
        row.setPropertyId("p1");
        row.setValueText("DEV");
        when(valueMapper.selectList(any())).thenReturn(List.of(row));

        Map<String, String> values = service.getValues("plan1");
        assertEquals("DEV", values.get("p1"));
        assertTrue(service.getValues("").isEmpty());
    }

    private TestStageOptionDTO option(String value, String label) {
        TestStageOptionDTO option = new TestStageOptionDTO();
        option.setValue(value);
        option.setLabel(label);
        return option;
    }

    private TcPlanProperty stageRow(String optionsJson) {
        TcPlanProperty row = new TcPlanProperty();
        row.setId("prop_plan_stage");
        row.setPropKey(TestPlanPropertyService.STAGE_PROP_KEY);
        row.setName("测试阶段");
        row.setPropType("SELECT");
        row.setOptionsJson(optionsJson);
        row.setSystemFlag(1);
        row.setRequired(1);
        row.setEnabled(1);
        row.setDeleted(0);
        return row;
    }

    private TcPlanProperty customProp(String id, String name, String type, boolean required, String optionsJson) {
        TcPlanProperty row = new TcPlanProperty();
        row.setId(id);
        row.setPropKey("custom_" + id);
        row.setName(name);
        row.setPropType(type);
        row.setOptionsJson(optionsJson);
        row.setSystemFlag(0);
        row.setRequired(required ? 1 : 0);
        row.setEnabled(1);
        row.setDeleted(0);
        row.setSortNo(1);
        return row;
    }
}