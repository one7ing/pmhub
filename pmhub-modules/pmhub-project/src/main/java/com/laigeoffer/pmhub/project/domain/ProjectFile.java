package com.laigeoffer.pmhub.project.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * 项目或任务附件表
 * @author canghe
 * @date 2022-12-12 13:49
 */
@Data
@TableName("pmhub_project_file")
public class ProjectFile implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 主键id
     */
    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    /**
     * 文件归属类型 task 或者 project
     */
    private String type;

    /**
     * type是task 对应就是task的id type是project 对应就是project的id
     */
    private String ptId;

    private Long userId;

    /**
     * 上传时的原始文件名（清洗后），file_name 保留为列表展示兼容字段。
     */
    private String originalName;

    /**
     * 文件名称
     */
    private String fileName;

    /**
     * 扩展名
     */
    private String extension;

    /**
     * 文件完整地址
     */
    private String fileUrl;
    private BigDecimal fileSize;

    /**
     * 是否删除 0-否 1-删除
     */
    private Integer deleted;

    /**
     * 删除时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date deletedTime;

    /**
     * 创建人
     */
    private String createdBy;

    /**
     * 创建时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createdTime;

    /**
     * 更新人
     */
    private String updatedBy;

    /**
     * 更新时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date updatedTime;

    private String projectId;
    private String pathName;

    /** 任务ID，任务交付物场景使用 */
    private String taskId;

    /** 通用业务ID */
    private String bizId;

    /** 前端字段标识，例如 deliverable、cover */
    private String fieldKey;

    /** 材料分类 */
    private String category;

    /** 文件族ID，同一逻辑文件的多个版本共享 */
    private String groupId;

    /** 物理存储文件名 */
    private String storedName;

    /** 相对存储根目录的 key */
    private String storageKey;

    /** 文件字节数 */
    private Long sizeBytes;

    /** MIME 类型 */
    private String contentType;

    /** 文件摘要 */
    private String md5;

    /** 上传人姓名 */
    private String uploaderName;

    /** 上传人ID（新字段，兼容旧 userId） */
    private Long uploaderId;

    /**
     * 版本号。同一文件族内从 1 开始自增；数据库列为 version_no。
     */
    @TableField("version_no")
    private Integer version;

    /**
     * 是否最新版本 1-是 0-历史。列表默认只查最新的
     */
    private Integer isLatest;

    /**
     * 材料类型，见 {@link com.laigeoffer.pmhub.project.enums.FileBizTypeEnum}
     */
    private String bizType;

    /**
     * 材料审核状态 0-未审核 1-通过 2-驳回
     */
    private Integer auditStatus;

    /** 登记到文件中心的状态：0 待登记 1 成功 2 失败 */
    private Integer registerStatus;

    /** 登记失败自动重试次数 */
    private Integer registerRetryCount;

    /** 最近一次登记失败原因 */
    private String registerError;

    /** 最近一次登记尝试时间（成功时间或最近失败时间） */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date registeredTime;

}

