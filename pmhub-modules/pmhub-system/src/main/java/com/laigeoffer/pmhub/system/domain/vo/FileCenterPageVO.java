package com.laigeoffer.pmhub.system.domain.vo;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 文件管理中心分页结果。
 */
@Data
public class FileCenterPageVO {

    private List<FileCenterFileVO> list = new ArrayList<>();

    private Long total = 0L;

    private Integer pageNum = 1;

    private Integer pageSize = 10;

    private FileCenterStatsVO stats = new FileCenterStatsVO();
}