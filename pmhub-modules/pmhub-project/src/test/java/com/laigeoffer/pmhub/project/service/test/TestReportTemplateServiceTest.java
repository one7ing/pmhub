package com.laigeoffer.pmhub.project.service.test;

import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.project.domain.TcReportTemplate;
import com.laigeoffer.pmhub.project.domain.dto.TestTemplateSaveDTO;
import com.laigeoffer.pmhub.project.mapper.TcReportTemplateMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link TestReportTemplateService} 模板解析、回退与保存校验测试。
 */
@ExtendWith(MockitoExtension.class)
class TestReportTemplateServiceTest {

    @Mock
    private TcReportTemplateMapper templateMapper;
    @Mock
    private TestAccessGuard accessGuard;

    private TestReportTemplateService service;

    @BeforeAll
    static void initMybatisTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        assistant.setCurrentNamespace("com.laigeoffer.pmhub.project.mapper.TcReportTemplateMapper");
        TableInfoHelper.initTableInfo(assistant, TcReportTemplate.class);
    }

    @BeforeEach
    void setUp() {
        service = new TestReportTemplateService(templateMapper, accessGuard);
    }

    @Test
    void parseComponents_blankOrNull_shouldReturnEmptyList() {
        assertTrue(service.parseComponents(null).isEmpty());
        assertTrue(service.parseComponents("   ").isEmpty());
    }

    @Test
    void parseComponents_invalidJson_shouldReturnEmptyList() {
        assertTrue(service.parseComponents("not-json").isEmpty());
    }

    @Test
    void parseComponents_shouldSkipInvalidItemsAndFillDefaultTitle() {
        String json = JSON.toJSONString(List.of(
                "plain-text",
                Map.of("type", "UNKNOWN", "title", "非法"),
                Map.of("type", "OVERVIEW"),
                Map.of("type", "RICH_TEXT", "title", "  ")));
        List<Map<String, Object>> list = service.parseComponents(json);
        assertEquals(2, list.size());
        assertEquals("概览", list.get(0).get("title"));
        assertEquals("自定义内容", list.get(1).get("title"));
        assertEquals("", list.get(1).get("content"));
    }

    @Test
    void detail_missingId_shouldFallbackToDefaultTemplateRow() {
        TcReportTemplate def = template("tpl_default", "默认模板", 1, TestConstants.DEFAULT_COMPONENTS_JSON);
        when(templateMapper.selectById("not-exist")).thenReturn(null);
        when(templateMapper.selectById("tpl_default")).thenReturn(def);

        Map<String, Object> detail = service.detail("not-exist");

        assertEquals("tpl_default", detail.get("id"));
        assertEquals(Boolean.FALSE, detail.get("fallback"));
        assertEquals(6, ((List<?>) detail.get("components")).size());
    }

    @Test
    void detail_whenDefaultRowAlsoMissing_shouldUseBuiltInComponentsAndMarkFallback() {
        when(templateMapper.selectById("tpl_default")).thenReturn(null);

        Map<String, Object> detail = service.detail(null);
        assertEquals("tpl_default", detail.get("id"));
        assertEquals(Boolean.TRUE, detail.get("fallback"));
        assertEquals(6, ((List<?>) detail.get("components")).size());
    }

    @Test
    void detail_deletedTemplate_shouldFallbackToDefault() {
        TcReportTemplate deleted = template("tpl_x", "已删模板", 0, "[]");
        deleted.setDeleted(1);
        when(templateMapper.selectById("tpl_x")).thenReturn(deleted);
        when(templateMapper.selectById("tpl_default")).thenReturn(null);

        Map<String, Object> detail = service.detail("tpl_x");
        assertEquals("tpl_default", detail.get("id"));
        assertEquals(Boolean.TRUE, detail.get("fallback"));
    }

    @Test
    void detail_emptyComponents_shouldUseDefaultComponents() {
        TcReportTemplate row = template("tpl_empty", "空模板", 0, "[]");
        when(templateMapper.selectById("tpl_empty")).thenReturn(row);

        Map<String, Object> detail = service.detail("tpl_empty");
        assertEquals(Boolean.FALSE, detail.get("fallback"));
        assertEquals(6, ((List<?>) detail.get("components")).size());
    }

    @Test
    void save_nonAdmin_shouldThrow() {
        when(accessGuard.isAdmin()).thenReturn(false);
        TestTemplateSaveDTO dto = new TestTemplateSaveDTO();
        dto.setName("模板");
        ServiceException ex = assertThrows(ServiceException.class, () -> service.save(dto));
        assertEquals("只有系统管理员可以维护报告模板", ex.getMessage());
        verify(templateMapper, never()).insert(any());
    }

    @Test
    void save_nullDto_shouldThrow() {
        when(accessGuard.isAdmin()).thenReturn(true);
        ServiceException ex = assertThrows(ServiceException.class, () -> service.save(null));
        assertEquals("模板信息不能为空", ex.getMessage());
    }

    @Test
    void save_blankName_shouldThrow() {
        when(accessGuard.isAdmin()).thenReturn(true);
        TestTemplateSaveDTO dto = new TestTemplateSaveDTO();
        dto.setName("  ");
        dto.setComponents(List.of(Map.of("type", "OVERVIEW")));
        ServiceException ex = assertThrows(ServiceException.class, () -> service.save(dto));
        assertEquals("模板名称不能为空", ex.getMessage());
    }

    @Test
    void save_nameTooLong_shouldThrow() {
        when(accessGuard.isAdmin()).thenReturn(true);
        TestTemplateSaveDTO dto = new TestTemplateSaveDTO();
        dto.setName("a".repeat(121));
        dto.setComponents(List.of(Map.of("type", "OVERVIEW")));
        ServiceException ex = assertThrows(ServiceException.class, () -> service.save(dto));
        assertEquals("模板名称不能超过 120 个字符", ex.getMessage());
    }

    @Test
    void save_emptyComponents_shouldThrow() {
        when(accessGuard.isAdmin()).thenReturn(true);
        TestTemplateSaveDTO dto = new TestTemplateSaveDTO();
        dto.setName("模板");
        dto.setComponents(Collections.emptyList());
        ServiceException ex = assertThrows(ServiceException.class, () -> service.save(dto));
        assertEquals("模板至少需要一个组件", ex.getMessage());
    }

    @Test
    void save_tooManyComponents_shouldThrow() {
        when(accessGuard.isAdmin()).thenReturn(true);
        TestTemplateSaveDTO dto = new TestTemplateSaveDTO();
        dto.setName("模板");
        List<Map<String, Object>> components = new ArrayList<>();
        for (int i = 0; i < TestConstants.MAX_TEMPLATE_COMPONENTS + 1; i++) {
            components.add(Map.of("type", "RICH_TEXT", "title", "段" + i));
        }
        dto.setComponents(components);
        ServiceException ex = assertThrows(ServiceException.class, () -> service.save(dto));
        assertTrue(ex.getMessage().contains("模板组件数量不能超过"));
    }

    @Test
    void save_invalidComponentType_shouldThrow() {
        when(accessGuard.isAdmin()).thenReturn(true);
        TestTemplateSaveDTO dto = new TestTemplateSaveDTO();
        dto.setName("模板");
        dto.setComponents(List.of(Map.of("type", "HACK")));
        ServiceException ex = assertThrows(ServiceException.class, () -> service.save(dto));
        assertTrue(ex.getMessage().startsWith("不支持的模板组件类型"));
    }

    @Test
    void save_duplicateSystemComponent_shouldThrow() {
        when(accessGuard.isAdmin()).thenReturn(true);
        TestTemplateSaveDTO dto = new TestTemplateSaveDTO();
        dto.setName("模板");
        dto.setComponents(List.of(Map.of("type", "OVERVIEW"), Map.of("type", "OVERVIEW")));
        ServiceException ex = assertThrows(ServiceException.class, () -> service.save(dto));
        assertTrue(ex.getMessage().contains("系统组件不能重复添加"));
    }

    @Test
    void save_titleTooLong_shouldThrow() {
        when(accessGuard.isAdmin()).thenReturn(true);
        TestTemplateSaveDTO dto = new TestTemplateSaveDTO();
        dto.setName("模板");
        dto.setComponents(List.of(Map.of("type", "OVERVIEW", "title", "题".repeat(101))));
        ServiceException ex = assertThrows(ServiceException.class, () -> service.save(dto));
        assertEquals("组件标题不能超过 100 个字符", ex.getMessage());
    }

    @Test
    void save_createNewTemplate_shouldInsertNormalizedComponents() {
        when(accessGuard.isAdmin()).thenReturn(true);
        when(accessGuard.currentUsername()).thenReturn("admin");
        TestTemplateSaveDTO dto = new TestTemplateSaveDTO();
        dto.setName("  回归模板  ");
        dto.setComponents(List.of(
                Map.of("type", "OVERVIEW"),
                Map.of("type", "RICH_TEXT", "title", "自定义一", "content", "<p>a</p>"),
                Map.of("type", "RICH_TEXT", "title", "自定义二")));

        service.save(dto);

        ArgumentCaptor<TcReportTemplate> captor = ArgumentCaptor.forClass(TcReportTemplate.class);
        verify(templateMapper).insert(captor.capture());
        TcReportTemplate saved = captor.getValue();
        assertEquals("回归模板", saved.getName());
        assertEquals(0, saved.getIsDefault());
        assertEquals(0, saved.getDeleted());
        assertEquals("admin", saved.getCreatedBy());
        assertNotNull(saved.getUpdatedTime());
        List<Map> stored = JSON.parseArray(saved.getComponentsJson(), Map.class);
        assertEquals(3, stored.size());
        assertEquals("概览", stored.get(0).get("title"));
        assertFalse(stored.get(0).containsKey("content"));
        assertEquals("<p>a</p>", stored.get(1).get("content"));
        assertEquals("", stored.get(2).get("content"));
    }

    @Test
    void save_updateExistingTemplate_shouldUpdateById() {
        when(accessGuard.isAdmin()).thenReturn(true);
        when(accessGuard.currentUsername()).thenReturn("admin");
        TcReportTemplate existing = template("tpl_1", "旧名称", 0, "[]");
        when(templateMapper.selectById("tpl_1")).thenReturn(existing);
        TestTemplateSaveDTO dto = new TestTemplateSaveDTO();
        dto.setId("tpl_1");
        dto.setName("新名称");
        dto.setComponents(List.of(Map.of("type", "DEFECT_LIST")));

        String id = service.save(dto);

        assertEquals("tpl_1", id);
        verify(templateMapper).updateById(existing);
        assertEquals("新名称", existing.getName());
        verify(templateMapper, never()).insert(any());
    }

    @Test
    void copy_shouldGenerateUniqueCopyName() {
        when(accessGuard.isAdmin()).thenReturn(true);
        when(accessGuard.currentUsername()).thenReturn("admin");
        TcReportTemplate source = template("tpl_1", "默认模板 副本", 0, TestConstants.DEFAULT_COMPONENTS_JSON);
        when(templateMapper.selectById("tpl_1")).thenReturn(source);
        when(templateMapper.selectList(any())).thenReturn(List.of(
                template("tpl_2", "默认模板 副本", 0, "[]"),
                template("tpl_3", "默认模板 副本2", 0, "[]")));

        service.copy("tpl_1");

        ArgumentCaptor<TcReportTemplate> captor = ArgumentCaptor.forClass(TcReportTemplate.class);
        verify(templateMapper).insert(captor.capture());
        assertEquals("默认模板 副本3", captor.getValue().getName());
        assertEquals(0, captor.getValue().getIsDefault());
        assertEquals(TestConstants.DEFAULT_COMPONENTS_JSON, captor.getValue().getComponentsJson());
    }

    @Test
    void copy_missingSource_shouldThrow() {
        when(accessGuard.isAdmin()).thenReturn(true);
        when(templateMapper.selectById("missing")).thenReturn(null);
        ServiceException ex = assertThrows(ServiceException.class, () -> service.copy("missing"));
        assertEquals("报告模板不存在或已删除", ex.getMessage());
        verify(templateMapper, never()).insert(any());
    }

    @Test
    void delete_defaultTemplate_shouldThrow() {
        when(accessGuard.isAdmin()).thenReturn(true);
        when(templateMapper.selectById("tpl_default")).thenReturn(template("tpl_default", "默认模板", 1, "[]"));
        ServiceException ex = assertThrows(ServiceException.class, () -> service.delete("tpl_default"));
        assertEquals("内置默认模板不可删除", ex.getMessage());
        verify(templateMapper, never()).updateById(any());
    }

    @Test
    void delete_normalTemplate_shouldSoftDelete() {
        when(accessGuard.isAdmin()).thenReturn(true);
        when(accessGuard.currentUsername()).thenReturn("admin");
        TcReportTemplate row = template("tpl_2", "自定义模板", 0, "[]");
        when(templateMapper.selectById("tpl_2")).thenReturn(row);

        service.delete("tpl_2");

        assertEquals(1, row.getDeleted());
        assertEquals("admin", row.getUpdatedBy());
        verify(templateMapper).updateById(row);
    }

    @Test
    void delete_blankId_shouldThrow() {
        when(accessGuard.isAdmin()).thenReturn(true);
        ServiceException ex = assertThrows(ServiceException.class, () -> service.delete(" "));
        assertEquals("模板 ID 不能为空", ex.getMessage());
    }

    @Test
    void listTemplates_shouldReturnComponentCount() {
        when(templateMapper.selectList(any())).thenReturn(List.of(
                template("tpl_default", "默认模板", 1, TestConstants.DEFAULT_COMPONENTS_JSON)));
        List<Map<String, Object>> list = service.listTemplates();
        assertEquals(1, list.size());
        assertEquals(6, list.get(0).get("componentCount"));
        assertEquals(1, list.get(0).get("isDefault"));
    }

    @Test
    void listTemplates_nullRows_shouldReturnEmptyList() {
        when(templateMapper.selectList(any())).thenReturn(null);
        assertTrue(service.listTemplates().isEmpty());
    }

    private TcReportTemplate template(String id, String name, int isDefault, String componentsJson) {
        TcReportTemplate t = new TcReportTemplate();
        t.setId(id);
        t.setName(name);
        t.setIsDefault(isDefault);
        t.setDeleted(0);
        t.setComponentsJson(componentsJson);
        return t;
    }
}