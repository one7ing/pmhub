package com.laigeoffer.pmhub.base.core.storage;

import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 本地文件存储单元测试。
 *
 * @author pmhub
 */
class LocalFileStorageTest {

    @TempDir
    Path tempDir;

    @Test
    void shouldStoreFileWithGeneratedKey() throws Exception {
        LocalFileStorage storage = new LocalFileStorage(tempDir.toString());
        StoreFileRequest request = StoreFileRequest.builder()
                .bizDir("project/material")
                .originalName("需求文档.docx")
                .contentType("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                .build();

        StoredFile result = storage.store(
                new ByteArrayInputStream("hello".getBytes(StandardCharsets.UTF_8)), request);

        assertEquals(5L, result.getSizeBytes());
        assertEquals("docx", result.getExtension());
        assertTrue(result.getStorageKey().startsWith("project/material/"));
        assertTrue(storage.exists(result.getStorageKey()));
        try (InputStream input = storage.open(result.getStorageKey())) {
            assertArrayEquals("hello".getBytes(StandardCharsets.UTF_8), input.readAllBytes());
        }
    }

    @Test
    void shouldRejectPathTraversalKey() {
        LocalFileStorage storage = new LocalFileStorage(tempDir.toString());

        assertThrows(ServiceException.class, () -> storage.resolvePath("../../outside.txt"));
    }

    @Test
    void shouldDeleteFile() {
        LocalFileStorage storage = new LocalFileStorage(tempDir.toString());
        StoredFile result = storage.store(
                new ByteArrayInputStream("a".getBytes(StandardCharsets.UTF_8)),
                StoreFileRequest.builder().bizDir("common").originalName("a.txt").build());

        storage.delete(result.getStorageKey());

        assertEquals(false, storage.exists(result.getStorageKey()));
    }

    @Test
    void shouldNormalizeUpperCaseExtension() {
        LocalFileStorage storage = new LocalFileStorage(tempDir.toString());

        StoredFile result = storage.store(
                new ByteArrayInputStream("a".getBytes(StandardCharsets.UTF_8)),
                StoreFileRequest.builder().bizDir("common").originalName("REPORT.PDF").build());

        assertEquals("pdf", result.getExtension());
        assertTrue(result.getStoredName().endsWith(".pdf"));
    }

    @Test
    void shouldStoreFileWithoutExtension() {
        LocalFileStorage storage = new LocalFileStorage(tempDir.toString());

        StoredFile result = storage.store(
                new ByteArrayInputStream("a".getBytes(StandardCharsets.UTF_8)),
                StoreFileRequest.builder().bizDir("common").originalName("README").build());

        assertEquals("", result.getExtension());
        assertTrue(!result.getStoredName().contains("."));
    }

    @Test
    void shouldRejectEmptyInputStream() {
        LocalFileStorage storage = new LocalFileStorage(tempDir.toString());

        assertThrows(ServiceException.class, () -> storage.store(null,
                StoreFileRequest.builder().originalName("a.txt").build()));
    }
}
