package com.laigeoffer.pmhub.project.service.impl;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.project.domain.TcCase;
import com.laigeoffer.pmhub.project.domain.TcCasePropertyValue;
import com.laigeoffer.pmhub.project.domain.TcCaseStep;
import com.laigeoffer.pmhub.project.domain.TcLibrary;
import com.laigeoffer.pmhub.project.domain.TcModule;
import com.laigeoffer.pmhub.project.domain.dto.TestCaseBatchDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestCaseSaveDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestStepDTO;
import com.laigeoffer.pmhub.project.mapper.TcCaseMapper;
import com.laigeoffer.pmhub.project.mapper.TcCasePropertyValueMapper;
import com.laigeoffer.pmhub.project.mapper.TcCaseStepMapper;
import com.laigeoffer.pmhub.project.mapper.TcModuleMapper;
import com.laigeoffer.pmhub.project.mapper.TcPlanCaseMapper;
import com.laigeoffer.pmhub.project.mapper.TcPlanMapper;
import com.laigeoffer.pmhub.project.service.test.TestAccessGuard;
import com.laigeoffer.pmhub.project.service.test.TestCasePropertyService;
import com.laigeoffer.pmhub.project.service.test.TestConstants;
import com.laigeoffer.pmhub.project.service.test.TestLibraryService;
import com.laigeoffer.pmhub.project.service.test.TestWorkItemLinkService;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link TestCaseServiceImpl} 用例保存、编号冲突重试、软删、批量与依赖异常测试。
 */
@ExtendWith(MockitoExtension.class)
class TestCaseServiceImplTest {

    @Mock
    private TcCaseMapper caseMapper;
    @Mock
    private TcCaseStepMapper stepMapper;
    @Mock
    private TcModuleMapper moduleMapper;
    @Mock
    private TcCasePropertyValueMapper valueMapper;
    @Mock
    private TcPlanMapper planMapper;
    @Mock
    private TcPlanCaseMapper planCaseMapper;
    @Mock
    private TestLibraryService libraryService;
    @Mock
    private TestCasePropertyService propertyService;
    @Mock
    private TestWorkItemLinkService linkService;
    @Mock
    private TestAccessGuard accessGuard;

    @InjectMocks
    private TestCaseServiceImpl service;

