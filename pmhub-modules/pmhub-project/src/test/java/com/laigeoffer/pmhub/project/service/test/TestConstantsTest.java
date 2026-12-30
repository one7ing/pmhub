package com.laigeoffer.pmhub.project.service.test;

import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link TestConstants} 执行配置矩阵与工作项枚举映射测试。
 */
class TestConstantsTest {

    @Test
    void defaultMatrix_shouldContainFourExecResultsAndFailRemarkRequired() {
        Map<String, Object> matrix = TestConstants.defaultMatrix();
        assertEquals(4, matrix.size());
        assertTrue(matrix.containsKey("PASS"));
        assertTrue(matrix.containsKey("FAIL"));
        assertTrue(matrix.containsKey("BLOCKED"));
        assertTrue(matrix.containsKey("SKIPPED"));
        @SuppressWarnings("unchecked")
        Map<String, Object> fail = (Map<String, Object>) matrix.get("FAIL");
        assertEquals(Boolean.TRUE, fail.get("remark"));
        assertEquals(Boolean.FALSE, fail.get("stepActual"));
        assertEquals(Boolean.FALSE, fail.get("needDefect"));
    }

    @Test
    void normalizeMatrix_nullInput_shouldReturnSystemDefaults() {
        Map<String, Object> normalized = TestConstants.normalizeMatrix(null);
        assertEquals(4, normalized.size());
        @SuppressWarnings("unchecked")
        Map<String, Object> fail = (Map<String, Object>) normalized.get("FAIL");
        assertEquals(Boolean.TRUE, fail.get("remark"));
        @SuppressWarnings("unchecked")
        Map<String, Object> pass = (Map<String, Object>) normalized.get("PASS");
        assertEquals(Boolean.FALSE, pass.get("remark"));
    }

    @Test
    void normalizeMatrix_shouldDropUnknownKeysAndInvalidFields() {
        Map<String, Object> input = new HashMap<>();
        Map<String, Object> pass = new HashMap<>();
        pass.put("stepActual", "true");
        pass.put("remark", "not-a-boolean");
        pass.put("needDefect", Boolean.TRUE);
        pass.put("unexpected", Boolean.TRUE);
        input.put("PASS", pass);
        input.put("UNKNOWN", Map.of("remark", true));

        Map<String, Object> normalized = TestConstants.normalizeMatrix(input);
        assertFalse(normalized.containsKey("UNKNOWN"));

        @SuppressWarnings("unchecked")
        Map<String, Object> normalizedPass = (Map<String, Object>) normalized.get("PASS");
        assertEquals(3, normalizedPass.size());
        assertEquals(Boolean.TRUE, normalizedPass.get("stepActual"));
        assertEquals(Boolean.FALSE, normalizedPass.get("remark"));
        assertEquals(Boolean.TRUE, normalizedPass.get("needDefect"));
    }

    @Test
    void normalizeMatrix_missingFlag_shouldFallbackToSystemDefault() {
        Map<String, Object> input = new HashMap<>();
        Map<String, Object> fail = new HashMap<>();
        fail.put("stepActual", true);
        input.put("FAIL", fail);

        Map<String, Object> normalized = TestConstants.normalizeMatrix(input);
        @SuppressWarnings("unchecked")
        Map<String, Object> normalizedFail = (Map<String, Object>) normalized.get("FAIL");
        assertEquals(Boolean.TRUE, normalizedFail.get("stepActual"));
        assertEquals(Boolean.TRUE, normalizedFail.get("remark"));
        assertEquals(Boolean.FALSE, normalizedFail.get("needDefect"));
    }

    @Test
    void normalizeMatrix_nonMapRow_shouldFallbackToFalseFlags() {
        Map<String, Object> input = new HashMap<>();
        input.put("SKIPPED", "invalid");
        Map<String, Object> normalized = TestConstants.normalizeMatrix(input);
        @SuppressWarnings("unchecked")
        Map<String, Object> skipped = (Map<String, Object>) normalized.get("SKIPPED");
        assertEquals(Boolean.FALSE, skipped.get("stepActual"));
        assertEquals(Boolean.FALSE, skipped.get("remark"));
        assertEquals(Boolean.FALSE, skipped.get("needDefect"));
    }

