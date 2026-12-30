package com.laigeoffer.pmhub.monitor.alert.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 历史告警分页响应，沿用项目统一分页结构 {@code { list, total }}。
 *
 * @author pmhub
 */
@Data
public class AlertHistoryVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private List<AlertDetailVO> list = new ArrayList<>();

    private long total;

    public AlertHistoryVO() {
    }

    public AlertHistoryVO(List<AlertDetailVO> list, long total) {
        this.list = list == null ? new ArrayList<>() : list;
        this.total = total;
    }
}