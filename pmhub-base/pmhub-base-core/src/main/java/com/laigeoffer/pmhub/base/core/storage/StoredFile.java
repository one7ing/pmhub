package com.laigeoffer.pmhub.base.core.storage;

import lombok.Builder;
import lombok.Getter;

/**
 * 文件落盘结果。
 *
 * @author pmhub
 */
@Getter
@Builder
public class StoredFile {

    /** 相对存储根目录的 key，使用 / 分隔 */
    private final String storageKey;

    /** 物理存储文件名 */
    private final String storedName;

    /** 文件字节数 */
    private final long sizeBytes;

    /** 扩展名，不含点 */
    private final String extension;

    /** MIME 类型 */
    private final String contentType;
}
