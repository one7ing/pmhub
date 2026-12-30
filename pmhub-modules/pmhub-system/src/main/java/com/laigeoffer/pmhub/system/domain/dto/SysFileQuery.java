package com.laigeoffer.pmhub.system.domain.dto;

import lombok.Data;

/**
 * 文件管理中心分页查询条件。
 */
@Data
public class SysFileQuery {

    private Integer pageNum = 1;

    private Integer pageSize = 10;

    private String keyword;

    /** PROJECT / APPLY / SYSTEM */
    private String fileType;

    private Long uploaderId;

    /** yyyy-MM-dd */
    private String startDate;

    /** yyyy-MM-dd */
    private String endDate;

    /** NORMAL / MISSING */
    private String status;

    /** true 时强制只查当前登录用户上传的文件 */
    private Boolean onlyMine;
}