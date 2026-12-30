package com.laigeoffer.pmhub.workflow.apply.support;

import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.FormFieldDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.FormOptionDTO;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 动态表单校验器测试。
 */
class FormSchemaValidatorTest {

    private final FormSchemaValidator validator = new FormSchemaValidator();

    private FormFieldDTO field(String key, String type) {
        FormFieldDTO f = new FormFieldDTO();
        f.setKey(key);
        f.setLabel("字段");
        f.setType(type);
        return f;
    }

    @Test
    void validSchemaWithSelectAndOptionsPasses() {
        FormFieldDTO select = field("category", "select");
        select.setOptions(Arrays.asList(new FormOptionDTO("研发", "RD"), new FormOptionDTO("市场", "MK")));
        select.setRequired(true);
        FormFieldDTO text = field("remark", "textarea");
        text.setMaxLength(500);

        List<FormFieldDTO> result = validator.validateAndNormalize(Arrays.asList(select, text));

        assertEquals(2, result.size());
        assertEquals("category", result.get(0).getKey());
        assertTrue(result.get(0).getRequired());
        assertEquals(2, result.get(0).getOptions().size());
        assertEquals(500, result.get(1).getMaxLength());
    }

    @Test
    void boundaryFieldKey32And50FieldsPass() {
        List<FormFieldDTO> fields = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            // 第 1 个字段使用 32 位 key，其余使用普通 key
            String key = i == 0 ? "a" + "1234567890123456789012345678901" : "field" + i;
            fields.add(field(key, "input"));
        }
        assertEquals(32, fields.get(0).getKey().length());
        List<FormFieldDTO> result = validator.validateAndNormalize(fields);
        assertEquals(50, result.size());
    }

    @Test
    void emptySchemaRejected() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> validator.validateAndNormalize(Collections.emptyList()));
        assertTrue(ex.getMessage().contains("1~50"));
    }

    @Test
    void duplicateKeyRejected() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> validator.validateAndNormalize(Arrays.asList(field("name", "input"), field("name", "input"))));
        assertTrue(ex.getMessage().contains("重复"));
    }

    @Test
    void invalidFieldTypeRejected() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> validator.validateAndNormalize(Collections.singletonList(field("name", "richText"))));
        assertTrue(ex.getMessage().contains("不支持"));
    }

    @Test
    void selectWithoutOptionsRejected() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> validator.validateAndNormalize(Collections.singletonList(field("category", "select"))));
        assertTrue(ex.getMessage().contains("至少需要一个选项"));
    }

    @Test
    void duplicateOptionValueRejected() {
        FormFieldDTO select = field("category", "select");
        select.setOptions(Arrays.asList(new FormOptionDTO("A", "1"), new FormOptionDTO("B", "1")));
        ServiceException ex = assertThrows(ServiceException.class,
                () -> validator.validateAndNormalize(Collections.singletonList(select)));
        assertTrue(ex.getMessage().contains("选项值重复"));
    }

    @Test
    void projectOptionSourceAllowsEmptyOptions() {
        FormFieldDTO project = field("projectId", "select");
        project.setOptionSource("PROJECT");
        List<FormFieldDTO> result = validator.validateAndNormalize(Collections.singletonList(project));
        assertEquals("PROJECT", result.get(0).getOptionSource());
        assertTrue(result.get(0).getOptions().isEmpty());
    }

    @Test
    void deptOptionSourceAllowsEmptyOptions() {
        FormFieldDTO dept = field("collegeId", "select");
        dept.setOptionSource("DEPT");
        List<FormFieldDTO> result = validator.validateAndNormalize(Collections.singletonList(dept));
        assertEquals("DEPT", result.get(0).getOptionSource());
        assertTrue(result.get(0).getOptions().isEmpty());
    }

    @Test
    void deptOptionSourceRejectsStaticOptions() {
        FormFieldDTO dept = field("collegeId", "select");
        dept.setOptionSource("DEPT");
        dept.setOptions(Collections.singletonList(new FormOptionDTO("101", "综合管理部")));
        ServiceException ex = assertThrows(ServiceException.class,
                () -> validator.validateAndNormalize(Collections.singletonList(dept)));
        assertTrue(ex.getMessage().contains("不能配置静态选项"));
    }

    @Test
    void maxLengthOnNonTextRejected() {
        FormFieldDTO number = field("amount", "number");
        number.setMaxLength(10);
        ServiceException ex = assertThrows(ServiceException.class,
                () -> validator.validateAndNormalize(Collections.singletonList(number)));
        assertTrue(ex.getMessage().contains("最大长度"));
    }

    @Test
    void budgetPostConfigValidWhenFieldsExist() {
        FormFieldDTO project = field("projectId", "select");
        project.setOptionSource("PROJECT");
        FormFieldDTO amount = field("amount", "number");
        Map<String, Object> config = new HashMap<>();
        config.put("projectField", "projectId");
        config.put("amountField", "amount");
        config.put("budgetMode", "ADD");

        Map<String, Object> result = validator.validatePostAction("BUDGET_APPLY", "UPDATE_PROJECT_BUDGET", config,
                Arrays.asList(project, amount));
        assertEquals("projectId", result.get("projectField"));
        assertEquals("amount", result.get("amountField"));
        assertEquals("ADD", result.get("budgetMode"));
    }

    @Test
    void budgetPostConfigWithMissingFieldRejected() {
        FormFieldDTO project = field("projectId", "select");
        project.setOptionSource("PROJECT");
        Map<String, Object> config = new HashMap<>();
        config.put("projectField", "projectId");
        config.put("amountField", "amount");
        ServiceException ex = assertThrows(ServiceException.class,
                () -> validator.validatePostAction("BUDGET_APPLY", "UPDATE_PROJECT_BUDGET", config,
                        Collections.singletonList(project)));
        assertTrue(ex.getMessage().contains("amountField"));
    }

    @Test
    void budgetModeCoverRejected() {
        FormFieldDTO project = field("projectId", "select");
        project.setOptionSource("PROJECT");
        FormFieldDTO amount = field("amount", "number");
        Map<String, Object> config = new HashMap<>();
        config.put("projectField", "projectId");
        config.put("amountField", "amount");
        config.put("budgetMode", "COVER");
        ServiceException ex = assertThrows(ServiceException.class,
                () -> validator.validatePostAction("BUDGET_APPLY", "UPDATE_PROJECT_BUDGET", config,
                        Arrays.asList(project, amount)));
        assertTrue(ex.getMessage().contains("ADD"));
    }

    @Test
    void createProjectOnlyForBuiltInProjectType() {
        assertNull(validator.validatePostAction("PROJECT_APPLY", "CREATE_PROJECT", null,
                Collections.singletonList(field("name", "input"))));
        ServiceException ex = assertThrows(ServiceException.class,
                () -> validator.validatePostAction("CUSTOM", "CREATE_PROJECT", null,
                        Collections.singletonList(field("name", "input"))));
        assertTrue(ex.getMessage().contains("项目申报"));
    }

    @Test
    void noneActionDropsConfig() {
        Map<String, Object> config = new HashMap<>();
        config.put("foo", "bar");
        assertNull(validator.validatePostAction("CUSTOM", "NONE", config,
                Collections.singletonList(field("name", "input"))));
    }
}