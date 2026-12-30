package com.laigeoffer.pmhub.project.service.impl;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.project.domain.Project;
import com.laigeoffer.pmhub.project.domain.ProjectBudgetAdjust;
import com.laigeoffer.pmhub.project.domain.dto.ProjectBudgetAdjustDTO;
import com.laigeoffer.pmhub.project.domain.vo.project.ProjectBudgetAdjustVO;
import com.laigeoffer.pmhub.project.mapper.ProjectBudgetAdjustMapper;
import com.laigeoffer.pmhub.project.mapper.ProjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 预算调整服务：首次累加、幂等、并发唯一键兜底、金额边界与项目不存在。
 */
@ExtendWith(MockitoExtension.class)
class ProjectBudgetAdjustServiceImplTest {

    @Mock
    private ProjectMapper projectMapper;

    @Mock
    private ProjectBudgetAdjustMapper adjustMapper;

    @Mock
    private PlatformTransactionManager transactionManager;

    @InjectMocks
    private ProjectBudgetAdjustServiceImpl service;

    @BeforeEach
    void setUp() {
        // 部分校验用例不会进入事务，用 lenient 允许该桩按需使用
        lenient().when(transactionManager.getTransaction(any(TransactionTemplate.class)))
                .thenReturn(new SimpleTransactionStatus());
    }

    @Test
    void adjustShouldAddBudgetAndInsertRecord() {
        when(adjustMapper.selectOne(any(Wrapper.class))).thenReturn(null);
        Project project = project("p-1", "项目管理平台", new BigDecimal("100000"), 0);
        when(projectMapper.selectByIdForUpdate("p-1")).thenReturn(project);
        when(adjustMapper.selectByApplyIdForUpdate("apply-1")).thenReturn(null);
        when(projectMapper.updateById(any(Project.class))).thenReturn(1);
        when(adjustMapper.insert(any(ProjectBudgetAdjust.class))).thenReturn(1);

        ProjectBudgetAdjustVO vo = service.adjust(dto("apply-1", "p-1", new BigDecimal("50000"), "ADD"));

        assertNotNull(vo.getAdjustId());
        assertEquals(0, new BigDecimal("100000").compareTo(vo.getBeforeBudget()));
        assertEquals(0, new BigDecimal("150000").compareTo(vo.getAfterBudget()));
        assertEquals("项目管理平台", vo.getProjectName());
        ArgumentCaptor<Project> projectCaptor = ArgumentCaptor.forClass(Project.class);
        verify(projectMapper).updateById(projectCaptor.capture());
        assertEquals(0, new BigDecimal("150000").compareTo(projectCaptor.getValue().getBudget()));
        ArgumentCaptor<ProjectBudgetAdjust> adjustCaptor = ArgumentCaptor.forClass(ProjectBudgetAdjust.class);
        verify(adjustMapper).insert(adjustCaptor.capture());
        assertEquals("apply-1", adjustCaptor.getValue().getApplyId());
        assertEquals("ADD", adjustCaptor.getValue().getAdjustMode());
        verify(transactionManager).commit(any());
    }

    @Test
    void adjustShouldReturnExistingRecordWhenApplyIdRepeated() {
        ProjectBudgetAdjust existing = existing("apply-1", "p-1", new BigDecimal("50000"),
                new BigDecimal("100000"), new BigDecimal("150000"));
        when(adjustMapper.selectOne(any(Wrapper.class))).thenReturn(existing);

        ProjectBudgetAdjustVO vo = service.adjust(dto("apply-1", "p-1", new BigDecimal("50000"), "ADD"));

        assertNotNull(vo);
        assertEquals(existing.getId(), vo.getAdjustId());
        assertEquals(0, new BigDecimal("150000").compareTo(vo.getAfterBudget()));
        verify(projectMapper, never()).selectByIdForUpdate(any());
        verify(projectMapper, never()).updateById(any(Project.class));
        verify(adjustMapper, never()).insert(any(ProjectBudgetAdjust.class));
    }

