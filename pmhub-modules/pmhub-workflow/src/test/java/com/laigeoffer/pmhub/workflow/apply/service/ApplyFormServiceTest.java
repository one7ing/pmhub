package com.laigeoffer.pmhub.workflow.apply.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.laigeoffer.pmhub.api.system.UserFeignService;
import com.laigeoffer.pmhub.api.system.domain.dto.SysUserDTO;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysDept;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysUser;
import com.laigeoffer.pmhub.base.core.core.domain.vo.SysUserVO;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.workflow.apply.domain.ProjectApply;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApplySaveDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.FormFieldDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.FormOptionDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApprovalTypeVO;
import com.laigeoffer.pmhub.workflow.apply.remote.ProjectFeignService;
import com.laigeoffer.pmhub.workflow.apply.remote.dto.ProjectBriefVO;
import com.laigeoffer.pmhub.workflow.apply.support.ApplyFormContext;
import com.laigeoffer.pmhub.workflow.apply.support.FormSchemaCodec;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * 通用表单服务测试：项目申报字段映射、预算校验、保存/提交校验差异、历史草稿与附件收集。
 */
@ExtendWith(MockitoExtension.class)
class ApplyFormServiceTest {

    @Mock
    private IApprovalFlowService approvalFlowService;

    @Mock
    private ProjectFeignService projectFeignService;

    @Mock
    private UserFeignService userFeignService;

    private FormSchemaCodec codec;
    private ApplyFormService service;
    private LoginUser loginUser;

    @BeforeEach
    void setUp() {
        codec = new FormSchemaCodec(new ObjectMapper());
        service = new ApplyFormService(approvalFlowService, codec, projectFeignService, userFeignService);
        loginUser = new LoginUser();
        loginUser.setUserId(2L);
        loginUser.setUsername("zhouyuwei");
        loginUser.setNickName("周雨薇");
        loginUser.setDeptId(101L);
        SysUser user = new SysUser();
        user.setNickName("周雨薇");
        SysDept dept = new SysDept();
        dept.setDeptName("综合管理部");
        user.setDept(dept);
        loginUser.setUser(user);
        // 多数项目申报用例都会读取真实部门目录，默认返回两个部门
        lenient().when(userFeignService.listOfInner(any(SysUserDTO.class), anyString()))
                .thenReturn(R.ok(Arrays.asList(deptUser(101L, "综合管理部"), deptUser(102L, "产品中心"))));
    }

    private SysUserVO deptUser(Long deptId, String deptName) {
        SysUserVO vo = new SysUserVO();
        vo.setUserId(deptId);
        vo.setDeptId(deptId);
        SysDept dept = new SysDept();
        dept.setDeptId(deptId);
        dept.setDeptName(deptName);
        vo.setDept(dept);
        return vo;
    }

    @Test
    void saveProjectApplyMapsLegacyColumnsAndCollectsUploads() {
        lenient().when(approvalFlowService.getType("PROJECT_APPLY")).thenReturn(projectType());
        Map<String, Object> formData = new LinkedHashMap<>();
        formData.put("projectName", "智慧审批项目");
        formData.put("collegeId", "102");
        formData.put("budget", "12000.50");
        formData.put("beginTime", "2026-12-23");
        formData.put("endTime", "2027-06-30");
        formData.put("description", "项目简介");
        formData.put("attachments", Arrays.asList("f1", "f2"));
        ApplySaveDTO dto = new ApplySaveDTO();
        dto.setTypeCode("PROJECT_APPLY");
        dto.setFormData(formData);

        ApplyFormContext ctx = service.prepareForSave(dto, null, loginUser);

        assertEquals("PROJECT_APPLY", ctx.getFlowKey());
        assertEquals("项目申报审批流", ctx.getTypeName());
        assertEquals("智慧审批项目", ctx.getProjectName());
        assertEquals(102L, ctx.getCollegeId());
        assertEquals("产品中心", ctx.getCollegeName());
        assertEquals(new BigDecimal("12000.50"), ctx.getBudget());
        assertNotNull(ctx.getBeginTime());
        assertEquals("2027-06-30", new java.text.SimpleDateFormat("yyyy-MM-dd").format(ctx.getEndTime()));
        assertEquals("f1,f2", ctx.getAttachmentIds());
        assertEquals(Arrays.asList("f1", "f2"), ctx.getUploadFieldFiles().get("attachments"));
        assertEquals("智慧审批项目", ctx.getTitle());
        assertNotNull(ctx.getFormDataJson());
        assertNotNull(ctx.getFormSchemaSnapshot());
        // 负责人由创建草稿时写入登录人，不进入表单数据
        assertNull(ctx.getFormData().get("leaderId"));
        assertNull(ctx.getFormData().get("category"));
        assertNull(ctx.getFormData().get("advisorId"));
    }