    @Test
    void requireExecResult_validResult_shouldReturnItself() {
        for (String result : TestConstants.EXEC_RESULTS) {
            assertEquals(result, TestConstants.requireExecResult(result));
        }
    }

    @Test
    void requireExecResult_invalidResult_shouldThrowServiceException() {
        ServiceException nullEx = assertThrows(ServiceException.class, () -> TestConstants.requireExecResult(null));
        assertEquals("执行结果必须是 通过/失败/阻塞/跳过 之一", nullEx.getMessage());
        assertThrows(ServiceException.class, () -> TestConstants.requireExecResult("NOT_EXECUTED"));
        assertThrows(ServiceException.class, () -> TestConstants.requireExecResult("UNKNOWN"));
    }

    @Test
    void missingRequired_failWithBlankRemark_shouldReportRemarkMissing() {
        List<String> missing = TestConstants.missingRequired(TestConstants.defaultMatrix(), "FAIL", true, false, false);
        assertEquals(List.of("请填写执行结果备注"), missing);
    }

    @Test
    void missingRequired_passWithBlankRemark_shouldNotRequireRemark() {
        List<String> missing = TestConstants.missingRequired(TestConstants.defaultMatrix(), "PASS", true, true, true);
        assertTrue(missing.isEmpty());
    }

    @Test
    void missingRequired_allFlagsEnabledAndBlank_shouldListAllHints() {
        Map<String, Object> matrix = new HashMap<>();
        Map<String, Object> row = new HashMap<>();
        row.put("stepActual", true);
        row.put("remark", true);
        row.put("needDefect", true);
        matrix.put("BLOCKED", row);

        List<String> missing = TestConstants.missingRequired(matrix, "BLOCKED", true, true, true);
        assertEquals(List.of("请填写每个步骤的实际结果", "请填写执行结果备注", "请至少关联一个缺陷"), missing);
    }

    @Test
    void missingRequired_nullMatrixOrUnknownResult_shouldReturnEmpty() {
        assertTrue(TestConstants.missingRequired(null, "FAIL", true, true, true).isEmpty());
        assertTrue(TestConstants.missingRequired(TestConstants.defaultMatrix(), "UNKNOWN", true, true, true).isEmpty());
    }

    @Test
    void workItemEnumNames_shouldMapKnownValuesAndFallbackForNull() {
        assertEquals("最高", TestConstants.workItemPriorityName(0));
        assertEquals("最低", TestConstants.workItemPriorityName(4));
        assertEquals("普通", TestConstants.workItemPriorityName(null));
        assertEquals("普通", TestConstants.workItemPriorityName(99));

        assertEquals("已完成", TestConstants.workItemStatusName(2));
        assertEquals("未开始", TestConstants.workItemStatusName(null));
        assertEquals("未开始", TestConstants.workItemStatusName(9));

        assertEquals("缺陷", TestConstants.workItemTypeName("BUG"));
        assertEquals("需求", TestConstants.workItemTypeName("REQUIREMENT"));
        assertEquals("任务", TestConstants.workItemTypeName("TASK"));
        assertEquals("工作项", TestConstants.workItemTypeName(null));
    }

    @Test
    void defaultComponentsJson_shouldParseWithTemplateService() {
        TestReportTemplateService service = new TestReportTemplateService(null, null);
        List<Map<String, Object>> components = service.parseComponents(TestConstants.DEFAULT_COMPONENTS_JSON);
        assertEquals(6, components.size());
        assertNotNull(components.get(0).get("title"));
        assertEquals("RICH_TEXT", components.get(5).get("type"));
        assertEquals("总结", components.get(5).get("title"));
    }
}