package com.laigeoffer.pmhub.system.domain.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 文件管理中心列表行。
 */
@Data
public class FileCenterFileVO {

    private String id;

    private String fileType;

    private String fileTypeName;

    private String sourceId;

    private String fileName;

    private String storageKey;

    private Long sizeBytes;

    private String extension;

    private String contentType;

    private Long uploaderId;

    private String uploaderName;

    private String bizId;

    private String bizName;

    private Integer versionNo;

    private String fileUrl;

    private Boolean physicalExists;

    private String createdTime;
}