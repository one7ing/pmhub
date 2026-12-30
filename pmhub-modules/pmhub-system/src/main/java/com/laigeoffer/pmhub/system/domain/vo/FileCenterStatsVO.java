package com.laigeoffer.pmhub.system.domain.vo;

import lombok.Data;

/**
 * 文件管理中心统计卡片数据。
 */
@Data
public class FileCenterStatsVO {

    private Long totalCount = 0L;

    private Long totalSize = 0L;

    private Long projectCount = 0L;

    private Long applyCount = 0L;

    private Long systemCount = 0L;
}