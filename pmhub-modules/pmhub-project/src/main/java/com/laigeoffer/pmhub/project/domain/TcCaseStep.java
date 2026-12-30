package com.laigeoffer.pmhub.project.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

/**
 * 测试用例步骤。
 * <p>
 * 一行一步，step_no 从 1 开始，保存用例时整组重写（步骤行数本来就不多，
 * 差异更新反而要多做一轮比对，得不偿失）。
 *
 * @author pmhub
 */
@TableName("tc_case_step")
@Data
public class TcCaseStep implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.ASSIGN_UUID)
    private String id;

    private String caseId;

    private Integer stepNo;

    private String action;

    private String expected;
}