    @Test
    void saveProjectApplyRejectsUnknownAndInvalidDept() {
        when(approvalFlowService.getType("PROJECT_APPLY")).thenReturn(projectType());
        ApplySaveDTO dto = new ApplySaveDTO();
        dto.setTypeCode("PROJECT_APPLY");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("projectName", "项目A");
        data.put("collegeId", "999");
        dto.setFormData(data);
        ServiceException badDept = assertThrows(ServiceException.class,
                () -> service.prepareForSave(dto, null, loginUser));
        assertTrue(badDept.getMessage().contains("承担部门不存在"));

        data.put("collegeId", "101");
        data.put("category", "研发项目");
        ServiceException unknown = assertThrows(ServiceException.class,
                () -> service.prepareForSave(dto, null, loginUser));
        assertTrue(unknown.getMessage().contains("未知字段：category"));
    }

    @Test
    void deptDirectoryRemoteFailureGivesClearMessage() {
        when(approvalFlowService.getType("PROJECT_APPLY")).thenReturn(projectType());
        when(userFeignService.listOfInner(any(SysUserDTO.class), anyString())).thenReturn(R.fail(500, "系统服务不可用"));
        ApplySaveDTO dto = new ApplySaveDTO();
        dto.setTypeCode("PROJECT_APPLY");
        dto.setFormData(mapOf("projectName", "项目A", "collegeId", "101"));
        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.prepareForSave(dto, null, loginUser));
        assertTrue(ex.getMessage().contains("获取部门信息失败"));
    }

    @Test
    void saveDraftAllowsMissingRequiredFieldsButRejectsUnknownField() {
        lenient().when(approvalFlowService.getType("PROJECT_APPLY")).thenReturn(projectType());
        ApplySaveDTO dto = new ApplySaveDTO();
        dto.setTypeCode("PROJECT_APPLY");
        dto.setFormData(new LinkedHashMap<>());

        ServiceException noName = assertThrows(ServiceException.class,
                () -> service.prepareForSave(dto, null, loginUser));
        assertTrue(noName.getMessage().contains("项目名称不能为空"));

        dto.setFormData(new LinkedHashMap<>(Collections.singletonMap("projectName", "项目A")));
        ApplyFormContext ctx = service.prepareForSave(dto, null, loginUser);
        assertEquals("项目A", ctx.getTitle());

        dto.setFormData(mapOf("projectName", "项目A", "unknownKey", "x"));
        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.prepareForSave(dto, null, loginUser));
        assertTrue(ex.getMessage().contains("未知字段"));
    }

    @Test
    void projectDraftAndSubmitRejectInvalidBudgetAndDateOrder() {
        lenient().when(approvalFlowService.getType("PROJECT_APPLY")).thenReturn(projectType());
        ApplySaveDTO dto = new ApplySaveDTO();
        dto.setTypeCode("PROJECT_APPLY");
        dto.setFormData(mapOf("projectName", "项目A", "budget", "0"));
        ServiceException zero = assertThrows(ServiceException.class,
                () -> service.prepareForSave(dto, null, loginUser));
        assertTrue(zero.getMessage().contains("大于 0"));

        dto.setFormData(mapOf("projectName", "项目A", "budget", "10.123"));
        ServiceException scale = assertThrows(ServiceException.class,
                () -> service.prepareForSave(dto, null, loginUser));
        assertTrue(scale.getMessage().contains("两位小数"));

        dto.setFormData(mapOf("projectName", "项目A", "beginTime", "2026-12-23", "endTime", "2026-12-20"));
        ServiceException date = assertThrows(ServiceException.class,
                () -> service.prepareForSave(dto, null, loginUser));
        assertTrue(date.getMessage().contains("不能早于"));

        // 提交阶段同样拦截非法经费与倒序日期
        ProjectApply apply = new ProjectApply();
        apply.setTypeCode("PROJECT_APPLY");
        apply.setFormSchemaSnapshot(codec.writeSchema(projectType().getFormSchema()));
        apply.setFormData(codec.writeFormData(mapOf(
                "projectName", "项目A", "collegeId", "101", "budget", "-5",
                "beginTime", "2026-12-23", "endTime", "2026-12-24")));
        ServiceException submitBudget = assertThrows(ServiceException.class, () -> service.validateForSubmit(apply));
        assertTrue(submitBudget.getMessage().contains("大于 0"));

        apply.setFormData(codec.writeFormData(mapOf(
                "projectName", "项目A", "collegeId", "101", "budget", "100",
                "beginTime", "2026-12-23", "endTime", "2026-12-20")));
        ServiceException submitDate = assertThrows(ServiceException.class, () -> service.validateForSubmit(apply));
        assertTrue(submitDate.getMessage().contains("不能早于"));
    }

    @Test
    void saveBudgetApplyValidatesProjectAndAmount() {
        when(approvalFlowService.getType("BUDGET_APPLY")).thenReturn(budgetType());
        ProjectBriefVO brief = new ProjectBriefVO();
        brief.setId("P001");
        brief.setProjectName("智慧审批项目");
        brief.setBudget(new BigDecimal("50000"));
        when(projectFeignService.getProjectBrief(org.mockito.ArgumentMatchers.eq("P001"),
                anyString())).thenReturn(R.ok("操作成功", brief));

        ApplySaveDTO dto = new ApplySaveDTO();
        dto.setTypeCode("BUDGET_APPLY");
        Map<String, Object> formData = new LinkedHashMap<>();
        formData.put("projectId", "P001");
        formData.put("projectName", "前端传的项目名");
        formData.put("amount", "100.50");
        formData.put("reason", "追加采购");
        dto.setFormData(formData);

        ApplyFormContext ctx = service.prepareForSave(dto, null, loginUser);

        assertEquals("P001", ctx.getBizProjectId());
        assertEquals("智慧审批项目", ctx.getBizProjectName());
        assertEquals("智慧审批项目", ctx.getFormData().get("projectName"));
        assertEquals("100.50", ctx.getFormData().get("amount"));
        assertEquals("智慧审批项目预算申报", ctx.getTitle());
    }

    @Test
    void saveBudgetApplyRejectsInvalidAmountAndMissingProject() {
        when(approvalFlowService.getType("BUDGET_APPLY")).thenReturn(budgetType());
        ApplySaveDTO dto = new ApplySaveDTO();
        dto.setTypeCode("BUDGET_APPLY");
        dto.setFormData(new LinkedHashMap<>());
        ServiceException missing = assertThrows(ServiceException.class,
                () -> service.prepareForSave(dto, null, loginUser));
        assertTrue(missing.getMessage().contains("关联项目"));

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("projectId", "P001");
        data.put("amount", "10.123");
        dto.setFormData(data);
        ServiceException scale = assertThrows(ServiceException.class,
                () -> service.prepareForSave(dto, null, loginUser));
        assertTrue(scale.getMessage().contains("两位小数"));

        data.put("amount", "0");
        ServiceException zero = assertThrows(ServiceException.class,
                () -> service.prepareForSave(dto, null, loginUser));
        assertTrue(zero.getMessage().contains("大于 0"));
    }

    @Test
    void budgetAmountWithThreeDecimalsRejectedOnSubmit() {
        when(approvalFlowService.getType("BUDGET_APPLY")).thenReturn(budgetType());
        ProjectApply apply = budgetApply();
        apply.setFormSchemaSnapshot(codec.writeSchema(budgetType().getFormSchema()));
        apply.setFormData(codec.writeFormData(mapOf("projectId", "P001", "amount", "1.234")));

        assertThrows(ServiceException.class, () -> service.validateForSubmit(apply));
    }

    @Test
    void submitStrictValidationRejectsMissingRequiredAndInvalidOption() {
        when(approvalFlowService.getType("PROJECT_APPLY")).thenReturn(projectType());
        ProjectApply apply = new ProjectApply();
        apply.setTypeCode("PROJECT_APPLY");
        apply.setFormSchemaSnapshot(codec.writeSchema(projectType().getFormSchema()));
        apply.setFormData(codec.writeFormData(Collections.singletonMap("projectName", "项目A")));

        ServiceException missing = assertThrows(ServiceException.class, () -> service.validateForSubmit(apply));
        assertTrue(missing.getMessage().contains("承担部门"));

        apply.setFormData(codec.writeFormData(mapOf(
                "projectName", "项目A",
                "collegeId", "999",
                "budget", "1000",
                "beginTime", "2026-12-23",
                "endTime", "2027-01-23")));
        ServiceException dept = assertThrows(ServiceException.class, () -> service.validateForSubmit(apply));
        assertTrue(dept.getMessage().contains("承担部门不存在"));

        // 部门合法后，再验证缺经费等其他必填项会被严格校验拦截
        apply.setFormData(codec.writeFormData(mapOf(
                "projectName", "项目A",
                "collegeId", "101",
                "beginTime", "2026-12-23",
                "endTime", "2027-01-23")));
        ServiceException missingBudget = assertThrows(ServiceException.class, () -> service.validateForSubmit(apply));
        assertTrue(missingBudget.getMessage().contains("申请经费"));
    }

    @Test
    void submitStrictValidationPassesCompleteProjectApply() {
        when(approvalFlowService.getType("PROJECT_APPLY")).thenReturn(projectType());
        ProjectApply apply = new ProjectApply();
        apply.setTypeCode("PROJECT_APPLY");
        apply.setFormSchemaSnapshot(codec.writeSchema(projectType().getFormSchema()));
        apply.setFormData(codec.writeFormData(mapOf(
                "projectName", "项目A",
                "collegeId", "101",
                "budget", "1000",
                "beginTime", "2026-12-23",
                "endTime", "2027-01-23",
                "attachments", Collections.singletonList("f1"))));

        service.validateForSubmit(apply);
        // 到达这里说明完整表单通过严格校验
        assertEquals("PROJECT_APPLY", apply.getTypeCode());
    }

    @Test
    void historicalDraftWithoutFormDataIsBackfilledFromLegacyColumns() {
        ProjectApply apply = new ProjectApply();
        apply.setId("a1");
        apply.setTypeCode("PROJECT_APPLY");
        apply.setProjectName("老项目");
        apply.setBudget(new BigDecimal("3000"));
        apply.setAttachmentIds("f1,f2");
        Map<String, Object> data = service.readApplyFormData(apply);
        assertEquals("老项目", data.get("projectName"));
        assertEquals(new BigDecimal("3000"), data.get("budget"));
        assertEquals(Arrays.asList("f1", "f2"), data.get("attachments"));
        assertNull(data.get("description"));
        assertNull(data.get("category"));
        assertNull(data.get("advisorId"));
    }

    @Test
    void scheduleForUsesSnapshotOrCurrentTypeFallback() {
        ProjectApply apply = new ProjectApply();
        apply.setTypeCode("PROJECT_APPLY");
        when(approvalFlowService.getType("PROJECT_APPLY")).thenReturn(projectType());
        List<FormFieldDTO> schema = service.schemaFor(apply);
        assertEquals(7, schema.size());

        apply.setFormSchemaSnapshot(codec.writeSchema(Collections.singletonList(field("title", "标题", "input"))));
        List<FormFieldDTO> snapshot = service.schemaFor(apply);
        assertEquals(1, snapshot.size());
        assertEquals("title", snapshot.get(0).getKey());
    }

    @Test
    void disabledTypeRejected() {
        ApprovalTypeVO type = projectType();
        type.setStatus(1);
        when(approvalFlowService.getType("PROJECT_APPLY")).thenReturn(type);
        ApplySaveDTO dto = new ApplySaveDTO();
        dto.setTypeCode("PROJECT_APPLY");
        dto.setFormData(Collections.emptyMap());
        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.prepareForSave(dto, null, loginUser));
        assertTrue(ex.getMessage().contains("不存在或已停用"));
    }

    @Test
    void projectBriefRemoteFailureGivesClearMessage() {
        when(approvalFlowService.getType("BUDGET_APPLY")).thenReturn(budgetType());
        when(projectFeignService.getProjectBrief(anyString(), anyString())).thenReturn(R.fail(500, "查询项目失败"));
        ApplySaveDTO dto = new ApplySaveDTO();
        dto.setTypeCode("BUDGET_APPLY");
        dto.setFormData(mapOf("projectId", "P001", "amount", "10"));
        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.prepareForSave(dto, null, loginUser));
        assertTrue(ex.getMessage().contains("查询项目失败"));
    }

    @Test
    void dateRangeAndMultiSelectValidation() {
        ApprovalTypeVO type = new ApprovalTypeVO();
        type.setFlowKey("CUSTOM");
        type.setFlowName("自定义");
        type.setStatus(0);
        List<FormFieldDTO> fields = new ArrayList<>();
        fields.add(field("period", "周期", "dateRange"));
        FormFieldDTO multi = field("tags", "标签", "multiSelect");
        multi.setOptions(Arrays.asList(option("A", "A"), option("B", "B")));
        fields.add(multi);
        type.setFormSchema(fields);
        when(approvalFlowService.getType("CUSTOM")).thenReturn(type);

        ApplySaveDTO dto = new ApplySaveDTO();
        dto.setTypeCode("CUSTOM");
        dto.setFormData(mapOf("period", Arrays.asList("2026-12-23", "2026-12-20")));
        ServiceException order = assertThrows(ServiceException.class,
                () -> service.prepareForSave(dto, null, loginUser));
        assertTrue(order.getMessage().contains("不能早于"));

        // 保存宽松阶段只校验基本格式，多选值先按数组保留
        dto.setFormData(mapOf("period", Arrays.asList("2026-12-20", "2026-12-23"), "tags", Arrays.asList("A", "C")));
        ApplyFormContext saved = service.prepareForSave(dto, null, loginUser);
        assertEquals(Arrays.asList("A", "C"), saved.getFormData().get("tags"));

        // 提交严格阶段再按选项白名单校验
        ProjectApply apply = new ProjectApply();
        apply.setTypeCode("CUSTOM");
        apply.setFormSchemaSnapshot(codec.writeSchema(fields));
        apply.setFormData(codec.writeFormData(dto.getFormData()));
        ServiceException option = assertThrows(ServiceException.class, () -> service.validateForSubmit(apply));
        assertTrue(option.getMessage().contains("选项不合法"));
    }

    private ApprovalTypeVO projectType() {
        ApprovalTypeVO type = new ApprovalTypeVO();
        type.setFlowKey("PROJECT_APPLY");
        type.setFlowName("项目申报审批流");
        type.setStatus(0);
        type.setPostAction("CREATE_PROJECT");
        List<FormFieldDTO> fields = new ArrayList<>();
        FormFieldDTO name = field("projectName", "项目名称", "input");
        name.setRequired(true);
        fields.add(name);
        FormFieldDTO college = field("collegeId", "承担部门", "select");
        college.setRequired(true);
        college.setOptionSource("DEPT");
        fields.add(college);
        FormFieldDTO budget = field("budget", "申请经费", "number");
        budget.setRequired(true);
        fields.add(budget);
        FormFieldDTO begin = field("beginTime", "计划开始日期", "date");
        begin.setRequired(true);
        fields.add(begin);
        FormFieldDTO end = field("endTime", "计划结束日期", "date");
        end.setRequired(true);
        fields.add(end);
        fields.add(field("description", "项目简介", "textarea"));
        fields.add(field("attachments", "申报材料", "upload"));
        type.setFormSchema(fields);
        return type;
    }

    private ApprovalTypeVO budgetType() {
        ApprovalTypeVO type = new ApprovalTypeVO();
        type.setFlowKey("BUDGET_APPLY");
        type.setFlowName("预算申报审批流");
        type.setStatus(0);
        type.setPostAction("UPDATE_PROJECT_BUDGET");
        Map<String, Object> config = new HashMap<>();
        config.put("projectField", "projectId");
        config.put("amountField", "amount");
        type.setPostConfig(config);
        List<FormFieldDTO> fields = new ArrayList<>();
        FormFieldDTO projectId = field("projectId", "关联项目", "select");
        projectId.setRequired(true);
        projectId.setOptionSource("PROJECT");
        fields.add(projectId);
        FormFieldDTO projectName = field("projectName", "项目名称", "input");
        fields.add(projectName);
        FormFieldDTO amount = field("amount", "预算金额", "number");
        amount.setRequired(true);
        fields.add(amount);
        fields.add(field("reason", "预算说明", "textarea"));
        fields.add(field("attachments", "佐证材料", "upload"));
        type.setFormSchema(fields);
        return type;
    }

    private ProjectApply budgetApply() {
        ProjectApply apply = new ProjectApply();
        apply.setId("b1");
        apply.setTypeCode("BUDGET_APPLY");
        apply.setBizProjectId("P001");
        apply.setBizProjectName("智慧审批项目");
        return apply;
    }

    private FormFieldDTO field(String key, String label, String type) {
        FormFieldDTO field = new FormFieldDTO();
        field.setKey(key);
        field.setLabel(label);
        field.setType(type);
        return field;
    }

    private FormOptionDTO option(String value, String label) {
        FormOptionDTO option = new FormOptionDTO();
        option.setValue(value);
        option.setLabel(label);
        return option;
    }

    private Map<String, Object> mapOf(Object... values) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            map.put(String.valueOf(values[i]), values[i + 1]);
        }
        return map;
    }
}