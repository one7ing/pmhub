package com.laigeoffer.pmhub.project.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;
import java.util.List;

/**
 * 测试用例功能模块树（按用例库隔离，最多 12 层）。
 *
 * @author pmhub
 */
@TableName("tc_module")
@Data
public class TcModule implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    private String libraryId;

    private String parentId;

    private String name;

    private Integer sortNo;

    private Integer deleted;

    private String createdBy;

    private Date createdTime;

    private String updatedBy;

    private Date updatedTime;

    /** 模块树子节点，不落库 */
    @TableField(exist = false)
    private List<TcModule> children;

    /** 模块下用例数（含子模块），不落库 */
    @TableField(exist = false)
    private Long caseCount;
}
