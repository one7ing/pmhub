package com.laigeoffer.pmhub.monitor.threadpools.dto;

import com.laigeoffer.pmhub.base.core.monitor.thread.ThreadPoolMetricVO;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 单个实例线程池指标及采集状态。
 *
 * @author pmhub
 */
@Data
public class ThreadPoolInstanceVO {

    /** 实例是否提供线程池监控接口。 */
    private boolean supported;

    /** 本次是否成功取到数据。 */
    private boolean available;

    /** 面向使用者的说明；正常为空。 */
    private String message;

    private List<ThreadPoolMetricVO> list = new ArrayList<>();

    public static ThreadPoolInstanceVO ok(List<ThreadPoolMetricVO> pools) {
        ThreadPoolInstanceVO vo = new ThreadPoolInstanceVO();
        vo.setSupported(true);
        vo.setAvailable(true);
        vo.setList(pools == null ? new ArrayList<>() : pools);
        return vo;
    }

    public static ThreadPoolInstanceVO unsupported() {
        ThreadPoolInstanceVO vo = new ThreadPoolInstanceVO();
        vo.setSupported(false);
        vo.setAvailable(false);
        vo.setMessage("该服务暂未接入线程池指标");
        return vo;
    }

    public static ThreadPoolInstanceVO unavailable(String message) {
        ThreadPoolInstanceVO vo = new ThreadPoolInstanceVO();
        vo.setSupported(true);
        vo.setAvailable(false);
        vo.setMessage(message);
        return vo;
    }
}
