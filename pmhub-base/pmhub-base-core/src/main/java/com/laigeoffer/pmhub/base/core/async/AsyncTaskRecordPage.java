package com.laigeoffer.pmhub.base.core.async;

import java.util.ArrayList;
import java.util.List;

/**
 * 异步任务分页结果（SPI 返回）。
 *
 * @author pmhub
 */
public class AsyncTaskRecordPage {

    private List<AsyncTaskRecord> records = new ArrayList<>();
    private long total;

    public AsyncTaskRecordPage() {
    }

    public AsyncTaskRecordPage(List<AsyncTaskRecord> records, long total) {
        this.records = records == null ? new ArrayList<>() : records;
        this.total = total;
    }

    public List<AsyncTaskRecord> getRecords() {
        return records;
    }

    public void setRecords(List<AsyncTaskRecord> records) {
        this.records = records;
    }

    public long getTotal() {
        return total;
    }

    public void setTotal(long total) {
        this.total = total;
    }
}