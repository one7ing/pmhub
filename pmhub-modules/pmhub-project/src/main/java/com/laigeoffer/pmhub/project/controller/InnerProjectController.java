package com.laigeoffer.pmhub.project.controller;

import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.security.annotation.InnerAuth;
import com.laigeoffer.pmhub.project.domain.dto.ApplyToProjectDTO;
import com.laigeoffer.pmhub.project.domain.dto.ProjectBudgetAdjustDTO;
import com.laigeoffer.pmhub.project.domain.vo.project.ProjectBriefVO;
import com.laigeoffer.pmhub.project.domain.vo.project.ProjectBudgetAdjustVO;
import com.laigeoffer.pmhub.project.service.ProjectBudgetAdjustService;
import com.laigeoffer.pmhub.project.service.ProjectService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 只给内部服务调用的项目接口。
 * <p>
 * 单独一个 Controller，不塞进 ProjectController 里，有两个原因：
 * 1) 这里的接口不需要登录态、不能用 SecurityUtils，和对外接口的假设完全不一样，
 * 混在一起迟早有人在新方法里顺手写一句 SecurityUtils.getUserId() 然后炸掉；
 * 2) @InnerAuth 是方法级注解，单独放一个类，翻代码时一眼就能看出"这个类的接口不对外"。
 *
 * @author pmhub
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/project/inner")
public class InnerProjectController {

    private final ProjectService projectService;
    private final ProjectBudgetAdjustService projectBudgetAdjustService;

    /**
     * 查询项目简要信息，供审批服务校验预算申报的关联项目。
     *
     * @param projectId 项目 id
     * @return 项目简要信息
     */
    @InnerAuth
    @GetMapping("/projectBrief")
    public R<ProjectBriefVO> projectBrief(@RequestParam("projectId") String projectId) {
        try {
            // 返回项目 id、名称与当前预算供调用方校验和快照
            return R.ok("操作成功", projectService.brief(projectId));
        } catch (Exception e) {
            log.error("[项目查询] 项目 {} 简要信息查询失败", projectId, e);
            // 用 fail(code, msg) 保留具体失败原因给审批服务判断
            return R.fail(500, e.getMessage());
        }
    }

    /**
     * 审批通过后，按预算申报单为项目追加预算。
     * <p>
     * 沿用立项接口约定：幂等、失败返回 {@code R.fail(code, msg)} 保留具体原因给工作流记录。
     *
     * @param dto 预算调整入参
     * @return 调整结果（记录 id、调整前后预算）
     */
    @InnerAuth
    @PostMapping("/adjustBudget")
    public R<ProjectBudgetAdjustVO> adjustBudget(@RequestBody ProjectBudgetAdjustDTO dto) {
        try {
            // 两参 ok 避免与 ok(String msg) 重载歧义
            return R.ok("操作成功", projectBudgetAdjustService.adjust(dto));
        } catch (Exception e) {
            log.error("[预算调整] 申报单 {} 预算调整失败", dto == null ? null : dto.getApplyId(), e);
            return R.fail(500, e.getMessage());
        }
    }

    /**
     * 查询预算申报的落地记录，供申报详情展示调整前后金额。
     *
     * @param applyId 预算申报单 id
     * @return 调整记录，未落地时 data 为空
     */
    @InnerAuth
    @GetMapping("/budget-adjust")
    public R<ProjectBudgetAdjustVO> budgetAdjust(@RequestParam("applyId") String applyId) {
        try {
            return R.ok("操作成功", projectBudgetAdjustService.getByApplyId(applyId));
        } catch (Exception e) {
            log.error("[预算调整] 申报单 {} 查询落地记录失败", applyId, e);
            return R.fail(500, e.getMessage());
        }
    }

    /**
     * 审批通过后，用申报单建正式项目。
     * <p>
     * 调用方是 pmhub-workflow 的立项补偿链路，可能重复调用（超时重发、定时重试、人工补建），
     * 所以这里必须幂等：同一张申报单只会建出一个项目，重复调用返回同一个 id。
     * <p>
     * 失败时返回 {@code R.fail(原因)} 而不是抛出去：
     * 抛出去会被全局异常处理器转成 500，Feign 那边只能拿到一句 "FeignException"，
     * 真正的失败原因就丢了。而失败原因是要落进 project_sync_error 给运维看的。
     *
     * @param dto 申报单信息
     * @return 项目 id
     */
    @InnerAuth
    @PostMapping("/createFromApply")
    public R<String> createFromApply(@RequestBody ApplyToProjectDTO dto) {
        try {
            // 必须写成 ok(msg, data) 两个参数的形式，不能写 R.ok(projectId)。
            // R 里同时有 ok(String msg) 和 ok(T data)，传一个 String 时编译器会挑更具体的
            // ok(String msg)——项目 id 就跑到 msg 里去了，data 是 null。
            // 调用方按 data 判成功，于是"建项目成功了，但被当成失败重试"，
            // 而且失败原因字段里存的是那个项目 id。这个坑线上排查要半天。
            String projectId = projectService.createFromApply(dto);
            return R.ok("操作成功", projectId);
        } catch (Exception e) {
            log.error("[立项] 申报单 {} 建项目失败", dto.getApplyNo(), e);
            // 同理，fail 也是 fail(String msg) 与 fail(T data) 并存，必须走 fail(code, msg)
            return R.fail(500, e.getMessage());
        }
    }
}
