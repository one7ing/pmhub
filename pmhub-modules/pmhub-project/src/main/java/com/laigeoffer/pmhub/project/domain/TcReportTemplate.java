package com.laigeoffer.pmhub.project.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 测试报告模板。
 *
 * @author pmhub
 */
@TableName("tc_report_template")
@Data
public class TcReportTemplate implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    private String name;

    private Integer isDefault;

    private String componentsJson;

    private Integer deleted;

    private String createdBy;

    private Date createdTime;

    private String updatedBy;

    private Date updatedTime;
}