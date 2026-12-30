package com.laigeoffer.pmhub.project.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.laigeoffer.pmhub.project.domain.dto.TestStepDTO;
import lombok.Data;

import java.io.Serializable;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * 测试用例（归属团队共享用例库）。
 * <p>
 * case_no 在用例库内递增（TC-001、TC-002…），由 Service 生成，唯一约束兜底；
 * 回收站复用 deleted 标记，并记录删除人与删除时间。
 *
 * @author pmhub
 */
@TableName("tc_case")
@Data
public class TcCase implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    private String libraryId;

    private String moduleId;

    private String caseNo;

    private String title;

    /** P0/P1/P2/P3 */
    private String priority;

    /** FUNC功能 / API接口 / PERF性能 / COMPAT兼容 */
    private String caseType;

    private String precondition;

    private String remark;

    private Long maintainerId;

    private String maintainerName;

    private Integer enabled;

    private Integer deleted;

    private String deletedBy;

    private Date deletedTime;

    private String createdBy;

    private Date createdTime;

    private String updatedBy;

    private Date updatedTime;

    /** 所属模块名称，由 Service 回填，不落库到本表 */
    @TableField(exist = false)
    private String moduleName;

    /** 步骤明细，来自 tc_case_step，不落库到本表 */
    @TableField(exist = false)
    private List<TestStepDTO> steps;

    /** 自定义属性值：propertyId -> value */
    @TableField(exist = false)
    private Map<String, String> propertyValues;

    /** 关联工作项/缺陷摘要，不落库 */
    @TableField(exist = false)
    private List<Map<String, Object>> workItems;
}
