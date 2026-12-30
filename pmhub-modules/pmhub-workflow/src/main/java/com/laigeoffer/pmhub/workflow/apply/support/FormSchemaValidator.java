package com.laigeoffer.pmhub.workflow.apply.support;

import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.FormFieldDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.FormOptionDTO;
import com.laigeoffer.pmhub.workflow.apply.enums.FormFieldTypeEnum;
import com.laigeoffer.pmhub.workflow.apply.enums.PostActionEnum;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 动态表单与终审动作校验器。
 *
 * @author pmhub
 */
@Component
public class FormSchemaValidator {

    /** 字段 key：字母开头，允许字母数字下划线，最长 32 */
    private static final Pattern FIELD_KEY_PATTERN = Pattern.compile("^[a-zA-Z][a-zA-Z0-9_]{0,31}$");

    private static final int MIN_FIELD_COUNT = 1;

    private static final int MAX_FIELD_COUNT = 50;

    private static final int MAX_LABEL_LENGTH = 32;

    private static final int MAX_PLACEHOLDER_LENGTH = 100;

    private static final int MAX_TEXT_LENGTH = 4000;

    private static final String OPTION_SOURCE_PROJECT = "PROJECT";

    /** 部门动态选项来源：申报表单的承担部门字段在运行时从系统用户部门目录加载 */
    private static final String OPTION_SOURCE_DEPT = "DEPT";

    private static final String BUDGET_MODE_ADD = "ADD";

    /**
     * 校验并清洗表单结构。
     *
     * @param schema 原始字段定义
     * @return 清洗后的字段定义
     */
    public List<FormFieldDTO> validateAndNormalize(List<FormFieldDTO> schema) {
        // 字段数量必须控制在 1~50，避免空表单和超大表单
        int size = schema == null ? 0 : schema.size();
        if (size < MIN_FIELD_COUNT || size > MAX_FIELD_COUNT) {
            throw new ServiceException("表单字段数量必须在 " + MIN_FIELD_COUNT + "~" + MAX_FIELD_COUNT + " 个之间");
        }
        Set<String> keys = new HashSet<>();
        List<FormFieldDTO> normalized = new ArrayList<>(size);
        // 逐字段校验，错误提示带位置与字段名称，方便前端定位
        for (int i = 0; i < size; i++) {
            FormFieldDTO origin = schema.get(i);
            int position = i + 1;
            if (origin == null) {
                throw new ServiceException("第 " + position + " 个表单字段不能为空");
            }
            String key = StringUtils.trim(origin.getKey());
            // key 是 formData 的读写依据，必须合法且唯一
            if (StringUtils.isBlank(key)) {
                throw new ServiceException("第 " + position + " 个表单字段的 key 不能为空");
            }
            if (!FIELD_KEY_PATTERN.matcher(key).matches()) {
                throw new ServiceException("第 " + position + " 个表单字段 key 格式不正确：只能用字母开头，包含字母、数字和下划线，最长 32 位");
            }
            if (!keys.add(key)) {
                throw new ServiceException("表单字段 key 重复：" + key);
            }
            String label = StringUtils.trim(origin.getLabel());
            if (StringUtils.isBlank(label)) {
                throw new ServiceException("第 " + position + " 个表单字段名称不能为空");
            }
            if (label.length() > MAX_LABEL_LENGTH) {
                throw new ServiceException("第 " + position + " 个表单字段名称不能超过 " + MAX_LABEL_LENGTH + " 个字");
            }
            String typeCode = StringUtils.trim(origin.getType());
            FormFieldTypeEnum type = FormFieldTypeEnum.fromCode(typeCode);
            if (type == null) {
                throw new ServiceException("第 " + position + " 个表单字段类型不支持：" + typeCode);
            }
            String placeholder = StringUtils.trim(origin.getPlaceholder());
            if (placeholder != null && placeholder.length() > MAX_PLACEHOLDER_LENGTH) {
                throw new ServiceException("第 " + position + " 个表单字段提示语不能超过 " + MAX_PLACEHOLDER_LENGTH + " 个字");
            }
            Integer maxLength = validateMaxLength(origin.getMaxLength(), type, label);
            String optionSource = StringUtils.trim(origin.getOptionSource());
            List<FormOptionDTO> options = validateOptions(origin.getOptions(), type, optionSource, label);

            FormFieldDTO item = new FormFieldDTO();
            item.setKey(key);
            item.setLabel(label);
            item.setType(type.getCode());
            item.setRequired(Boolean.TRUE.equals(origin.getRequired()));
            item.setPlaceholder(placeholder);
            item.setMaxLength(maxLength);
            item.setOptionSource(StringUtils.isBlank(optionSource) ? null : optionSource);
            item.setOptions(options);
            normalized.add(item);
        }
        return normalized;
    }

