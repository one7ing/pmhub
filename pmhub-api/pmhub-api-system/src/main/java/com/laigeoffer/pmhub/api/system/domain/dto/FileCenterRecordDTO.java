package com.laigeoffer.pmhub.api.system.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 文件管理中心统一文件台账记录 DTO。
 */
@Data
public class FileCenterRecordDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 文件类型：PROJECT/APPLY/SYSTEM */
    private String fileType;

    /** 业务文件ID或系统文件存储 Key */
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

    private Date createdTime;
}