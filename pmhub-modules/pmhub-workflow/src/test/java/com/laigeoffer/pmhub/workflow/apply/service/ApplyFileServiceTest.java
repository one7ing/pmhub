package com.laigeoffer.pmhub.workflow.apply.service;

import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.storage.FileStorage;
import com.laigeoffer.pmhub.workflow.apply.domain.ApplyFile;
import com.laigeoffer.pmhub.workflow.apply.domain.ProjectApply;
import com.laigeoffer.pmhub.workflow.apply.mapper.ApplyFileMapper;
import com.laigeoffer.pmhub.workflow.apply.mapper.ProjectApplyMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 申报附件权限与删除逻辑测试。
 *
 * @author pmhub
 */
@ExtendWith(MockitoExtension.class)
class ApplyFileServiceTest {

    @Mock
    private ApplyFileMapper applyFileMapper;
    @Mock
    private ProjectApplyMapper applyMapper;
    @Mock
    private ApplyScopeResolver scopeResolver;
    @Mock
    private FileStorage fileStorage;
    @Mock
    private ApplyFileRegisterService applyFileRegisterService;

    @InjectMocks
    private ApplyFileService applyFileService;

    @Test
    void shouldAllowUploaderDownloadUnboundFile() {
        LoginUser me = user(1001L);
        ApplyFile file = file("f1", null, 1001L, "apply/a.xlsx");
        when(applyFileMapper.selectById("f1")).thenReturn(file);
        when(scopeResolver.currentLoginUser()).thenReturn(me);
        when(fileStorage.exists("apply/a.xlsx")).thenReturn(true);

        ApplyFile result = applyFileService.getForDownload("f1");

        assertSame(file, result);
    }

    @Test
    void shouldRejectOtherUserDownloadUnboundFile() {
        ApplyFile file = file("f1", null, 1001L, "apply/a.xlsx");
        when(applyFileMapper.selectById("f1")).thenReturn(file);
        when(scopeResolver.currentLoginUser()).thenReturn(user(1002L));

        assertThrows(ServiceException.class, () -> applyFileService.getForDownload("f1"));
    }

    @Test
    void shouldCheckApplyReadPermissionForBoundFile() {
        LoginUser me = user(1002L);
        ProjectApply apply = apply("a1", 1001L);
        ApplyFile file = file("f1", "a1", 1001L, "apply/a.xlsx");
        when(applyFileMapper.selectById("f1")).thenReturn(file);
        when(scopeResolver.currentLoginUser()).thenReturn(me);
        when(applyMapper.selectById("a1")).thenReturn(apply);
        doNothing().when(scopeResolver).checkReadable(apply, me);
        when(fileStorage.exists("apply/a.xlsx")).thenReturn(true);

        ApplyFile result = applyFileService.getForDownload("f1");

        assertSame(file, result);
        verify(scopeResolver).checkReadable(apply, me);
    }

    @Test
    void shouldRejectBoundFileWhenApplyNotReadable() {
        LoginUser me = user(1003L);
        ProjectApply apply = apply("a1", 1001L);
        ApplyFile file = file("f1", "a1", 1001L, "apply/a.xlsx");
        when(applyFileMapper.selectById("f1")).thenReturn(file);
        when(scopeResolver.currentLoginUser()).thenReturn(me);
        when(applyMapper.selectById("a1")).thenReturn(apply);
        doThrow(new ServiceException("无权查看该申报单"))
                .when(scopeResolver).checkReadable(apply, me);

        assertThrows(ServiceException.class, () -> applyFileService.getForDownload("f1"));
    }

    @Test
    void shouldDeleteUnboundFileAndPhysicalObjectForUploader() {
        LoginUser me = user(1001L);
        ApplyFile file = file("f1", null, 1001L, "apply/a.xlsx");
        when(applyFileMapper.selectById("f1")).thenReturn(file);
        when(scopeResolver.currentLoginUser()).thenReturn(me);

        applyFileService.deleteFile("f1");

        verify(applyFileMapper).deleteById("f1");
        verify(fileStorage).delete("apply/a.xlsx");
    }

    @Test
    void shouldRejectBindingTemporaryFileUploadedByOtherUser() {
        LoginUser me = user(1001L);
        ProjectApply apply = apply("a1", 1001L);
        ApplyFile file = file("f1", null, 1002L, "apply/a.xlsx");
        when(applyMapper.selectById("a1")).thenReturn(apply);
        when(scopeResolver.currentLoginUser()).thenReturn(me);
        doNothing().when(scopeResolver).checkEditable(apply, me);
        when(applyFileMapper.selectById("f1")).thenReturn(file);

        assertThrows(ServiceException.class,
                () -> applyFileService.bindFiles("a1", "f1"));
    }

    private LoginUser user(Long userId) {
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername("user" + userId);
        return loginUser;
    }

    private ProjectApply apply(String id, Long leaderId) {
        ProjectApply apply = new ProjectApply();
        apply.setId(id);
        apply.setLeaderId(leaderId);
        return apply;
    }

    private ApplyFile file(String id, String applyId, Long uploaderId, String storageKey) {
        ApplyFile file = new ApplyFile();
        file.setId(id);
        file.setApplyId(applyId);
        file.setUploaderId(uploaderId);
        file.setStorageKey(storageKey);
        file.setFileName("测试文件.xlsx");
        file.setDeleted(0);
        return file;
    }
}
