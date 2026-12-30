package com.laigeoffer.pmhub.base.core.enums;

import com.laigeoffer.pmhub.base.core.async.AsyncBizTypes;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 异步任务业务分类（任务中心分类 Tab 与汇总口径，三服务共用）。
 *
 * @author pmhub
 */
public enum AsyncTaskCategoryEnum {

    PROJECT_MANAGE("PROJECT_MANAGE", "项目管理", Collections.singletonList(
            AsyncBizTypes.PROJECT_EXPORT)),
    PROJECT_TASK("PROJECT_TASK", "项目任务", Arrays.asList(
            AsyncBizTypes.PROJECT_TASK_EXPORT_ALL,
            AsyncBizTypes.PROJECT_TASK_EXPORT_SELECTED,
            AsyncBizTypes.PROJECT_TASK_IMPORT)),
    PROJECT_LEDGER("PROJECT_LEDGER", "项目台账", Collections.singletonList(
            AsyncBizTypes.PROJECT_LEDGER_EXPORT)),
    TEST_MANAGE("TEST_MANAGE", "测试管理", Arrays.asList(
            AsyncBizTypes.TEST_CASE_EXPORT,
            AsyncBizTypes.TEST_CASE_IMPORT,
            AsyncBizTypes.TEST_PLAN_CASE_EXPORT,
            AsyncBizTypes.TEST_REPORT_EXPORT)),
    WORKFLOW_APPLY("WORKFLOW_APPLY", "申报审批", Collections.singletonList(
            AsyncBizTypes.WORKFLOW_APPLY_EXPORT)),
    SYSTEM_MANAGE("SYSTEM_MANAGE", "系统管理", Arrays.asList(
            AsyncBizTypes.SYS_USER_EXPORT,
            AsyncBizTypes.SYS_ROLE_EXPORT,
            AsyncBizTypes.SYS_CONFIG_EXPORT,
            AsyncBizTypes.SYS_DICT_TYPE_EXPORT,
            AsyncBizTypes.SYS_DICT_DATA_EXPORT,
            AsyncBizTypes.SYS_POST_EXPORT,
            AsyncBizTypes.SYS_OPERLOG_EXPORT,
            AsyncBizTypes.SYS_LOGININFOR_EXPORT)),
    OTHER("OTHER", "其他", Collections.emptyList());

    private final String code;
    private final String categoryName;
    private final List<String> bizTypes;

    AsyncTaskCategoryEnum(String code, String categoryName, List<String> bizTypes) {
        this.code = code;
        this.categoryName = categoryName;
        this.bizTypes = bizTypes;
    }

    public String getCode() {
        return code;
    }

    public String getCategoryName() {
        return categoryName;
    }

    public List<String> getBizTypes() {
        return bizTypes;
    }

    /**
     * 按业务类型映射分类，未命中归为 OTHER。
     */
    public static AsyncTaskCategoryEnum fromBizType(String bizType) {
        if (bizType == null) {
            return OTHER;
        }
        for (AsyncTaskCategoryEnum category : values()) {
            if (category.bizTypes.contains(bizType)) {
                return category;
            }
        }
        return OTHER;
    }

    /**
     * 按分类编码解析，空返回 null。
     */
    public static AsyncTaskCategoryEnum fromCode(String code) {
        if (code == null || code.trim().isEmpty()) {
            return null;
        }
        String normalized = code.trim().toUpperCase();
        for (AsyncTaskCategoryEnum category : values()) {
            if (category.code.equals(normalized)) {
                return category;
            }
        }
        return null;
    }

    /**
     * 返回该分类下的全部业务类型（用于 SQL in 筛选）。
     */
    public static List<String> bizTypesOfCode(String code) {
        AsyncTaskCategoryEnum category = fromCode(code);
        if (category == null || category.bizTypes.isEmpty()) {
            return null;
        }
        return new ArrayList<>(category.bizTypes);
    }
}