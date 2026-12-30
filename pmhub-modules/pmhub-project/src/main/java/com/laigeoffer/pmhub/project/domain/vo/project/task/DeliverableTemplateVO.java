package com.laigeoffer.pmhub.project.domain.vo.project.task;

import com.laigeoffer.pmhub.base.core.annotation.Excel;

/**
 * 任务交付物模板 Excel 模型。
 * <p>
 * 任务交付物模板默认由该模型动态生成，不依赖服务器上的静态 xlsx 文件。
 *
 * @author pmhub
 */
public class DeliverableTemplateVO {

    @Excel(name = "任务名称(必填)", prompt = "填写该项目下的任务名称")
    private String taskName;

    @Excel(name = "交付物名称(必填)", prompt = "填写交付物名称，例如 需求规格说明书")
    private String deliverableName;

    @Excel(name = "交付物类型(必填)", combo = {"文档", "代码", "数据", "设计", "其他"},
            prompt = "请选择交付物类型")
    private String deliverableType;

    @Excel(name = "提交说明", prompt = "可填写版本、验收要点或提交说明")
    private String remark;

    public String getTaskName() {
        return taskName;
    }

    public void setTaskName(String taskName) {
        this.taskName = taskName;
    }

    public String getDeliverableName() {
        return deliverableName;
    }

    public void setDeliverableName(String deliverableName) {
        this.deliverableName = deliverableName;
    }

    public String getDeliverableType() {
        return deliverableType;
    }

    public void setDeliverableType(String deliverableType) {
        this.deliverableType = deliverableType;
    }

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
    }
}