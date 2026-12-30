package com.laigeoffer.pmhub.workflow.apply.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 申报附件。
 * <p>
 * 申报阶段项目尚未立项，附件不能挂到 project 库的项目文件表，因此保留在 workflow 库。
 * 上传和申报单保存分两步：先传文件得到未绑定记录，保存申报单时再绑定 applyId。
 *
 * @author pmhub
 */
@Data
@TableName("pmhub_apply_file")
public class ApplyFile implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    /** 业务类型，一期固定为申报附件。 */
    private String bizType;

    /** 所属申报单；先传后绑时为空。 */
    private String applyId;

    /** 通用业务 ID，一期与 applyId 一致。 */
    private String bizId;

    /** 表单字段标识。 */
    private String fieldKey;

    /** 附件分类。 */
    private String category;

    /** 文件族 ID，同一逻辑附件的不同版本共享。 */
    private String groupId;

    /** 文件族内版本号。 */
    private Integer versionNo;

    /** 是否最新版本：1 是，0 历史版本。 */
    private Integer isLatest;

    /** 原始文件名。 */
    private String fileName;

    /** 物理存储文件名。 */
    private String storedName;

    /** FileStorage 相对 key。 */
    private String storageKey;

    /** 兼容旧下载工具的绝对路径。 */
    private String pathName;

    /** 兼容旧字段的访问地址。 */
    private String url;

    /** 字节大小。 */
    private Long fileSize;

    /** 字节大小。 */
    private Long sizeBytes;

    /** MIME 类型。 */
    private String contentType;

    /** 扩展名，不含点。 */
    private String extension;

    /** 文件摘要，一期仅预留。 */
    private String md5;

    /** 上传人用户 ID。 */
    private Long uploaderId;

    /** 上传人姓名。 */
    private String uploaderName;

    /** 绑定状态：0 临时未绑定，1 已绑定。 */
    private Integer bindStatus;

    /** 登记到文件中心的状态：0 待登记 1 成功 2 失败 */
    private Integer registerStatus;

    /** 登记失败自动重试次数 */
    private Integer registerRetryCount;

    /** 最近一次登记失败原因 */
    private String registerError;

    /** 最近一次登记尝试时间（成功时间或最近失败时间） */
    private Date registeredTime;

    @TableLogic
    private Integer deleted;

    private Date deletedTime;

    private String createdBy;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createdTime;

    private String updatedBy;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date updatedTime;
}
