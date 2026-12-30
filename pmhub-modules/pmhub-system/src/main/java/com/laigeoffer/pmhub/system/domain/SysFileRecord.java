package com.laigeoffer.pmhub.system.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 文件管理中心统一文件台账。
 */
@Data
@TableName("sys_file_record")
public class SysFileRecord implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    private String fileType;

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

    private Integer deleted;

    private Date createdTime;

    private Date updatedTime;

    private Date deletedTime;
}