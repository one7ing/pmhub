package com.laigeoffer.pmhub.workflow.apply.service;

import com.laigeoffer.pmhub.api.system.UserFeignService;
import com.laigeoffer.pmhub.api.system.domain.dto.SysUserDTO;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.core.domain.vo.SysUserVO;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.workflow.apply.domain.ProjectApply;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApplySaveDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.FormFieldDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.FormOptionDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApprovalTypeVO;
import com.laigeoffer.pmhub.workflow.apply.remote.ProjectFeignService;
import com.laigeoffer.pmhub.workflow.apply.remote.dto.ProjectBriefVO;
import com.laigeoffer.pmhub.workflow.apply.support.ApplyFormContext;
import com.laigeoffer.pmhub.workflow.apply.support.FormSchemaCodec;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 通用申报表单服务：取类型配置、校验动态表单、回写兼容列、预算关联项目校验。
 * <p>
 * 草稿保存只拦未知字段与基本格式，允许填一半存着；
 * 提交时按同一份 schema 做必填、选项、人员、附件与日期范围的严格校验。
 *
 * @author pmhub
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ApplyFormService {

    private static final String FLOW_BUDGET_APPLY = IApprovalFlowService.FLOW_BUDGET_APPLY;
    private static final String FLOW_PROJECT_APPLY = IApprovalFlowService.FLOW_PROJECT_APPLY;
    private static final String POST_ACTION_UPDATE_BUDGET = "UPDATE_PROJECT_BUDGET";
    private static final String DEFAULT_PROJECT_FIELD = "projectId";
    private static final String DEFAULT_AMOUNT_FIELD = "amount";
    private static final String FIELD_ATTACHMENTS = "attachments";
    private static final String DATE_PATTERN = "yyyy-MM-dd";
    private static final int TYPE_ENABLED = 0;
    private static final int AMOUNT_MAX_SCALE = 2;

    private final IApprovalFlowService approvalFlowService;
    private final FormSchemaCodec formSchemaCodec;
    private final ProjectFeignService projectFeignService;
    private final UserFeignService userFeignService;

    /**
     * 处理保存草稿：解析类型、宽松校验表单、生成标题与兼容列、校验预算关联项目。
     *
     * @param dto      保存入参
     * @param existing 修改时的原申报单，新建传 null
     * @param me       当前登录人
     * @return 可落库的表单上下文
     */
    public ApplyFormContext prepareForSave(ApplySaveDTO dto, ProjectApply existing, LoginUser me) {
        // 修改草稿不允许切换审批类型，否则已有表单和流程对不上
        String flowKey = resolveFlowKey(dto, existing);
        // 只允许使用启用状态的审批类型
        ApprovalTypeVO type = requireEnabledType(flowKey);
        // 取该类型当前表单配置
        List<FormFieldDTO> schema = safeSchema(type.getFormSchema());

        // 修改旧草稿且未传表单内容时，用旧列回填出 formData 再校验
        Map<String, Object> input = dto.getFormData();
        if (input == null && existing != null) {
            input = legacyFormData(existing);
        }
        if (input == null) {
            input = new LinkedHashMap<>();
        }

        ApplyFormContext context = new ApplyFormContext();
        context.setFlowKey(flowKey);
        context.setTypeName(type.getFlowName());
        context.setPostAction(type.getPostAction());
        context.setSchema(schema);

        // 保存阶段宽松校验：拦未知 key 与基本格式，不校验必填
        Map<String, Object> normalized = validateAndNormalize(schema, input, false, false);
        // 项目申报草稿规则：项目名称必填，已填金额/日期需合法
        if (FLOW_PROJECT_APPLY.equals(flowKey)) {
            if (StringUtils.isBlank(str(normalized.get("projectName")))) {
                throw new ServiceException("项目名称不能为空");
            }
            validateProjectAmountAndDates(normalized);
        }
        // 预算申报额外校验关联项目与金额，并写项目快照
        if (isBudgetType(flowKey, type.getPostAction())) {
            validateBudget(normalized, schema, type, true, context);
        }
        // 项目申报把动态字段回写旧列，保证列表、导出、立项链路继续可用
        if (FLOW_PROJECT_APPLY.equals(flowKey)) {
            fillProjectCompatFields(normalized, schema, existing, me, context);
        }
        // 上传字段按 fieldKey 收集文件 id，同时汇总兼容附件列
        collectUploadFiles(normalized, schema, dto.getAttachmentIds(), context);

        // 统一写通用列
        context.setFormData(normalized);
        context.setFormDataJson(formSchemaCodec.writeFormData(normalized));
        context.setFormSchemaSnapshot(formSchemaCodec.writeSchema(schema));
        context.setTitle(resolveTitle(dto.getTitle(), existing, type, context));
        return context;
    }

    /**
     * 提交前严格校验，并确认审批类型仍处于启用状态。
     *
     * @param apply 已落库的申报单
     */
    public void validateForSubmit(ProjectApply apply) {
        // 提交时类型必须仍启用
        String flowKey = StringUtils.isBlank(apply.getTypeCode()) ? FLOW_PROJECT_APPLY : apply.getTypeCode();
        ApprovalTypeVO type = requireEnabledType(flowKey);
        // 优先按保存时的快照校验，避免管理员改配置导致在途草稿无法提交
        List<FormFieldDTO> schema = readSnapshotSchema(apply, type);
        Map<String, Object> formData = readApplyFormData(apply);

        // 提交阶段严格校验全部必填与字段格式
        Map<String, Object> normalized = validateAndNormalize(schema, formData, true, true);
        // 项目申报提交前校验经费精度/大于零与起止日期顺序，并确认承担部门来自真实部门目录
        if (FLOW_PROJECT_APPLY.equals(flowKey)) {
            validateProjectAmountAndDates(normalized);
            validateCollege(normalized);
        }
        // 预算单据提交前再次确认关联项目仍存在且未删除
        if (isBudgetType(flowKey, type.getPostAction())) {
            validateBudget(normalized, schema, type, true, new ApplyFormContext());
        }
    }

    /**
     * 详情/草稿编辑用的表单结构：优先快照，没有快照时取当前类型配置。
     *
     * @param apply 申报单
     * @return 字段列表
     */
    public List<FormFieldDTO> schemaFor(ProjectApply apply) {
        // 历史单据没有快照时按当前类型配置兜底
        if (apply != null && StringUtils.isNotBlank(apply.getFormSchemaSnapshot())) {
            return formSchemaCodec.readSchema(apply.getFormSchemaSnapshot());
        }
        // 类型编码为空的历史数据按项目申报处理
        String flowKey = apply == null || StringUtils.isBlank(apply.getTypeCode())
                ? FLOW_PROJECT_APPLY : apply.getTypeCode();
        ApprovalTypeVO type = approvalFlowService.getType(flowKey);
        // 类型已被删时退回空表单，不让详情页直接报错
        return type == null ? new ArrayList<>() : safeSchema(type.getFormSchema());
    }

    /**
     * 从申报单读取表单值；旧项目申报草稿 form_data 为空时用原列回填。
     *
     * @param apply 申报单
     * @return 表单值
     */
    public Map<String, Object> readApplyFormData(ProjectApply apply) {
        // 已写入通用表单的直接解析
        if (apply != null && StringUtils.isNotBlank(apply.getFormData())) {
            return formSchemaCodec.readFormData(apply.getFormData());
        }
        // 旧草稿没有 form_data，用原列拼回动态表单结构
        if (apply != null && (StringUtils.isBlank(apply.getTypeCode())
                || FLOW_PROJECT_APPLY.equals(apply.getTypeCode()))) {
            return legacyFormData(apply);
        }
        return new LinkedHashMap<>();
    }

    /**
     * 旧项目申报数据回填为动态表单值。
     *
     * @param apply 历史申报单
     * @return formData
     */
    public Map<String, Object> legacyFormData(ProjectApply apply) {
        Map<String, Object> data = new LinkedHashMap<>();
        // 只回填有值的旧列，避免动态表单出现一堆空字段
        putIfNotBlank(data, "projectName", apply.getProjectName());
        putIfNotBlank(data, "description", apply.getDescription());
        if (apply.getCollegeId() != null) {
            data.put("collegeId", String.valueOf(apply.getCollegeId()));
        }
        if (apply.getBudget() != null) {
            data.put("budget", apply.getBudget());
        }
        if (apply.getBeginTime() != null) {
            data.put("beginTime", formatDate(apply.getBeginTime()));
        }
        if (apply.getEndTime() != null) {
            data.put("endTime", formatDate(apply.getEndTime()));
        }
        if (StringUtils.isNotBlank(apply.getAttachmentIds())) {
            data.put(FIELD_ATTACHMENTS, splitIds(apply.getAttachmentIds()));
        }
        return data;
    }

    /**
     * 解析新建/修改的审批类型编码。
     */
    private String resolveFlowKey(ApplySaveDTO dto, ProjectApply existing) {
        // 修改时如果传了类型必须与原类型一致
        if (existing != null) {
            String original = existing.getTypeCode();
            // 历史单据类型为空按项目申报兼容
            if (StringUtils.isBlank(original)) {
                original = FLOW_PROJECT_APPLY;
            }
            if (StringUtils.isNotBlank(dto.getTypeCode()) && !original.equals(dto.getTypeCode().trim())) {
                throw new ServiceException("修改申报时不能变更审批类型");
            }
            return original;
        }
        // 新建必须明确选择审批类型
        if (StringUtils.isBlank(dto.getTypeCode())) {
            throw new ServiceException("审批类型不能为空");
        }
        return dto.getTypeCode().trim();
    }

    /**
     * 查询启用状态的审批类型，不存在或停用直接报业务错。
     */
    private ApprovalTypeVO requireEnabledType(String flowKey) {
        ApprovalTypeVO type = approvalFlowService.getType(flowKey);
        // 类型不存在或已停用都不能发起和提交
        if (type == null || !Integer.valueOf(TYPE_ENABLED).equals(type.getStatus())) {
            throw new ServiceException("审批类型不存在或已停用");
        }
        return type;
    }

    /**
     * 校验并标准化表单值。
     *
     * @param schema  字段定义
     * @param input   原始表单值
     * @param strict  true 提交严格校验，false 保存宽松校验
     * @param trim    是否去掉字符串首尾空格
     * @return 只包含 schema 字段且有值的表单值
     */
    private Map<String, Object> validateAndNormalize(List<FormFieldDTO> schema,
                                                     Map<String, Object> input,
                                                     boolean strict,
                                                     boolean trim) {
        Map<String, FormFieldDTO> fieldMap = new LinkedHashMap<>();
        // 建立 key -> 字段定义，顺手拦重复 key
        for (FormFieldDTO field : schema) {
            String key = field == null ? null : trimToNull(field.getKey());
            if (key == null) {
                continue;
            }
            fieldMap.put(key, field);
        }
        // 前端多传的字段一律拒绝，防止把无关数据塞进 form_data
        for (String key : input.keySet()) {
            if (!fieldMap.containsKey(key)) {
                throw new ServiceException("表单包含未知字段：" + key);
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<String, FormFieldDTO> entry : fieldMap.entrySet()) {
            String key = entry.getKey();
            FormFieldDTO field = entry.getValue();
            Object value = input.get(key);
            // 空值统一按未填写处理
            if (isEmptyValue(value)) {
                // 提交阶段必填字段必须非空
                if (strict && Boolean.TRUE.equals(field.getRequired())) {
                    throw new ServiceException(fieldName(field) + "不能为空");
                }
                continue;
            }
            // 按字段类型做格式校验并放入标准化结果
            result.put(key, normalizeValue(field, value, strict, trim));
        }
        return result;
    }

    /**
     * 按字段类型校验单个值。
     */
    private Object normalizeValue(FormFieldDTO field, Object value, boolean strict, boolean trim) {
        String type = field.getType() == null ? "input" : field.getType().trim();
        String label = fieldName(field);
        switch (type) {
            case "textarea":
                return normalizeText(field, value, label, trim, true);
            case "number":
                return validateNumber(value, label);
            case "date":
                return validateDate(value, label);
            case "dateRange":
                return validateDateRange(value, label, strict);
            case "select":
                return validateSelect(field, value, label, strict);
            case "multiSelect":
                return validateMultiSelect(field, value, label, strict);
            case "user":
                validateUser(value, label);
                return String.valueOf(value).trim();
            case "upload":
                return validateUpload(value, label);
            case "input":
            default:
                return normalizeText(field, value, label, trim, false);
        }
    }

    /**
     * 校验文本长度并返回字符串。
     */
    private Object normalizeText(FormFieldDTO field, Object value, String label, boolean trim, boolean allowMultiline) {
        // 文本字段不接受数组或对象
        if (value instanceof Collection || value instanceof Map) {
            throw new ServiceException(label + "格式不正确");
        }
        String text = String.valueOf(value);
        if (trim) {
            text = text.trim();
        }
        // 多行文本允许换行，其余字段去掉首尾空白后判空
        if (!allowMultiline && trim) {
            text = text.trim();
        }
        // 长度上限配置了就校验
        if (field.getMaxLength() != null && field.getMaxLength() > 0 && text.length() > field.getMaxLength()) {
            throw new ServiceException(label + "不能超过" + field.getMaxLength() + "个字符");
        }
        return text;
    }

    /**
     * 校验数字格式，保留原值写入 JSON。
     */
    private Object validateNumber(Object value, String label) {
        // 数字字段不接受数组或对象
        if (value instanceof Collection || value instanceof Map) {
            throw new ServiceException(label + "必须是数字");
        }
        try {
            // 用字符串构造 BigDecimal，避免浮点误差
            new BigDecimal(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            throw new ServiceException(label + "必须是数字");
        }
        return value;
    }

    /**
     * 校验单个日期 yyyy-MM-dd。
     */
    private Object validateDate(Object value, String label) {
        // 日期字段只接受字符串
        if (value instanceof Collection || value instanceof Map) {
            throw new ServiceException(label + "日期格式不正确");
        }
        parseDate(String.valueOf(value).trim(), label);
        return String.valueOf(value).trim();
    }

    /**
     * 校验日期范围 [开始, 结束]。
     */
    private Object validateDateRange(Object value, String label, boolean strict) {
        // 日期范围必须是长度为 2 的数组
        if (!(value instanceof List) || ((List<?>) value).size() != 2) {
            throw new ServiceException(label + "日期范围格式不正确");
        }
        List<?> raw = (List<?>) value;
        String start = raw.get(0) == null ? "" : String.valueOf(raw.get(0)).trim();
        String end = raw.get(1) == null ? "" : String.valueOf(raw.get(1)).trim();
        // 提交阶段起止日期都必须填写
        if (strict && (start.isEmpty() || end.isEmpty())) {
            throw new ServiceException(label + "日期范围格式不正确");
        }
        // 填了的日期必须是合法 yyyy-MM-dd
        if (!start.isEmpty()) {
            parseDate(start, label);
        }
        if (!end.isEmpty()) {
            parseDate(end, label);
        }
        // 起止都填时结束不能早于开始
        if (!start.isEmpty() && !end.isEmpty() && parseDate(end, label).before(parseDate(start, label))) {
            throw new ServiceException(label + "结束日期不能早于开始日期");
        }
        return new ArrayList<>(java.util.Arrays.asList(start, end));
    }

    /**
     * 校验下拉值；提交阶段必须命中选项。
     */
    private Object validateSelect(FormFieldDTO field, Object value, String label, boolean strict) {
        // 下拉字段只接受单值
        if (value instanceof Collection || value instanceof Map) {
            throw new ServiceException(label + "选项不合法");
        }
        String text = String.valueOf(value).trim();
        // 动态项目下拉没有静态选项，跳过选项匹配
        if (StringUtils.isNotBlank(field.getOptionSource())) {
            return text;
        }
        // 提交阶段严格校验下拉值在配置选项内
        if (strict && !optionContains(field.getOptions(), text)) {
            throw new ServiceException(label + "选项不合法");
        }
        return text;
    }

    /**
     * 校验多选值；提交阶段必须为数组且全部命中选项。
     */
    private Object validateMultiSelect(FormFieldDTO field, Object value, String label, boolean strict) {
        // 多选字段必须是数组
        if (!(value instanceof Collection)) {
            throw new ServiceException(label + "必须是数组");
        }
        List<String> result = new ArrayList<>();
        for (Object item : (Collection<?>) value) {
            // 数组元素不能为空
            if (isEmptyValue(item)) {
                continue;
            }
            String text = String.valueOf(item).trim();
            // 提交阶段严格校验每个元素在配置选项内
            if (strict && !optionContains(field.getOptions(), text)) {
                throw new ServiceException(label + "选项不合法");
            }
            result.add(text);
        }
        // 提交阶段如果配置了选项，结果不能为空
        if (strict && Boolean.TRUE.equals(field.getRequired()) && result.isEmpty()) {
            throw new ServiceException(label + "不能为空");
        }
        return result;
    }

    /**
     * 校验人员字段为正整数 userId。
     */
    private void validateUser(Object value, String label) {
        // 人员字段不是正整数时视为非法
        Long userId = parseUserId(value);
        if (userId == null || userId <= 0) {
            throw new ServiceException(label + "人员不合法");
        }
    }

    /**
     * 校验上传字段为文件 id 数组。
     */
    private Object validateUpload(Object value, String label) {
        // 上传字段必须是数组
        if (!(value instanceof Collection)) {
            throw new ServiceException(label + "附件格式不正确");
        }
        List<String> ids = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (Object item : (Collection<?>) value) {
            // 文件 id 不能为空
            if (isEmptyValue(item)) {
                continue;
            }
            String id = String.valueOf(item).trim();
            // 去重后按原顺序保留
            if (seen.add(id)) {
                ids.add(id);
            }
        }
        return ids;
    }

    /**
     * 校验预算申报：关联项目存在且未删除，金额大于 0 且最多两位小数。
     *
     * @param normalized 标准化表单值
     * @param schema     表单字段定义
     * @param type       审批类型配置
     * @param required   true 时项目与金额必须填写
     * @param context    需要回填快照时传入，校验提交时可传临时对象
     */
    private void validateBudget(Map<String, Object> normalized,
                                List<FormFieldDTO> schema,
                                ApprovalTypeVO type,
                                boolean required,
                                ApplyFormContext context) {
        Map<String, Object> postConfig = type.getPostConfig();
        // 字段名从终审配置读取，没配置时使用内置字段名
        String projectField = configString(postConfig, "projectField", DEFAULT_PROJECT_FIELD);
        String amountField = configString(postConfig, "amountField", DEFAULT_AMOUNT_FIELD);

        Object rawProjectId = normalized.get(projectField);
        String projectId = rawProjectId == null ? null : String.valueOf(rawProjectId).trim();
        // 预算申报必须关联项目
        if (required && StringUtils.isBlank(projectId)) {
            throw new ServiceException("关联项目不能为空");
        }

        Object rawAmount = normalized.get(amountField);
        // 预算申报必须填写预算金额
        if (required && isEmptyValue(rawAmount)) {
            throw new ServiceException("预算金额不能为空");
        }
        BigDecimal amount = null;
        if (!isEmptyValue(rawAmount)) {
            try {
                // 用字符串构造避免浮点精度问题
                amount = new BigDecimal(String.valueOf(rawAmount).trim());
            } catch (NumberFormatException e) {
                throw new ServiceException("预算金额必须是数字");
            }
            // 金额必须大于 0
            if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                throw new ServiceException("预算金额必须大于 0");
            }
            // 金额最多两位小数
            if (amount.scale() > AMOUNT_MAX_SCALE) {
                throw new ServiceException("预算金额最多保留两位小数");
            }
        }

        // 填了关联项目时查项目服务确认存在且未删除
        if (StringUtils.isNotBlank(projectId)) {
            ProjectBriefVO brief = loadProjectBrief(projectId);
            // 项目名以服务端快照为准，覆盖前端传入值
            normalized.put("projectName", brief.getProjectName());
            if (context != null) {
                context.setBizProjectId(brief.getId());
                context.setBizProjectName(brief.getProjectName());
            }
        }
        // 金额统一保存成字符串，避免不同 JSON 序列化位数不一致
        if (amount != null) {
            normalized.put(amountField, amount.toPlainString());
            if (context != null) {
                // 预算金额同时写入主表 budget，列表金额列与统计可直接复用
                context.setBudget(amount);
            }
        }
        // 确保预算字段在 schema 中存在时项目名也被保留
        if (context != null && schema != null) {
            context.setFormData(normalized);
        }
    }

    /**
     * 调项目服务查询项目简要信息，失败时给出明确提示。
     */
    private ProjectBriefVO loadProjectBrief(String projectId) {
        R<ProjectBriefVO> result;
        try {
            // 走内部接口，不受当前用户项目数据范围影响
            result = projectFeignService.getProjectBrief(projectId, SecurityConstants.INNER);
        } catch (Exception e) {
            log.warn("[预算申报] 查询关联项目失败 projectId={}", projectId, e);
            throw new ServiceException("查询关联项目失败：项目服务暂时不可用，请稍后重试");
        }
        // 服务返回失败或空数据都视为项目不可用
        if (result == null || result.getData() == null) {
            String msg = result == null || StringUtils.isBlank(result.getMsg())
                    ? "关联项目不存在或已删除" : result.getMsg();
            throw new ServiceException(msg);
        }
        // 兜底校验项目 id 和名称完整
        if (StringUtils.isBlank(result.getData().getId())
                || StringUtils.isBlank(result.getData().getProjectName())) {
            throw new ServiceException("关联项目不存在或已删除");
        }
        return result.getData();
    }

    /**
     * 项目申报兼容列映射。
     */
    private void fillProjectCompatFields(Map<String, Object> normalized,
                                         List<FormFieldDTO> schema,
                                         ProjectApply existing,
                                         LoginUser me,
                                         ApplyFormContext context) {
        // 基础文本列直接映射
        context.setProjectName(str(normalized.get("projectName")));
        context.setDescription(str(normalized.get("description")));
        context.setBudget(parseBigDecimal(normalized.get("budget"), "申请经费"));
        context.setBeginTime(parseDateOrNull(str(normalized.get("beginTime"))));
        context.setEndTime(parseDateOrNull(str(normalized.get("endTime"))));

        // 承担部门：只接受真实部门目录中的部门，名称以目录快照为准，不再用登录人部门兜底
        validateCollege(normalized);
        context.setCollegeId(parseLongOrNull(normalized.get("collegeId")));
        context.setCollegeName(optionLabel(schema, "collegeId", str(normalized.get("collegeId"))));
        if (StringUtils.isBlank(context.getCollegeName()) && context.getCollegeId() != null) {
            context.setCollegeName(loadDeptDirectory().get(context.getCollegeId()));
        }
    }

    /**
     * 项目申报专属校验：已填申请经费必须大于 0 且最多两位小数，起止日期结束不早于开始。
     * 草稿与提交共用；未填写的必填项由各自阶段的必填校验负责。
     *
     * @param normalized 标准化后的表单值
     */
    private void validateProjectAmountAndDates(Map<String, Object> normalized) {
        // 经费填了才校验，草稿允许先空着
        Object rawBudget = normalized.get("budget");
        if (!isEmptyValue(rawBudget)) {
            BigDecimal budget;
            try {
                // 用字符串构造，避免浮点误差
                budget = new BigDecimal(String.valueOf(rawBudget).trim());
            } catch (NumberFormatException e) {
                throw new ServiceException("申请经费必须是数字");
            }
            // 经费必须大于 0
            if (budget.compareTo(BigDecimal.ZERO) <= 0) {
                throw new ServiceException("申请经费必须大于 0");
            }
            // 经费最多两位小数
            if (budget.scale() > AMOUNT_MAX_SCALE) {
                throw new ServiceException("申请经费最多保留两位小数");
            }
            // 统一保存为普通字符串，避免科学计数法
            normalized.put("budget", budget.toPlainString());
        }
        // 起止日期都填时结束不能早于开始
        String begin = str(normalized.get("beginTime"));
        String end = str(normalized.get("endTime"));
        if (StringUtils.isNotBlank(begin) && StringUtils.isNotBlank(end)
                && parseDate(end, "计划结束日期").before(parseDate(begin, "计划开始日期"))) {
            throw new ServiceException("计划结束日期不能早于计划开始日期");
        }
    }

    /**
     * 校验承担部门 id 存在于真实部门目录，并把值规范为字符串。
     *
     * @param normalized 标准化表单值
     */
    private void validateCollege(Map<String, Object> normalized) {
        // 草稿未选部门时允许暂存，提交阶段必填由 schema 严格校验负责
        Object raw = normalized.get("collegeId");
        if (isEmptyValue(raw)) {
            return;
        }
        // 非数字或非正数一律视为非法部门
        Long deptId = parseLongOrNull(raw);
        if (deptId == null || deptId <= 0) {
            throw new ServiceException("承担部门不合法");
        }
        // 部门必须来自系统启用用户的真实部门目录
        Map<Long, String> directory = loadDeptDirectory();
        if (!directory.containsKey(deptId)) {
            throw new ServiceException("承担部门不存在");
        }
        // 统一存字符串，前端下拉 value 与 formData 保持一致
        normalized.put("collegeId", String.valueOf(deptId));
    }

    /**
     * 从系统用户服务加载真实部门目录（deptId -> deptName）。
     */
    private Map<Long, String> loadDeptDirectory() {
        R<List<SysUserVO>> response;
        try {
            // 只查启用用户，与审批人员/部门下拉使用同一口径
            SysUserDTO query = new SysUserDTO();
            query.setStatus("0");
            response = userFeignService.listOfInner(query, SecurityConstants.INNER);
        } catch (Exception e) {
            log.warn("[项目申报] 查询部门目录失败", e);
            throw new ServiceException("获取部门信息失败：用户服务暂时不可用，请稍后重试");
        }
        // 服务不可用或返回失败时明确报错，避免空目录导致误判部门不存在
        if (response == null || response.getCode() != R.SUCCESS || response.getData() == null) {
            throw new ServiceException("获取部门信息失败：用户服务暂时不可用，请稍后重试");
        }
        Map<Long, String> directory = new LinkedHashMap<>();
        for (SysUserVO user : response.getData()) {
            // 只收集部门 id 与名称完整的启用用户
            if (user == null || user.getDeptId() == null
                    || user.getDept() == null || StringUtils.isBlank(user.getDept().getDeptName())) {
                continue;
            }
            directory.putIfAbsent(user.getDeptId(), user.getDept().getDeptName().trim());
        }
        return directory;
    }

    /**
     * 收集 upload 字段文件与旧附件参数，供附件绑定使用。
     */
    private void collectUploadFiles(Map<String, Object> normalized,
                                    List<FormFieldDTO> schema,
                                    String legacyAttachmentIds,
                                    ApplyFormContext context) {
        Set<String> allIds = new LinkedHashSet<>();
        // 先保留旧 attachmentIds 参数，兼容原附件接口
        allIds.addAll(splitIds(legacyAttachmentIds));
        for (FormFieldDTO field : schema) {
            if (field == null || !"upload".equals(field.getType()) || StringUtils.isBlank(field.getKey())) {
                continue;
            }
            Object value = normalized.get(field.getKey());
            if (!(value instanceof Collection)) {
                continue;
            }
            List<String> fieldIds = new ArrayList<>();
            for (Object item : (Collection<?>) value) {
                if (isEmptyValue(item)) {
                    continue;
                }
                String id = String.valueOf(item).trim();
                fieldIds.add(id);
                allIds.add(id);
            }
            if (!fieldIds.isEmpty()) {
                context.getUploadFieldFiles().put(field.getKey(), fieldIds);
            }
        }
        context.setAttachmentIds(allIds.isEmpty() ? null : String.join(",", allIds));
    }

    /**
     * 解析列表标题，未传时按类型策略生成。
     */
    private String resolveTitle(String inputTitle, ProjectApply existing,
                                ApprovalTypeVO type, ApplyFormContext context) {
        // 用户手填标题优先
        String title = trimToNull(inputTitle);
        if (title != null) {
            return title.length() > 200 ? title.substring(0, 200) : title;
        }
        // 项目申报用项目名，预算申报用项目名+预算申报
        if (FLOW_PROJECT_APPLY.equals(context.getFlowKey())) {
            return StringUtils.isNotBlank(context.getProjectName())
                    ? context.getProjectName() : "未命名项目申报";
        }
        if (FLOW_BUDGET_APPLY.equals(context.getFlowKey())) {
            return StringUtils.isNotBlank(context.getBizProjectName())
                    ? context.getBizProjectName() + "预算申报" : "预算申报";
        }
        // 自建类型用类型名称生成默认标题，修改时保留已有标题
        if (existing != null && StringUtils.isNotBlank(existing.getTitle())) {
            return existing.getTitle();
        }
        String typeName = StringUtils.isNotBlank(type.getFlowName()) ? type.getFlowName() : context.getFlowKey();
        return typeName + "申报";
    }

    /**
     * 取保存时的表单快照，没有快照时退回当前配置。
     */
    private List<FormFieldDTO> readSnapshotSchema(ProjectApply apply, ApprovalTypeVO type) {
        // 有快照按快照校验，保住用户填表时看到的字段
        if (StringUtils.isNotBlank(apply.getFormSchemaSnapshot())) {
            return formSchemaCodec.readSchema(apply.getFormSchemaSnapshot());
        }
        return safeSchema(type.getFormSchema());
    }

    /**
     * 判断是否为预算申报。
     */
    private boolean isBudgetType(String flowKey, String postAction) {
        return FLOW_BUDGET_APPLY.equals(flowKey) || POST_ACTION_UPDATE_BUDGET.equals(postAction);
    }

    private String configString(Map<String, Object> config, String key, String fallback) {
        // 配置缺省时用默认字段名
        if (config == null || config.get(key) == null) {
            return fallback;
        }
        String value = String.valueOf(config.get(key)).trim();
        return value.isEmpty() ? fallback : value;
    }

    private List<FormFieldDTO> safeSchema(List<FormFieldDTO> schema) {
        return schema == null ? new ArrayList<>() : schema;
    }

    private String fieldName(FormFieldDTO field) {
        // 字段标签优先，没有 label 时用 key
        return StringUtils.isNotBlank(field.getLabel()) ? field.getLabel() : field.getKey();
    }

    private boolean optionContains(List<FormOptionDTO> options, String value) {
        // 没有选项配置时无法匹配
        if (options == null || options.isEmpty()) {
            return false;
        }
        for (FormOptionDTO option : options) {
            if (option != null && option.getValue() != null && value.equals(String.valueOf(option.getValue()))) {
                return true;
            }
        }
        return false;
    }

    private String optionLabel(List<FormFieldDTO> schema, String key, String value) {
        // 没有值时不查选项
        if (value == null || schema == null) {
            return null;
        }
        for (FormFieldDTO field : schema) {
            // 找到对应字段后按 value 匹配 label
            if (field != null && key.equals(field.getKey()) && field.getOptions() != null) {
                for (FormOptionDTO option : field.getOptions()) {
                    if (option != null && option.getValue() != null
                            && value.equals(String.valueOf(option.getValue()))) {
                        return option.getLabel();
                    }
                }
            }
        }
        return null;
    }

    private boolean isEmptyValue(Object value) {
        // null、空串、空集合、空 Map 都视为未填写
        if (value == null) {
            return true;
        }
        if (value instanceof CharSequence) {
            return value.toString().trim().isEmpty();
        }
        if (value instanceof Collection) {
            return ((Collection<?>) value).isEmpty();
        }
        if (value instanceof Map) {
            return ((Map<?, ?>) value).isEmpty();
        }
        return false;
    }

    private String trimToNull(String value) {
        // 空白字符串统一转 null
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String str(Object value) {
        return value == null ? null : String.valueOf(value).trim();
    }

    private void putIfNotBlank(Map<String, Object> data, String key, String value) {
        // 有值才回填，空字段留给前端显示占位
        if (StringUtils.isNotBlank(value)) {
            data.put(key, value);
        }
    }

    private BigDecimal parseBigDecimal(Object value, String label) {
        // 空值不落数值列
        if (isEmptyValue(value)) {
            return null;
        }
        try {
            return new BigDecimal(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            throw new ServiceException(label + "必须是数字");
        }
    }

    private Long parseLongOrNull(Object value) {
        // 空值返回 null，非数字由调用方按场景处理
        if (isEmptyValue(value)) {
            return null;
        }
        try {
            return Long.valueOf(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Long parseUserId(Object value) {
        // 人员 id 必须是纯数字
        try {
            return Long.valueOf(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Date parseDate(String text, String label) {
        // 严格按 yyyy-MM-dd 解析，避免 2026-13-40 被宽松模式吞掉
        SimpleDateFormat format = new SimpleDateFormat(DATE_PATTERN);
        format.setLenient(false);
        try {
            return format.parse(text);
        } catch (ParseException e) {
            throw new ServiceException(label + "日期格式应为 yyyy-MM-dd");
        }
    }

    private Date parseDateOrNull(String text) {
        // 可选日期为空时返回 null
        if (StringUtils.isBlank(text)) {
            return null;
        }
        return parseDate(text, "日期");
    }

    private String formatDate(Date date) {
        // 回填旧数据时保持与前端一致的日期格式
        return new SimpleDateFormat(DATE_PATTERN).format(date);
    }

    private List<String> splitIds(String raw) {
        // 空串不产生附件 id
        if (StringUtils.isBlank(raw)) {
            return Collections.emptyList();
        }
        List<String> ids = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String part : raw.split(",")) {
            String id = part.trim();
            // 去重并保持原顺序
            if (!id.isEmpty() && seen.add(id)) {
                ids.add(id);
            }
        }
        return ids;
    }

    }