    /**
     * 校验文本最大长度。
     *
     * @param maxLength 最大长度
     * @param type      字段类型
     * @param label     字段名称
     * @return 清洗后的最大长度
     */
    private Integer validateMaxLength(Integer maxLength, FormFieldTypeEnum type, String label) {
        // 未填最大长度时直接返回
        if (maxLength == null) {
            return null;
        }
        // 只有单行/多行文本支持最大长度
        if (type != FormFieldTypeEnum.INPUT && type != FormFieldTypeEnum.TEXTAREA) {
            throw new ServiceException("字段【" + label + "】只有单行文本和多行文本支持最大长度");
        }
        // 长度范围限制在 1~4000
        if (maxLength < 1 || maxLength > MAX_TEXT_LENGTH) {
            throw new ServiceException("字段【" + label + "】最大长度必须在 1~" + MAX_TEXT_LENGTH + " 之间");
        }
        return maxLength;
    }

    /**
     * 校验选项配置。
     *
     * @param options      原始选项
     * @param type         字段类型
     * @param optionSource 动态选项来源
     * @param label        字段名称
     * @return 清洗后的选项
     */
    private List<FormOptionDTO> validateOptions(List<FormOptionDTO> options, FormFieldTypeEnum type,
                                                String optionSource, String label) {
        boolean isSelect = type == FormFieldTypeEnum.SELECT || type == FormFieldTypeEnum.MULTI_SELECT;
        // 非选择类字段不接受选项配置
        if (!isSelect) {
            if (!StringUtils.isBlank(optionSource)) {
                throw new ServiceException("字段【" + label + "】只有单选和多选支持动态选项来源");
            }
            return new ArrayList<>();
        }
        // 动态选项仅支持项目与部门，允许 options 为空，由前端/后端运行时加载
        if (!StringUtils.isBlank(optionSource)
                && !OPTION_SOURCE_PROJECT.equals(optionSource)
                && !OPTION_SOURCE_DEPT.equals(optionSource)) {
            throw new ServiceException("字段【" + label + "】不支持的动态选项来源：" + optionSource);
        }
        // 动态选项字段不要求配置静态选项
        if (options == null || options.isEmpty()) {
            if (OPTION_SOURCE_PROJECT.equals(optionSource) || OPTION_SOURCE_DEPT.equals(optionSource)) {
                return new ArrayList<>();
            }
            throw new ServiceException("字段【" + label + "】是选择类型，至少需要一个选项");
        }
        // 动态选项字段不接受静态选项，避免被误当成固定列表
        if (OPTION_SOURCE_PROJECT.equals(optionSource) || OPTION_SOURCE_DEPT.equals(optionSource)) {
            throw new ServiceException("字段【" + label + "】使用动态选项来源时不能配置静态选项");
        }
        List<FormOptionDTO> normalized = new ArrayList<>(options.size());
        Set<String> values = new HashSet<>();
        // 逐项校验选项文案和值，值不能重复
        for (int i = 0; i < options.size(); i++) {
            FormOptionDTO option = options.get(i);
            if (option == null) {
                throw new ServiceException("字段【" + label + "】的第 " + (i + 1) + " 个选项不能为空");
            }
            String optionLabel = StringUtils.trim(option.getLabel());
            String optionValue = StringUtils.trim(option.getValue());
            if (StringUtils.isBlank(optionLabel) || StringUtils.isBlank(optionValue)) {
                throw new ServiceException("字段【" + label + "】的第 " + (i + 1) + " 个选项文案和值都不能为空");
            }
            if (!values.add(optionValue)) {
                throw new ServiceException("字段【" + label + "】的选项值重复：" + optionValue);
            }
            normalized.add(new FormOptionDTO(optionLabel, optionValue));
        }
        return normalized;
    }