    @Test
    void adjustShouldRejectZeroAmount() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.adjust(dto("apply-1", "p-1", BigDecimal.ZERO, "ADD")));
        assertEquals("调整金额必须大于 0", ex.getMessage());
        verifyNoInteractions(transactionManager, projectMapper, adjustMapper);
    }

    @Test
    void adjustShouldRejectMoreThanTwoDecimalPlaces() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.adjust(dto("apply-1", "p-1", new BigDecimal("1.234"), "ADD")));
        assertEquals("调整金额最多保留两位小数", ex.getMessage());
        verifyNoInteractions(transactionManager);
    }

    @Test
    void adjustShouldRejectUnsupportedMode() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.adjust(dto("apply-1", "p-1", new BigDecimal("10"), "COVER")));
        assertEquals("仅支持追加预算模式", ex.getMessage());
        verifyNoInteractions(transactionManager);
    }

    @Test
    void adjustShouldRejectMissingOrDeletedProject() {
        when(adjustMapper.selectOne(any(Wrapper.class))).thenReturn(null);
        when(projectMapper.selectByIdForUpdate("p-deleted"))
                .thenReturn(project("p-deleted", "已删除项目", new BigDecimal("100"), 1));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.adjust(dto("apply-2", "p-deleted", new BigDecimal("10"), "ADD")));
        assertEquals("关联项目不存在或已删除", ex.getMessage());
        verify(projectMapper, never()).updateById(any(Project.class));
        verify(adjustMapper, never()).insert(any(ProjectBudgetAdjust.class));
        verify(transactionManager).rollback(any());
    }

    @Test
    void adjustShouldReturnExistingWhenDuplicateKeyHappens() {
        ProjectBudgetAdjust existing = existing("apply-3", "p-1", new BigDecimal("50000"),
                new BigDecimal("100000"), new BigDecimal("150000"));
        when(adjustMapper.selectOne(any(Wrapper.class))).thenReturn(null, existing);
        when(projectMapper.selectByIdForUpdate("p-1"))
                .thenReturn(project("p-1", "项目管理平台", new BigDecimal("100000"), 0));
        when(adjustMapper.selectByApplyIdForUpdate("apply-3")).thenReturn(null);
        when(projectMapper.updateById(any(Project.class))).thenReturn(1);
        when(adjustMapper.insert(any(ProjectBudgetAdjust.class))).thenThrow(new DuplicateKeyException("uk_apply"));

        ProjectBudgetAdjustVO vo = service.adjust(dto("apply-3", "p-1", new BigDecimal("50000"), "ADD"));

        assertEquals(existing.getId(), vo.getAdjustId());
        assertEquals(0, new BigDecimal("150000").compareTo(vo.getAfterBudget()));
        verify(transactionManager).rollback(any());
        verify(adjustMapper, times(1)).insert(any(ProjectBudgetAdjust.class));
    }

    @Test
    void getByApplyIdShouldReturnNullWhenAbsent() {
        when(adjustMapper.selectOne(any(Wrapper.class))).thenReturn(null);
        assertEquals(null, service.getByApplyId("apply-none"));
        assertEquals(null, service.getByApplyId(" "));
    }

    private Project project(String id, String name, BigDecimal budget, int deleted) {
        Project project = new Project();
        project.setId(id);
        project.setProjectName(name);
        project.setBudget(budget);
        project.setDeleted(deleted);
        return project;
    }

    private ProjectBudgetAdjust existing(String applyId, String projectId, BigDecimal amount,
                                         BigDecimal before, BigDecimal after) {
        ProjectBudgetAdjust adjust = new ProjectBudgetAdjust();
        adjust.setId("adj-" + applyId);
        adjust.setApplyId(applyId);
        adjust.setApplyNo("SB202612230001");
        adjust.setProjectId(projectId);
        adjust.setAmount(amount);
        adjust.setBeforeBudget(before);
        adjust.setAfterBudget(after);
        adjust.setAdjustMode("ADD");
        adjust.setCreatedBy("admin");
        return adjust;
    }

    private ProjectBudgetAdjustDTO dto(String applyId, String projectId, BigDecimal amount, String mode) {
        ProjectBudgetAdjustDTO dto = new ProjectBudgetAdjustDTO();
        dto.setApplyId(applyId);
        dto.setApplyNo("SB202612230001");
        dto.setProjectId(projectId);
        dto.setAmount(amount);
        dto.setAdjustMode(mode);
        dto.setCreatedBy("admin");
        return dto;
    }
}