package com.laigeoffer.pmhub.base.core.utils.file;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 文件名清洗、扩展白名单、ZIP 重名和中文下载头测试。
 *
 * @author pmhub
 */
class FileNameSanitizerTest {

    @Test
    void shouldRemovePathAndIllegalCharacters() {
        String sanitized = FileNameSanitizer.sanitize("../../项目:清单?.xlsx");

        assertFalse(sanitized.contains(".."));
        assertFalse(sanitized.contains("/"));
        assertFalse(sanitized.contains(":"));
        assertFalse(sanitized.contains("?"));
        assertTrue(sanitized.endsWith(".xlsx"));
    }

    @Test
    void shouldUseFallbackForBlankName() {
        assertEquals("未命名文件", FileNameSanitizer.sanitize("   "));
        assertEquals("未命名文件", FileNameSanitizer.sanitize(null));
    }

    @Test
    void shouldNormalizeExtensionAndCheckWhitelist() {
        assertEquals("xlsx", FileNameSanitizer.extension("清单.XLSX"));
        assertTrue(FileNameSanitizer.isAllowedExtension("PDF", Arrays.asList("xlsx", "pdf")));
        assertFalse(FileNameSanitizer.isAllowedExtension("exe", Arrays.asList("xlsx", "pdf")));
        assertFalse(FileNameSanitizer.isAllowedExtension("", Arrays.asList("xlsx")));
    }

    @Test
    void shouldGenerateUniqueZipEntryName() {
        Set<String> used = new HashSet<>();

        assertEquals("清单.xlsx", FileNameSanitizer.uniqueZipEntryName(used, "清单.xlsx"));
        assertEquals("清单 (1).xlsx", FileNameSanitizer.uniqueZipEntryName(used, "清单.xlsx"));
        assertEquals("清单 (2).xlsx", FileNameSanitizer.uniqueZipEntryName(used, "清单.xlsx"));
        assertEquals("README", FileNameSanitizer.uniqueZipEntryName(used, "README"));
        assertEquals("README (1)", FileNameSanitizer.uniqueZipEntryName(used, "README"));
    }

    @Test
    void shouldEncodeChineseDownloadFileName() throws UnsupportedEncodingException {
        MockHttpServletResponse response = new MockHttpServletResponse();
        String fileName = "项目材料-终稿.xlsx";

        FileUtils.setAttachmentResponseHeader(response, fileName);

        String encoded = URLEncoder.encode(fileName, StandardCharsets.UTF_8.name()).replace("+", "%20");
        String disposition = response.getHeader("Content-Disposition");
        assertTrue(disposition.contains("filename*=utf-8''" + encoded));
        assertEquals(encoded, response.getHeader("download-filename"));
        assertTrue(response.getHeaders("Access-Control-Expose-Headers").contains(
                "Content-Disposition,download-filename"));
    }
}
