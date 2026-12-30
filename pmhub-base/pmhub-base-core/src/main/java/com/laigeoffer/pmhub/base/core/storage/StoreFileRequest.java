package com.laigeoffer.pmhub.base.core.storage;

import lombok.Builder;
import lombok.Getter;

/**
 * 文件存储请求。
 *
 * @author pmhub
 */
@Getter
@Builder
public class StoreFileRequest {

    /** 业务目录，例如 project/project_material */
    private final String bizDir;

    /** 上传时的原始文件名，仅用于提取扩展名和展示 */
    private final String originalName;

    /** 文件 MIME 类型 */
    private final String contentType;
}
