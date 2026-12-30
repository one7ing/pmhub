package com.laigeoffer.pmhub.base.core.async.dto;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 跨服务异步任务分页返回。
 *
 * @author pmhub
 */
public class AsyncTaskInnerPage implements Serializable {

    private static final long serialVersionUID = 1L;

    private List<AsyncTaskInnerItem> list = new ArrayList<>();
    private long total;

    public AsyncTaskInnerPage() {
    }

    public AsyncTaskInnerPage(List<AsyncTaskInnerItem> list, long total) {
        this.list = list == null ? new ArrayList<>() : list;
        this.total = total;
    }

    public List<AsyncTaskInnerItem> getList() {
        return list;
    }

    public void setList(List<AsyncTaskInnerItem> list) {
        this.list = list;
    }

    public long getTotal() {
        return total;
    }

    public void setTotal(long total) {
        this.total = total;
    }
}