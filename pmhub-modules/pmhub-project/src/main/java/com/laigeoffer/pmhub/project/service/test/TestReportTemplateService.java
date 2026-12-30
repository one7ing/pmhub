package com.laigeoffer.pmhub.project.service.test;

import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.project.domain.TcReportTemplate;
import com.laigeoffer.pmhub.project.domain.dto.TestTemplateSaveDTO;
import com.laigeoffer.pmhub.project.mapper.TcReportTemplateMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 测试报告模板：系统 5 个组件 + 富文本模板，组件类型合法、系统组件不重复、总数不超过 20。
 *
 * @author pmhub
 */
@Service
@RequiredArgsConstructor
public class TestReportTemplateService {

    private static final Map<String, String> DEFAULT_TITLES = Map.of(
            TestConstants.COMPONENT_OVERVIEW, "概览",
            TestConstants.COMPONENT_CASE_RESULT_DIST, "测试用例结果分布",
            TestConstants.COMPONENT_CASE_MODULE_DIST, "测试用例所属模块分布",
            TestConstants.COMPONENT_DEFECT_PRIORITY_DIST, "缺陷优先级分布",
            TestConstants.COMPONENT_DEFECT_LIST, "关联缺陷列表",
            TestConstants.COMPONENT_RICH_TEXT, "自定义内容");

    private final TcReportTemplateMapper templateMapper;
    private final TestAccessGuard accessGuard;

