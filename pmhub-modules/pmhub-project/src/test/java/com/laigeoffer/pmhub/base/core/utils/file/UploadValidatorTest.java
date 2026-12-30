package com.laigeoffer.pmhub.base.core.utils.file;

import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 统一上传校验测试：正常文件、空文件、超大小、非法扩展名、空文件名与超长文件名。
 *
 * @author pmhub
 */
class UploadValidatorTest {

    @Test
    void shouldPassValidFile() {
        MockMultipartFile file = new MockMultipartFile("file", "需求说明.docx",
                "application/octet-stream", "content".getBytes(StandardCharsets.UTF_8));

        assertDoesNotThrow(() -> UploadValidator.validate(file));
    }

    @Test
    void shouldRejectNullFile() {
        ServiceException ex = assertThrows(ServiceException.class, () -> UploadValidator.validate(null));

        assertEquals("上传文件不能为空", ex.getMessage());
    }

    @Test
    void shouldRejectEmptyFile() {
        MockMultipartFile file = new MockMultipartFile("file", "empty.txt", "text/plain", new byte[0]);

        ServiceException ex = assertThrows(ServiceException.class, () -> UploadValidator.validate(file));

        assertEquals("上传文件不能为空", ex.getMessage());
    }

    @Test
    void shouldRejectOversizeFile() {
        byte[] content = new byte[11];
        MockMultipartFile file = new MockMultipartFile("file", "big.txt", "text/plain", content);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> UploadValidator.validate(file, new String[]{"txt"}, 10L));

        assertEquals("文件大小超过限制，单个文件不能超过 0KB", ex.getMessage());
    }

    @Test
    void shouldRejectInvalidExtensionWithChineseMessage() {
        MockMultipartFile file = new MockMultipartFile("file", "病毒.exe",
                "application/octet-stream", "x".getBytes(StandardCharsets.UTF_8));

        ServiceException ex = assertThrows(ServiceException.class, () -> UploadValidator.validate(file));

        assertEquals("不支持的文件类型：exe", ex.getMessage());
    }

    @Test
    void shouldRejectBlankFileName() {
        MockMultipartFile file = new MockMultipartFile("file", "",
                "application/octet-stream", "x".getBytes(StandardCharsets.UTF_8));

        ServiceException ex = assertThrows(ServiceException.class, () -> UploadValidator.validate(file));

        assertEquals("不支持的文件类型：无扩展名", ex.getMessage());
    }

    @Test
    void shouldRejectTooLongFileName() {
        String longName = "a".repeat(201) + ".txt";
        MockMultipartFile file = new MockMultipartFile("file", longName, "text/plain",
                "x".getBytes(StandardCharsets.UTF_8));

        ServiceException ex = assertThrows(ServiceException.class, () -> UploadValidator.validate(file));

        assertEquals("文件名过长，请控制在 200 个字符以内", ex.getMessage());
    }
}