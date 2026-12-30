package com.laigeoffer.pmhub.project.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * 测试报告。
 * <p>
 * 报告只保存「模板 + 关联计划 + 测试人员/起止日期/总结」，所有统计数字在打开详情时
 * 按关联计划实时聚合（不留痕）；snapshot_json 列已停用。
 *
 * @author pmhub
 */
@TableName("tc_report")
@Data
public class TcReport implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    private String projectId;

    private String templateId;

    private String name;

    private String testerName;

    private Date startDate;

    private Date endDate;

    private String summary;

    private Integer deleted;

    private String createdBy;

    private Date createdTime;

    private String updatedBy;

    private Date updatedTime;

    /** 关联计划名称（列表页展示用，不落库） */
    @TableField(exist = false)
    private List<String> planNames;

    /** 关联计划 ID（列表页展示用，不落库） */
    @TableField(exist = false)
    private List<String> planIds;

    /** 关联项目名称（列表页展示用，不落库） */
    @TableField(exist = false)
    private String projectName;

    /** 实时聚合快照（详情接口返回，不落库） */
    @TableField(exist = false)
    private Map<String, Object> snapshot;
}
