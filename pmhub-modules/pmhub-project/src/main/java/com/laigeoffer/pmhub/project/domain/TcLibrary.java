package com.laigeoffer.pmhub.project.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 团队共享用例库。
 *
 * @author pmhub
 */
@TableName("tc_library")
@Data
public class TcLibrary implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    private String name;

    private String propertyConfigId;

    private Integer deleted;

    private String createdBy;

    private Date createdTime;

    private String updatedBy;

    private Date updatedTime;

    /** 用例数量（列表展示用，不落库） */
    @TableField(exist = false)
    private Long caseCount;

    /** 当前用户是否已收藏（列表展示用，不落库） */
    @TableField(exist = false)
    private Boolean favorite;
}