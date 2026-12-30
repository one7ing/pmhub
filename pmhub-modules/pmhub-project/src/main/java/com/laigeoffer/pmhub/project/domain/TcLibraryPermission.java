package com.laigeoffer.pmhub.project.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;

/**
 * 用例库权限授权记录。
 *
 * @author pmhub
 */
@TableName("tc_library_permission")
@Data
public class TcLibraryPermission implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    private String libraryId;

    /** VIEW / CREATE / EDIT / DELETE / MANAGE_MODULE */
    private String permCode;

    /** ROLE / USER */
    private String subjectType;

    private String subjectId;

    private String subjectName;

    private String createdBy;

    private Date createdTime;
}