    @BeforeAll
    static void initMybatisTableInfo() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        assistant.setCurrentNamespace("com.laigeoffer.pmhub.project.mapper.TcCaseMapper");
        TableInfoHelper.initTableInfo(assistant, TcCase.class);
        TableInfoHelper.initTableInfo(assistant, TcCaseStep.class);
        TableInfoHelper.initTableInfo(assistant, TcCasePropertyValue.class);
        TableInfoHelper.initTableInfo(assistant, TcModule.class);
    }

    @BeforeEach
    void setUp() {
        // 默认属性配置为空，具体用例按需覆盖
        org.mockito.Mockito.lenient().when(propertyService.propertiesOfConfig(any())).thenReturn(Collections.emptyList());
    }

    @Test
    void saveCase_nullDto_shouldThrow() {
        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveCase(null));
        assertEquals("用例信息不能为空", ex.getMessage());
    }

    @Test
    void saveCase_missingLibrary_shouldThrow() {
        TestCaseSaveDTO dto = new TestCaseSaveDTO();
        dto.setTitle("登录");
        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveCase(dto));
        assertEquals("所属用例库不能为空", ex.getMessage());
    }

    @Test
    void saveCase_blankTitle_shouldThrowAfterPermissionCheck() {
        stubCreatingBasics();
        TestCaseSaveDTO dto = baseDto();
        dto.setTitle("   ");

        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveCase(dto));
        assertEquals("用例名称不能为空", ex.getMessage());
        verify(caseMapper, never()).insert(any(TcCase.class));
    }

    @Test
    void saveCase_invalidPriority_shouldThrow() {
        stubCreatingBasics();
        TestCaseSaveDTO dto = baseDto();
        dto.setPriority("P9");

        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveCase(dto));
        assertTrue(ex.getMessage().contains("优先级"));
    }

    @Test
    void saveCase_invalidCaseType_shouldThrow() {
        stubCreatingBasics();
        TestCaseSaveDTO dto = baseDto();
        dto.setCaseType("UNKNOWN");

        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveCase(dto));
        assertTrue(ex.getMessage().contains("用例类型"));
    }

    @Test
    void saveCase_stepsOverLimit_shouldThrow() {
        stubCreatingBasics();
        TestCaseSaveDTO dto = baseDto();
        List<TestStepDTO> steps = new ArrayList<>();
        for (int i = 0; i < 201; i++) {
            TestStepDTO step = new TestStepDTO();
            step.setAction("步骤" + i);
            step.setExpected("结果" + i);
            steps.add(step);
        }
        dto.setSteps(steps);

        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveCase(dto));
        assertTrue(ex.getMessage().contains("不能超过 200 步"));
        verify(caseMapper, never()).insert(any(TcCase.class));
    }

    @Test
    void saveCase_dependencyException_shouldPropagate() {
        when(libraryService.requireLibrary("lib-missing"))
                .thenThrow(new ServiceException("用例库不存在或已删除"));
        TestCaseSaveDTO dto = new TestCaseSaveDTO();
        dto.setLibraryId("lib-missing");
        dto.setTitle("登录");

        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveCase(dto));
        assertEquals("用例库不存在或已删除", ex.getMessage());
    }

    @Test
    void saveCase_valid_shouldInsertCaseWithNumberStepsAndLinks() {
        stubCreatingBasics();
        when(caseMapper.selectList(any())).thenReturn(Collections.emptyList());
        doAnswer(inv -> {
            TcCase entity = inv.getArgument(0);
            entity.setId("case1");
            return 1;
        }).when(caseMapper).insert(any(TcCase.class));
        TestCaseSaveDTO dto = baseDto();
        TestStepDTO step = new TestStepDTO();
        step.setAction("输入账号密码");
        step.setExpected("进入首页");
        dto.setSteps(List.of(step));
        dto.setWorkItemIds(List.of("wi1"));

        Map<String, Object> result = service.saveCase(dto);

        assertEquals("case1", result.get("id"));
        assertEquals("TC-001", result.get("caseNo"));
        ArgumentCaptor<TcCase> caseCaptor = ArgumentCaptor.forClass(TcCase.class);
        verify(caseMapper).insert(caseCaptor.capture());
        TcCase saved = caseCaptor.getValue();
        assertEquals("登录测试", saved.getTitle());
        assertEquals("P2", saved.getPriority());
        assertEquals("FUNC", saved.getCaseType());
        assertEquals(1, saved.getEnabled());
        assertEquals(0, saved.getDeleted());
        assertEquals(7L, saved.getMaintainerId());
        assertEquals("管理员", saved.getMaintainerName());

        verify(stepMapper).delete(any());
        ArgumentCaptor<TcCaseStep> stepCaptor = ArgumentCaptor.forClass(TcCaseStep.class);
        verify(stepMapper).insert(stepCaptor.capture());
        assertEquals("case1", stepCaptor.getValue().getCaseId());
        assertEquals(1, stepCaptor.getValue().getStepNo());
        assertEquals("输入账号密码", stepCaptor.getValue().getAction());
        verify(valueMapper).delete(any());
        verify(linkService).replaceLinks(eq(TestConstants.BIZ_CASE), eq("case1"), eq(List.of("wi1")), isNull());
    }

    @Test
    void saveCase_caseNoParsesMaxExisting_shouldUseNextNumber() {
        stubCreatingBasics();
        TcCase a = new TcCase();
        a.setCaseNo("TC-002");
        TcCase b = new TcCase();
        b.setCaseNo("TC-010");
        TcCase bad = new TcCase();
        bad.setCaseNo("CUSTOM");
        when(caseMapper.selectList(any())).thenReturn(List.of(a, b, bad));
        doAnswer(inv -> {
            TcCase entity = inv.getArgument(0);
            entity.setId("case1");
            return 1;
        }).when(caseMapper).insert(any(TcCase.class));

        Map<String, Object> result = service.saveCase(baseDto());
        assertEquals("TC-011", result.get("caseNo"));
    }

    @Test
    void saveCase_caseNoConflict_shouldRetryAndSucceed() {
        stubCreatingBasics();
        TcCase existing = new TcCase();
        existing.setCaseNo("TC-001");
        when(caseMapper.selectList(any())).thenReturn(Collections.emptyList(), List.of(existing));
        doAnswer(inv -> {
            if (attempt.incrementAndGet() == 1) {
                throw new DuplicateKeyException("dup");
            }
            TcCase entity = inv.getArgument(0);
            entity.setId("case2");
            return 1;
        }).when(caseMapper).insert(any(TcCase.class));

        Map<String, Object> result = service.saveCase(baseDto());

        assertEquals("TC-002", result.get("caseNo"));
        assertEquals(2, attempt.get());
        verify(caseMapper, times(2)).insert(any(TcCase.class));
    }

    @Test
    void saveCase_caseNoConflictExhausted_shouldThrow() {
        stubCreatingBasics();
        when(caseMapper.selectList(any())).thenReturn(Collections.emptyList());
        doThrow(new DuplicateKeyException("dup")).when(caseMapper).insert(any(TcCase.class));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveCase(baseDto()));
        assertEquals("用例编号生成冲突，请重试", ex.getMessage());
        verify(caseMapper, times(3)).insert(any(TcCase.class));
    }

    @Test
    void deleteCase_shouldSoftDeleteWithOperatorAndTime() {
        TcCase entity = new TcCase();
        entity.setId("c1");
        entity.setLibraryId("lib1");
        TcLibrary library = new TcLibrary();
        library.setId("lib1");
        when(caseMapper.selectById("c1")).thenReturn(entity);
        when(libraryService.requireLibrary("lib1")).thenReturn(library);
        when(accessGuard.currentUsername()).thenReturn("admin");
        when(accessGuard.displayName()).thenReturn("管理员");

        service.deleteCase("c1");

        verify(caseMapper).update(isNull(), any(LambdaUpdateWrapper.class));
    }

    @Test
    void deleteCase_notFound_shouldThrow() {
        when(caseMapper.selectById("missing")).thenReturn(null);
        ServiceException ex = assertThrows(ServiceException.class, () -> service.deleteCase("missing"));
        assertTrue(ex.getMessage().contains("不存在"));
    }

    @Test
    void batch_moveWithPartialFailure_shouldReturnCountsAndErrors() {
        TcCase c1 = new TcCase();
        c1.setId("c1");
        c1.setLibraryId("lib1");
        TcLibrary library = new TcLibrary();
        library.setId("lib1");
        when(caseMapper.selectById("c1")).thenReturn(c1);
        when(caseMapper.selectById("c2")).thenReturn(null);
        when(libraryService.requireLibrary("lib1")).thenReturn(library);
        when(accessGuard.currentUsername()).thenReturn("admin");
        TestCaseBatchDTO dto = new TestCaseBatchDTO();
        dto.setAction("MOVE");
        dto.setIds(List.of("c1", "c2"));

        Map<String, Object> result = service.batch(dto);

        assertEquals(1, result.get("success"));
        assertEquals(1, result.get("failed"));
        assertEquals(0, result.get("skipped"));
        assertEquals(1, ((List<?>) result.get("errors")).size());
        verify(caseMapper).updateById(c1);
    }

    @Test
    void batch_emptyIdsOrUnsupportedAction_shouldThrow() {
        TestCaseBatchDTO empty = new TestCaseBatchDTO();
        empty.setAction("MOVE");
        empty.setIds(Collections.emptyList());
        ServiceException ex1 = assertThrows(ServiceException.class, () -> service.batch(empty));
        assertEquals("请选择需要操作的用例", ex1.getMessage());

        TestCaseBatchDTO unknown = new TestCaseBatchDTO();
        unknown.setAction("UNKNOWN");
        unknown.setIds(List.of("c1"));
        ServiceException ex2 = assertThrows(ServiceException.class, () -> service.batch(unknown));
        assertEquals("不支持的批量操作", ex2.getMessage());
    }

    @Test
    void batch_nullActionOrNullDto_shouldThrow() {
        assertThrows(ServiceException.class, () -> service.batch(null));
        TestCaseBatchDTO dto = new TestCaseBatchDTO();
        ServiceException ex = assertThrows(ServiceException.class, () -> service.batch(dto));
        assertEquals("批量操作类型不能为空", ex.getMessage());
    }

    private void stubCreatingBasics() {
        TcLibrary library = new TcLibrary();
        library.setId("lib1");
        library.setPropertyConfigId("cfg_default");
        when(libraryService.requireLibrary("lib1")).thenReturn(library);
        when(accessGuard.currentUsername()).thenReturn("admin");
        org.mockito.Mockito.lenient().when(accessGuard.currentUserId()).thenReturn(7L);
        org.mockito.Mockito.lenient().when(accessGuard.displayName()).thenReturn("管理员");
    }

    private TestCaseSaveDTO baseDto() {
        TestCaseSaveDTO dto = new TestCaseSaveDTO();
        dto.setLibraryId("lib1");
        dto.setTitle("登录测试");
        return dto;
    }

    private final java.util.concurrent.atomic.AtomicInteger attempt = new java.util.concurrent.atomic.AtomicInteger();
}