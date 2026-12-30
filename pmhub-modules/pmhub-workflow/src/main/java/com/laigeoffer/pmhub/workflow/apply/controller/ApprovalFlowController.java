package com.laigeoffer.pmhub.workflow.apply.controller;

import com.laigeoffer.pmhub.base.security.annotation.RequiresPermissions;
import com.laigeoffer.pmhub.base.core.core.controller.BaseController;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.workflow.apply.domain.ApprovalFlowNode;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApprovalTypeSaveDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApprovalTypeStatusDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.FlowSaveDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApprovalFlowVO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApprovalTypeBriefVO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApprovalTypeVO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApprovalUserOptionVO;
import com.laigeoffer.pmhub.workflow.apply.service.IApprovalFlowService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 审批类型与流程配置接口。
 *
 * @author pmhub
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/workflow/approval-flow")
public class ApprovalFlowController extends BaseController {

    private final IApprovalFlowService flowService;

    /**
     * 审批类型管理列表，不返回节点。
     *
     * @param keyword 类型名称或编码关键字
     * @param status  0 启用 1 停用
     * @return 类型列表
     */
    @GetMapping("/list")
    public R<List<ApprovalTypeVO>> list(@RequestParam(required = false) String keyword,
                                        @RequestParam(required = false) Integer status) {
        return R.ok(flowService.listTypes(keyword, status));
    }

    /**
     * 启用的审批类型，给发起申报下拉。
     *
     * @return 启用类型简要列表
     */
    @GetMapping("/enabled")
    public R<List<ApprovalTypeBriefVO>> enabled() {
        return R.ok(flowService.listEnabledTypes());
    }

    /**
     * 读配置。节点的顺序就是审批顺序。
     */
    @GetMapping
    public R<ApprovalFlowVO> get(@RequestParam(required = false) String flowKey) {
        return R.ok(flowService.get(flowKey));
    }

    /**
     * 当前生效的节点（旧接口，M3 重新定义）。
     */
    @GetMapping("/active")
    public R<List<ApprovalFlowNode>> active() {
        return R.ok(flowService.activeNodes());
    }

    /**
     * 保存审批类型基础信息、表单与终审动作。
     *
     * @param dto 类型保存入参
     * @return 操作结果
     */
    @RequiresPermissions("workflow:flow:manage")
    @PostMapping("/type/save")
    public R<Void> saveType(@RequestBody ApprovalTypeSaveDTO dto) {
        flowService.saveType(dto);
        return R.ok();
    }

    /**
     * 启停审批类型。
     *
     * @param dto id 与目标状态
     * @return 操作结果
     */
    @RequiresPermissions("workflow:flow:manage")
    @PostMapping("/type/status")
    public R<Void> changeStatus(@RequestBody ApprovalTypeStatusDTO dto) {
        if (dto == null) {
            return R.fail("审批类型参数不能为空");
        }
        flowService.changeTypeStatus(dto.getId(), dto.getStatus());
        return R.ok();
    }

    /**
     * 删除自建且无申报单的审批类型。
     *
     * @param id 类型主键
     * @return 操作结果
     */
    @RequiresPermissions("workflow:flow:manage")
    @DeleteMapping("/type/{id}")
    public R<Void> deleteType(@PathVariable("id") Long id) {
        flowService.deleteType(id);
        return R.ok();
    }

    /**
     * 指定人员下拉选项。
     *
     * @param keyword 姓名、账号或部门关键字，可空
     * @return 启用用户选项
     */
    @GetMapping("/user-options")
    public R<List<ApprovalUserOptionVO>> userOptions(@RequestParam(required = false) String keyword) {
        return R.ok(flowService.userOptions(keyword));
    }

    /**
     * 承担部门下拉选项，所有登录用户可访问，避免普通用户被部门管理权限拦截。
     *
     * @return 部门选项
     */
    @GetMapping("/dept-options")
    public R<List<com.laigeoffer.pmhub.workflow.apply.domain.vo.ApprovalDeptOptionVO>> deptOptions() {
        return R.ok(flowService.deptOptions());
    }

    /**
     * 保存整条流程节点配置。
     *
     * @param dto 流程编码与节点清单
     * @return 操作结果
     */
    @RequiresPermissions("workflow:flow:manage")
    @PostMapping("/nodes/save")
    public R<Void> saveNodes(@RequestBody FlowSaveDTO dto) {
        flowService.saveNodes(dto);
        return R.ok();
    }
}