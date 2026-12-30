package com.laigeoffer.pmhub.workflow.apply.domain.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 申报附件视图。
 * <p>
 * 不返回 storageKey、pathName 等服务端路径，避免前端绕过下载鉴权直接拼物理地址。
 *
 * @author pmhub
 */
@Data
public class ApplyFileVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;

    private String applyId;

    /** 动态表单字段标识，旧附件可能为空 */
    private String fieldKey;

    private String fileName;

    /** 字节大小。 */
    private Long sizeBytes;

    /** 兼容旧前端字段，值同样为字节。 */
    private Long fileSize;

    private String extension;

    private String contentType;

    private String category;

    private String groupId;

    private Integer versionNo;

    private Integer isLatest;

    private Long uploaderId;

    private String uploaderName;

    private Integer bindStatus;

    /** 登记到文件中心的状态：0 待登记 1 成功 2 失败 */
    private Integer registerStatus;

    /** 登记失败自动重试次数 */
    private Integer registerRetryCount;

    /** 最近一次登记失败原因 */
    private String registerError;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date createTime;
}
