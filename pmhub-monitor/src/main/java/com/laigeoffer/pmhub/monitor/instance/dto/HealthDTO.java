package com.laigeoffer.pmhub.monitor.instance.dto;

import lombok.Data;

import java.util.List;

/**
 * 实例健康明细。
 *
 * @author pmhub
 */
@Data
public class HealthDTO {

    /** 整体状态：UP / DOWN / UNKNOWN */
    private String status;

    /** 组件明细：db / redis / diskSpace / ping 等 */
    private List<Component> components;

    /**
     * 单个健康组件。
     */
    @Data
    public static class Component {

        /** 组件名，如 db、redis、diskSpace、ping */
        private String name;

        /** 组件状态 */
        private String status;

        /** 组件详情摘要 */
        private String detail;
    }
}
