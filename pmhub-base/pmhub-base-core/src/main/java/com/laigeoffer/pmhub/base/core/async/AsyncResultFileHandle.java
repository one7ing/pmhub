package com.laigeoffer.pmhub.base.core.async;

import java.io.InputStream;

/**
 * 异步结果文件句柄。
 *
 * @author pmhub
 */
public class AsyncResultFileHandle implements AutoCloseable {

    private final String fileId;
    private final String fileName;
    private final Long sizeBytes;
    private final InputStream inputStream;

    public AsyncResultFileHandle(String fileId, String fileName, Long sizeBytes, InputStream inputStream) {
        this.fileId = fileId;
        this.fileName = fileName;
        this.sizeBytes = sizeBytes;
        this.inputStream = inputStream;
    }

    public String getFileId() {
        return fileId;
    }

    public String getFileName() {
        return fileName;
    }

    public Long getSizeBytes() {
        return sizeBytes;
    }

    public InputStream getInputStream() {
        return inputStream;
    }

    @Override
    public void close() {
        if (inputStream == null) {
            return;
        }
        try {
            inputStream.close();
        } catch (Exception ignored) {
            // 关闭下载流失败不影响主流程
        }
    }
}