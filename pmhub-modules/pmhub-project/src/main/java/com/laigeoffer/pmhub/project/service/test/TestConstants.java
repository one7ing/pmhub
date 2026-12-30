package com.laigeoffer.pmhub.project.service.test;

import com.alibaba.fastjson2.JSON;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 测试管理公共常量与枚举映射。
 *
 * @author pmhub
 */
public final class TestConstants {

    private TestConstants() {
    }

    public static final String RESULT_PASS = "PASS";
    public static final String RESULT_FAIL = "FAIL";
    public static final String RESULT_BLOCKED = "BLOCKED";
    public static final String RESULT_SKIPPED = "SKIPPED";
    public static final String RESULT_NOT_EXECUTED = "NOT_EXECUTED";

    /** 执行页可保存的四种结果（不含未执行） */
    public static final List<String> EXEC_RESULTS = List.of(RESULT_PASS, RESULT_FAIL, RESULT_BLOCKED, RESULT_SKIPPED);
    /** 结果分布固定五项顺序 */
    public static final List<String> DISTRIBUTION_KEYS = List.of(
            RESULT_PASS, RESULT_FAIL, RESULT_BLOCKED, RESULT_SKIPPED, RESULT_NOT_EXECUTED);

    public static final List<String> PRIORITY_CODES = List.of("P0", "P1", "P2", "P3");
    public static final List<String> CASE_TYPES = List.of("FUNC", "API", "PERF", "COMPAT");
    public static final List<String> STAGES = List.of("UNIT", "INTEGRATION", "SYSTEM", "RELEASE", "REGRESSION");
    public static final List<String> PLAN_STATUS = List.of("NOT_STARTED", "IN_PROGRESS", "DONE");

    public static final String PERM_VIEW = "VIEW";
    public static final String PERM_CREATE = "CREATE";
    public static final String PERM_EDIT = "EDIT";
    public static final String PERM_DELETE = "DELETE";
    public static final String PERM_MANAGE_MODULE = "MANAGE_MODULE";
    public static final List<String> LIBRARY_PERMS = List.of(
            PERM_VIEW, PERM_CREATE, PERM_EDIT, PERM_DELETE, PERM_MANAGE_MODULE);

    public static final String SUBJECT_ROLE = "ROLE";
    public static final String SUBJECT_USER = "USER";

    public static final String BIZ_CASE = "CASE";
    public static final String BIZ_PLAN_CASE_RESULT = "PLAN_CASE_RESULT";

    public static final String WORK_ITEM_REQUIREMENT = "REQUIREMENT";
    public static final String WORK_ITEM_TASK = "TASK";
    public static final String WORK_ITEM_BUG = "BUG";

    public static final String CONFIG_SCOPE_PROJECT = "PROJECT";
    public static final String CONFIG_SCOPE_PLAN = "PLAN";

    public static final String COMPONENT_OVERVIEW = "OVERVIEW";
    public static final String COMPONENT_CASE_RESULT_DIST = "CASE_RESULT_DIST";
    public static final String COMPONENT_CASE_MODULE_DIST = "CASE_MODULE_DIST";
    public static final String COMPONENT_DEFECT_PRIORITY_DIST = "DEFECT_PRIORITY_DIST";
    public static final String COMPONENT_DEFECT_LIST = "DEFECT_LIST";
    public static final String COMPONENT_RICH_TEXT = "RICH_TEXT";
    public static final List<String> TEMPLATE_COMPONENT_TYPES = List.of(
            COMPONENT_OVERVIEW, COMPONENT_CASE_RESULT_DIST, COMPONENT_CASE_MODULE_DIST,
            COMPONENT_DEFECT_PRIORITY_DIST, COMPONENT_DEFECT_LIST, COMPONENT_RICH_TEXT);

    public static final String DEFAULT_TEMPLATE_ID = "tpl_default";
    public static final String DEFAULT_PROPERTY_CONFIG_ID = "cfg_default";

    public static final int MAX_MODULE_DEPTH = 12;
    /** 用例列表 / 导出按「无所属模块」筛选时的虚拟模块 ID */
    public static final String MODULE_UNASSIGNED = "__none__";
    public static final int MAX_BATCH_SIZE = 200;
    public static final int MAX_TEMPLATE_COMPONENTS = 20;

    /** 系统内置执行配置矩阵 */
    public static final String DEFAULT_MATRIX_JSON =
            "{\"PASS\":{\"stepActual\":false,\"remark\":false,\"needDefect\":false},"
                    + "\"FAIL\":{\"stepActual\":false,\"remark\":true,\"needDefect\":false},"
                    + "\"BLOCKED\":{\"stepActual\":false,\"remark\":true,\"needDefect\":false},"
                    + "\"SKIPPED\":{\"stepActual\":false,\"remark\":false,\"needDefect\":false}}";