    /**
     * 模板列表。
     */
    public List<Map<String, Object>> listTemplates() {
        List<TcReportTemplate> rows = templateMapper.selectList(new LambdaQueryWrapper<TcReportTemplate>()
                .eq(TcReportTemplate::getDeleted, 0)
                .orderByDesc(TcReportTemplate::getIsDefault)
                .orderByAsc(TcReportTemplate::getCreatedTime));
        List<Map<String, Object>> list = new ArrayList<>();
        if (rows != null) {
            for (TcReportTemplate row : rows) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", row.getId());
                item.put("name", row.getName());
                item.put("isDefault", row.getIsDefault());
                item.put("componentCount", parseComponents(row.getComponentsJson()).size());
                item.put("updatedTime", row.getUpdatedTime());
                list.add(item);
            }
        }
        return list;
    }

    /**
     * 模板详情：找不到、已删除或为空时回退内置默认模板渲染。
     */
    public Map<String, Object> detail(String id) {
        TcReportTemplate row = null;
        if (id != null && !id.isBlank()) {
            row = templateMapper.selectById(id);
            if (row != null && row.getDeleted() != null && row.getDeleted() == 1) {
                row = null;
            }
        }
        if (row == null) {
            row = templateMapper.selectById(TestConstants.DEFAULT_TEMPLATE_ID);
            if (row != null && row.getDeleted() != null && row.getDeleted() == 1) {
                row = null;
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        if (row == null) {
            result.put("id", TestConstants.DEFAULT_TEMPLATE_ID);
            result.put("name", "默认模板");
            result.put("isDefault", 1);
            result.put("components", parseComponents(TestConstants.DEFAULT_COMPONENTS_JSON));
            result.put("fallback", true);
            return result;
        }
        List<Map<String, Object>> components = parseComponents(row.getComponentsJson());
        if (components.isEmpty()) {
            components = parseComponents(TestConstants.DEFAULT_COMPONENTS_JSON);
        }
        result.put("id", row.getId());
        result.put("name", row.getName());
        result.put("isDefault", row.getIsDefault());
        result.put("components", components);
        result.put("fallback", false);
        return result;
    }

    /**
     * 解析模板组件（过滤非法项并补齐标题）。
     */
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> parseComponents(String json) {
        if (json == null || json.isBlank()) {
            return new ArrayList<>();
        }
        List<Map<String, Object>> result = new ArrayList<>();
        try {
            List<Object> raw = JSON.parseArray(json, Object.class);
            if (raw == null) {
                return result;
            }
            for (Object item : raw) {
                if (!(item instanceof Map)) {
                    continue;
                }
                Map<String, Object> component = new LinkedHashMap<>((Map<String, Object>) item);
                String type = component.get("type") == null ? "" : String.valueOf(component.get("type"));
                if (!TestConstants.TEMPLATE_COMPONENT_TYPES.contains(type)) {
                    continue;
                }
                String title = component.get("title") == null ? "" : String.valueOf(component.get("title")).trim();
                if (title.isEmpty()) {
                    title = DEFAULT_TITLES.getOrDefault(type, "组件");
                }
                component.put("title", title);
                if (TestConstants.COMPONENT_RICH_TEXT.equals(type)) {
                    component.put("content", component.get("content") == null ? "" : String.valueOf(component.get("content")));
                }
                result.add(component);
            }
        } catch (Exception e) {
            return new ArrayList<>();
        }
        return result;
    }

    /**
     * 新建 / 修改模板（仅管理员）。
     */
    @Transactional(rollbackFor = Exception.class)
    public String save(TestTemplateSaveDTO dto) {
        assertAdmin();
        if (dto == null) {
            throw new ServiceException("模板信息不能为空");
        }
        String name = dto.getName() == null ? "" : dto.getName().trim();
        if (name.isEmpty()) {
            throw new ServiceException("模板名称不能为空");
        }
        if (name.length() > 120) {
            throw new ServiceException("模板名称不能超过 120 个字符");
        }
        List<Map<String, Object>> components = normalizeComponents(dto.getComponents());
        boolean creating = dto.getId() == null || dto.getId().isBlank();
        TcReportTemplate template;
        if (creating) {
            template = new TcReportTemplate();
            template.setIsDefault(0);
            template.setDeleted(0);
            template.setCreatedBy(accessGuard.currentUsername());
            template.setCreatedTime(new Date());
        } else {
            template = requireTemplate(dto.getId());
        }
        template.setName(name);
        template.setComponentsJson(JSON.toJSONString(components));
        template.setUpdatedBy(accessGuard.currentUsername());
        template.setUpdatedTime(new Date());
        if (creating) {
            templateMapper.insert(template);
        } else {
            templateMapper.updateById(template);
        }
        return template.getId();
    }

    /**
     * 复制模板（仅管理员）。
     */
    @Transactional(rollbackFor = Exception.class)
    public String copy(String id) {
        assertAdmin();
        TcReportTemplate source = requireTemplate(id);
        TcReportTemplate copy = new TcReportTemplate();
        copy.setName(generateCopyName(source.getName()));
        copy.setComponentsJson(source.getComponentsJson());
        copy.setIsDefault(0);
        copy.setDeleted(0);
        copy.setCreatedBy(accessGuard.currentUsername());
        copy.setCreatedTime(new Date());
        copy.setUpdatedBy(accessGuard.currentUsername());
        copy.setUpdatedTime(new Date());
        templateMapper.insert(copy);
        return copy.getId();
    }

    /**
     * 删除模板：内置默认模板不可删；被报告引用的模板允许删除（报告详情回退默认模板）。
     */
    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        assertAdmin();
        TcReportTemplate template = requireTemplate(id);
        if (template.getIsDefault() != null && template.getIsDefault() == 1) {
            throw new ServiceException("内置默认模板不可删除");
        }
        template.setDeleted(1);
        template.setUpdatedBy(accessGuard.currentUsername());
        template.setUpdatedTime(new Date());
        templateMapper.updateById(template);
    }

    private List<Map<String, Object>> normalizeComponents(List<Map<String, Object>> components) {
        if (components == null || components.isEmpty()) {
            throw new ServiceException("模板至少需要一个组件");
        }
        if (components.size() > TestConstants.MAX_TEMPLATE_COMPONENTS) {
            throw new ServiceException("模板组件数量不能超过 " + TestConstants.MAX_TEMPLATE_COMPONENTS + " 个");
        }
        List<Map<String, Object>> result = new ArrayList<>();
        Set<String> usedSystemTypes = new HashSet<>();
        for (Map<String, Object> component : components) {
            if (component == null) {
                continue;
            }
            String type = component.get("type") == null ? "" : String.valueOf(component.get("type")).trim();
            if (!TestConstants.TEMPLATE_COMPONENT_TYPES.contains(type)) {
                throw new ServiceException("不支持的模板组件类型：" + type);
            }
            boolean isRichText = TestConstants.COMPONENT_RICH_TEXT.equals(type);
            if (!isRichText && !usedSystemTypes.add(type)) {
                throw new ServiceException("系统组件不能重复添加：" + DEFAULT_TITLES.get(type));
            }
            String title = component.get("title") == null ? "" : String.valueOf(component.get("title")).trim();
            if (title.isEmpty()) {
                title = DEFAULT_TITLES.getOrDefault(type, "组件");
            }
            if (title.length() > 100) {
                throw new ServiceException("组件标题不能超过 100 个字符");
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("type", type);
            item.put("title", title);
            if (isRichText) {
                String content = component.get("content") == null ? "" : String.valueOf(component.get("content"));
                if (content.length() > 20000) {
                    throw new ServiceException("富文本内容不能超过 20000 个字符");
                }
                item.put("content", content);
            }
            result.add(item);
        }
        if (result.isEmpty()) {
            throw new ServiceException("模板至少需要一个组件");
        }
        return result;
    }

    private TcReportTemplate requireTemplate(String id) {
        if (id == null || id.isBlank()) {
            throw new ServiceException("模板 ID 不能为空");
        }
        TcReportTemplate template = templateMapper.selectById(id);
        if (template == null || template.getDeleted() != null && template.getDeleted() == 1) {
            throw new ServiceException("报告模板不存在或已删除");
        }
        return template;
    }

    private String generateCopyName(String base) {
        String baseName = base == null ? "模板" : base.replaceAll("\\s*副本(\\d*)$", "");
        List<TcReportTemplate> rows = templateMapper.selectList(new LambdaQueryWrapper<TcReportTemplate>()
                .eq(TcReportTemplate::getDeleted, 0));
        Set<String> names = new HashSet<>();
        if (rows != null) {
            for (TcReportTemplate row : rows) {
                names.add(row.getName());
            }
        }
        for (int i = 1; i < 100; i++) {
            String candidate = baseName + " 副本" + (i == 1 ? "" : String.valueOf(i));
            if (!names.contains(candidate)) {
                return candidate;
            }
        }
        return baseName + " 副本" + System.currentTimeMillis();
    }

    private void assertAdmin() {
        if (!accessGuard.isAdmin()) {
            throw new ServiceException("只有系统管理员可以维护报告模板");
        }
    }
}