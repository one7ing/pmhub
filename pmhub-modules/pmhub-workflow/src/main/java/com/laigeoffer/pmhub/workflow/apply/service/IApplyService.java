package com.laigeoffer.pmhub.workflow.apply.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApproveDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApplyQueryDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApplySaveDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApplySubmitDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApplyDashboardVO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApplyExportVO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApplyVO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.TimelineVO;

import java.util.List;

/**
 * 项目申报与三级审批。
 * <p>
 * 接口只暴露"业务动作"，不暴露"改状态"。
 * 外面没有 setStatus 这种口子，所有状态变化都必须走这几个方法，
 * 也就必须走状态机——这是自研流程能保证不乱的前提。
 *
 * @author pmhub
 */
public interface IApplyService {

    /**
     * 保存草稿（新建或修改）。
     *
     * @return 申报单 id
     */
    String save(ApplySaveDTO dto);

    /**
     * 提交申报，进入第一级审批。审批人由审批流配置决定，入参不再需要选择审批人。
     *
     * @param dto 兼容入参，提交时忽略其中审批人字段
     */
    void submit(String id, ApplySubmitDTO dto);

    /**
     * 通过当前这一级。
     */
    void approve(String id, ApproveDTO dto);

    /**
     * 驳回，退回申请人。
     */
    void reject(String id, ApproveDTO dto);

    /**
     * 申请人撤回，退回草稿。
     */
    void withdraw(String id);

    /**
     * 申请人删除草稿或被驳回的申报记录；审批中、已通过的单据不能删。
     */
    void remove(String id);

    /**
     * 申报列表。能看到什么范围由登录人角色决定。
     */
    IPage<ApplyVO> page(ApplyQueryDTO query);

    /**
     * 申报列表导出 Excel。数据范围与列表一致。
     */
    java.util.List<ApplyExportVO> export(ApplyQueryDTO query);

    /**
     * 我的待办：卡在"我"手上、等我审的单子。
     */
    IPage<ApplyVO> todo(ApplyQueryDTO query);

    /**
     * 申报详情。会校验有没有权限看。
     */
    ApplyVO detail(String id);

    /**
     * 草稿/历史单据的表单结构：优先返回保存时快照，没有快照时取当前类型配置。
     */
    List<com.laigeoffer.pmhub.workflow.apply.domain.dto.FormFieldDTO> formSchema(String id);

    /**
     * 审批轨迹。按轮次和级别排序，一人一行；包含历史轮次。
     */
    List<TimelineVO> timeline(String id);

    /**
     * 我的待办数量，首页角标用。
     */
    int countTodo();

    /**
     * 首页工作台数据。
     * <p>
     * 一个接口给全：四个指标 + 两张图的数据 + 最近 5 条申报。
     * 范围按当前登录人的角色算，学生/辅导员/校领导看到的数字不一样。
     */
    ApplyDashboardVO dashboard();
}