    public static final String DEFAULT_COMPONENTS_JSON =
            "[{\"type\":\"OVERVIEW\",\"title\":\"概览\"},"
                    + "{\"type\":\"CASE_RESULT_DIST\",\"title\":\"测试用例结果分布\"},"
                    + "{\"type\":\"CASE_MODULE_DIST\",\"title\":\"测试用例所属模块分布\"},"
                    + "{\"type\":\"DEFECT_PRIORITY_DIST\",\"title\":\"缺陷优先级分布\"},"
                    + "{\"type\":\"DEFECT_LIST\",\"title\":\"关联缺陷列表\"},"
                    + "{\"type\":\"RICH_TEXT\",\"title\":\"总结\",\"content\":\"\"}]";

    private static final Map<Integer, String> WORK_ITEM_PRIORITY_NAMES = Map.of(
            0, "最高", 1, "较高", 2, "普通", 3, "较低", 4, "最低");
    private static final Map<Integer, String> WORK_ITEM_STATUS_NAMES = Map.of(
            0, "未开始", 1, "进行中", 2, "已完成", 3, "已逾期");
    private static final Map<String, String> WORK_ITEM_TYPE_NAMES = Map.of(
            WORK_ITEM_REQUIREMENT, "需求", WORK_ITEM_TASK, "任务", WORK_ITEM_BUG, "缺陷");

    /**
     * 系统内置执行配置矩阵（可修改副本）。
     */
    public static Map<String, Object> defaultMatrix() {
        return JSON.parseObject(DEFAULT_MATRIX_JSON);
    }

    /**
     * 归一化执行配置矩阵：四个结果固定齐全、字段只保留三个布尔开关；
     * 入参缺失的字段回落系统默认。
     */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> normalizeMatrix(Map<String, Object> input) {
        Map<String, Object> defaults = defaultMatrix();
        Map<String, Object> result = new LinkedHashMap<>();
        for (String key : EXEC_RESULTS) {
            Map<String, Object> def = (Map<String, Object>) defaults.get(key);
            Map<String, Object> src = null;
            if (input != null && input.get(key) instanceof Map) {
                src = (Map<String, Object>) input.get(key);
            }
            Map<String, Object> row = new LinkedHashMap<>();
            for (String flag : Arrays.asList("stepActual", "remark", "needDefect")) {
                Object value = src == null ? def.get(flag) : src.get(flag);
                if (value == null) {
                    value = def.get(flag);
                }
                row.put(flag, value instanceof Boolean ? value : Boolean.parseBoolean(String.valueOf(value)));
            }
            result.put(key, row);
        }
        return result;
    }

    /**
     * 校验执行结果合法性。
     */
    public static String requireExecResult(String result) {
        if (result == null || !EXEC_RESULTS.contains(result)) {
            throw new ServiceException("执行结果必须是 通过/失败/阻塞/跳过 之一");
        }
        return result;
    }

    public static String workItemTypeName(String type) {
        return WORK_ITEM_TYPE_NAMES.getOrDefault(type == null ? "" : type, "工作项");
    }

    public static String workItemPriorityName(Integer priority) {
        return WORK_ITEM_PRIORITY_NAMES.getOrDefault(priority == null ? 2 : priority, "普通");
    }

    public static String workItemStatusName(Integer status) {
        return WORK_ITEM_STATUS_NAMES.getOrDefault(status == null ? 0 : status, "未开始");
    }

    /**
     * 校验执行结果时逐项列出缺失项，前端直接展示提示，不暴露技术信息。
     */
    public static List<String> missingRequired(Map<String, Object> matrix, String result, boolean remarkBlank,
                                               boolean stepActualBlank, boolean noDefect) {
        List<String> missing = new ArrayList<>();
        Object rowObj = matrix == null ? null : matrix.get(result);
        if (!(rowObj instanceof Map)) {
            return missing;
        }
        Map<?, ?> row = (Map<?, ?>) rowObj;
        if (Boolean.TRUE.equals(row.get("stepActual")) && stepActualBlank) {
            missing.add("请填写每个步骤的实际结果");
        }
        if (Boolean.TRUE.equals(row.get("remark")) && remarkBlank) {
            missing.add("请填写执行结果备注");
        }
        if (Boolean.TRUE.equals(row.get("needDefect")) && noDefect) {
            missing.add("请至少关联一个缺陷");
        }
        return missing;
    }
}