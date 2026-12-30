package com.laigeoffer.pmhub.base.core.utils.file;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 统一下载写出测试：响应头、Content-Length 与流内容一致性。
 *
 * @author pmhub
 */
class DownloadWriterTest {

    @Test
    void shouldWriteByteArrayWithUnifiedAttachmentHeaders() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        byte[] content = "你好，文件内容".getBytes(StandardCharsets.UTF_8);

        DownloadWriter.writeAttachment(response, content, "项目清单.txt");

        assertEquals("application/octet-stream", response.getContentType());
        assertEquals(content.length, response.getContentLength());
        String disposition = response.getHeader("Content-Disposition");
        assertTrue(disposition != null && disposition.contains("attachment"));
        assertTrue(disposition.contains("utf-8''"));
        assertTrue(response.getHeader("download-filename") != null);
        assertArrayEquals(content, response.getContentAsByteArray());
    }

    @Test
    void shouldWriteInputStreamWithGivenContentLength() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        byte[] content = "stream-body".getBytes(StandardCharsets.UTF_8);

        DownloadWriter.writeAttachment(response, new ByteArrayInputStream(content), "导出结果.xlsx",
                (long) content.length);

        assertEquals("application/octet-stream", response.getContentType());
        assertEquals(content.length, response.getContentLength());
        assertArrayEquals(content, response.getContentAsByteArray());
    }

    @Test
    void shouldNotSetContentLengthWhenUnknown() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        DownloadWriter.writeHeaders(response, "模板.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", null);

        assertEquals("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                response.getContentType());
        // 文件大小未知时不写 Content-Length，前端据此展示不确定进度条
        assertFalse(response.containsHeader("Content-Length"));
    }
}