    /**
     * 校验终审动作与参数关联。
     *
     * @param flowKey     类型编码
     * @param postAction  动作编码
     * @param postConfig  动作参数
     * @param schema      清洗后的表单结构
     * @return 清洗后的动作参数
     */
    public Map<String, Object> validatePostAction(String flowKey, String postAction,
                                                  Map<String, Object> postConfig, List<FormFieldDTO> schema) {
        // 动作留空时默认仅留档
        String actionCode = StringUtils.isBlank(postAction) ? PostActionEnum.NONE.getCode() : postAction.trim();
        PostActionEnum action = PostActionEnum.fromCode(actionCode);
        if (action == null) {
            throw new ServiceException("不支持的终审动作：" + actionCode);
        }
        // 仅留档动作不接收参数
        if (action == PostActionEnum.NONE) {
            return null;
        }
        // 立项动作只允许内置项目申报使用
        if (action == PostActionEnum.CREATE_PROJECT) {
            if (!"PROJECT_APPLY".equals(flowKey)) {
                throw new ServiceException("只有项目申报类型可以使用立项动作");
            }
            return null;
        }
        return validateBudgetPostConfig(postConfig, schema);
    }

    /**
     * 校验预算累加动作参数。
     *
     * @param postConfig 动作参数
     * @param schema     表单字段
     * @return 清洗后的参数
     */
    private Map<String, Object> validateBudgetPostConfig(Map<String, Object> postConfig, List<FormFieldDTO> schema) {
        // 预算累加动作必须提供参数
        if (postConfig == null || postConfig.isEmpty()) {
            throw new ServiceException("累加项目预算动作必须配置 postConfig");
        }
        String projectField = configString(postConfig, "projectField");
        String amountField = configString(postConfig, "amountField");
        if (StringUtils.isBlank(projectField) || StringUtils.isBlank(amountField)) {
            throw new ServiceException("累加项目预算动作必须配置 projectField 和 amountField");
        }
        // 两个字段 key 必须真实存在于表单结构中
        Set<String> keys = new HashSet<>();
        for (FormFieldDTO field : schema) {
            keys.add(field.getKey());
        }
        if (!keys.contains(projectField)) {
            throw new ServiceException("postConfig.projectField 对应的表单字段不存在：" + projectField);
        }
        if (!keys.contains(amountField)) {
            throw new ServiceException("postConfig.amountField 对应的表单字段不存在：" + amountField);
        }
        // 预算模式本期只允许 ADD，避免误覆盖项目原预算
        if (postConfig.get("budgetMode") != null
                && !BUDGET_MODE_ADD.equals(String.valueOf(postConfig.get("budgetMode")).trim())) {
            throw new ServiceException("budgetMode 只支持 ADD");
        }
        Map<String, Object> normalized = new LinkedHashMap<>();
        normalized.put("projectField", projectField);
        normalized.put("amountField", amountField);
        normalized.put("budgetMode", BUDGET_MODE_ADD);
        return normalized;
    }

    private String configString(Map<String, Object> config, String key) {
        Object value = config.get(key);
        return value == null ? null : StringUtils.trim(String.valueOf(value));
    }
}