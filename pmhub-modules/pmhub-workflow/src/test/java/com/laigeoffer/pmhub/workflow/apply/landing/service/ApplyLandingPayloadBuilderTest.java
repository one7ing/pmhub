package com.laigeoffer.pmhub.workflow.apply.landing.service;

import com.laigeoffer.pmhub.workflow.apply.domain.ProjectApply;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApprovalTypeVO;
import com.laigeoffer.pmhub.workflow.apply.support.FormSchemaCodec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.when;

/**
 * 落地业务快照组装测试。
 */
@ExtendWith(MockitoExtension.class)
class ApplyLandingPayloadBuilderTest {

    @Mock
    private FormSchemaCodec formSchemaCodec;

    @InjectMocks
    private ApplyLandingPayloadBuilder payloadBuilder;

    /**
     * 预算申报没有 projectName 时，快照标题应优先取申报单 title。
     */
    @Test
    void buildBudgetPayloadShouldUseApplyTitleWhenProjectNameBlank() {
        // 构造预算申报单：title 有值，projectName 为空
        ProjectApply apply = new ProjectApply();
        apply.setId("apply-1");
        apply.setApplyNo("SB001");
        apply.setTypeCode("BUDGET_APPLY");
        apply.setTitle("阶段5全链路验证预算申报");
        apply.setBizProjectName("阶段5全链路验证项目");
        apply.setFormData("{}");
        ApprovalTypeVO type = new ApprovalTypeVO();
        type.setPostAction("UPDATE_PROJECT_BUDGET");
        when(formSchemaCodec.readFormData("{}")).thenReturn(Map.of("projectId", "p-1", "amount", "2000"));

        // 组装快照
        Map<String, Object> payload = payloadBuilder.build(apply, type);

        // 根节点标题应为申报单标题，而不是空字符串
        assertNotNull(payload);
        assertEquals("阶段5全链路验证预算申报", payload.get("title"));
    }

    /**
     * 标题兜底：title、projectName 都为空时取关联项目名。
     */
    @Test
    void buildBudgetPayloadShouldFallbackToBizProjectName() {
        ProjectApply apply = new ProjectApply();
        apply.setId("apply-2");
        apply.setApplyNo("SB002");
        apply.setTypeCode("BUDGET_APPLY");
        apply.setBizProjectName("关联项目名");
        apply.setFormData("{}");
        ApprovalTypeVO type = new ApprovalTypeVO();
        type.setPostAction("UPDATE_PROJECT_BUDGET");
        when(formSchemaCodec.readFormData("{}")).thenReturn(Map.of("projectId", "p-1", "amount", "100"));

        Map<String, Object> payload = payloadBuilder.build(apply, type);

        assertNotNull(payload);
        assertEquals("关联项目名", payload.get("title"));
    }
}