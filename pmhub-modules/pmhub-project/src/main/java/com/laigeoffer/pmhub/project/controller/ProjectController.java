package com.laigeoffer.pmhub.project.controller;

import com.laigeoffer.pmhub.base.core.core.domain.AjaxResult;
import com.laigeoffer.pmhub.base.security.annotation.RequiresPermissions;
import com.laigeoffer.pmhub.project.domain.Project;
import com.laigeoffer.pmhub.project.domain.vo.project.ProjectReqVO;
import com.laigeoffer.pmhub.project.domain.vo.project.ProjectStatisticsResVO;
import com.laigeoffer.pmhub.project.domain.vo.project.ProjectVO;
import com.laigeoffer.pmhub.project.domain.vo.project.task.TaskReqVO;
import com.laigeoffer.pmhub.project.service.ProjectService;
import com.laigeoffer.pmhub.project.service.ProjectTaskService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * @author canghe
 * @date 2022-12-08 17:30
 */
@RestController
@RequestMapping("/project")
public class ProjectController {

    @Autowired
    private ProjectService projectService;
    @Autowired
    private ProjectTaskService projectTaskService;

    /**
     * 修改项目
     * @param project
     * @return
     */
    @RequiresPermissions("project:manage:edit")
    @PostMapping("/edit")
    public AjaxResult edit(@RequestBody Project project) {
        projectService.editProject(project);
        return AjaxResult.success();
    }

    /**
     * 项目列表
     * @param projectReqVO
     * @return
     */
    @RequiresPermissions("project:manage:list")
    @PostMapping("/list")
    public AjaxResult list(@RequestBody ProjectReqVO projectReqVO) {
        return AjaxResult.success(projectService.list(projectReqVO));
    }

    /**
     * 我的项目视图计数（全部 / 进行中 / 已结项 / 已终止）
     */
    @RequiresPermissions("project:manage:list")
    @PostMapping("/stage-counts")
    public AjaxResult stageCounts(@RequestBody(required = false) ProjectReqVO projectReqVO) {
        return AjaxResult.success(projectService.stageCounts(projectReqVO));
    }

    /**
     * 首页统计
     * @return
     */
//    @RequiresPermissions("project:manage:statistics")
    @GetMapping("/statistics")
    public AjaxResult statistics() {
        ProjectStatisticsResVO projectStatisticsResVO = new ProjectStatisticsResVO();
        // 项目总数
        projectStatisticsResVO.setProjectNum(projectService.countProjectNum());
        // 任务总数
        projectStatisticsResVO.setTaskNum(projectTaskService.countTaskNum());
        // 今日任务数
        projectStatisticsResVO.setTodayTaskNum(projectTaskService.queryTodayTaskNum());
        // 工作项逾期统计已下线，保留旧字段兼容旧前端响应
        projectStatisticsResVO.setOverdueTaskNum(0L);
        // 项目级到期统计：已逾期项目数 / 近 3 天到期项目数
        Map<String, Long> deadlineStats = projectService.countProjectDeadlineStats();
        projectStatisticsResVO.setOverdueProjectNum(deadlineStats.get("overdueProjectNum"));
        projectStatisticsResVO.setDueSoonProjectNum(deadlineStats.get("dueSoonProjectNum"));
        // 项目进度排行
        projectStatisticsResVO.setProjectRankVOList(projectService.queryProjectRankList());
        // 任务状态统计
        projectStatisticsResVO.setTaskStatisticsVOList(projectTaskService.queryTaskStatisticsList());
        return AjaxResult.success(projectStatisticsResVO);
    }

    /**
     * 查询与我有关的项目
     * @return
     */
//    @RequiresPermissions("project:manage:select")
    @GetMapping("/select")
    public AjaxResult queryMyProject() {
        return AjaxResult.success(projectService.queryMyProjectList());
    }

    /**
     * 查询所有项目
     * @return
     */
    @RequiresPermissions("project:manage:queryAllProject")
    @GetMapping("/queryAllProject")
    public AjaxResult queryAllProject() {
        return AjaxResult.success(projectService.queryAllProject());
    }

    /**
     * 进行中的项目
     * @return
     */
//    @RequiresPermissions("project:manage:doing")
    @GetMapping("/doing")
    public AjaxResult queryDoingProject() {
        return AjaxResult.success(projectService.queryDoingProject());
    }

    /**
     * 删除项目
     * @param projectVO
     * @return
     */
    @RequiresPermissions("project:manage:delete")
    @DeleteMapping("/delete")
    public AjaxResult deleteProject(@RequestBody ProjectVO projectVO) {
        return AjaxResult.success(projectService.deleteProject(projectVO));
    }

    /**
     * 项目详情
     * @param projectVO
     * @return
     */
    @RequiresPermissions("project:manage:detail")
    @PostMapping("/detail")
    public AjaxResult detail(@RequestBody ProjectVO projectVO) {

        return AjaxResult.success(projectService.detail(projectVO.getProjectId()));
    }

    /**
     * 项目归档
     * @param projectVO
     * @return
     */
    @RequiresPermissions("project:manage:archive")
    @PostMapping("/archive")
    public AjaxResult archived(@RequestBody ProjectVO projectVO) {
        projectService.archived(projectVO.getProjectId());
        return AjaxResult.success();
    }

    /**
     * 取消项目归档
     * @param projectVO
     * @return
     */
    @RequiresPermissions("project:manage:cancelArchive")
    @PostMapping("/cancelArchive")
    public AjaxResult cancelArchived(@RequestBody ProjectVO projectVO) {
        projectService.cancelArchived(projectVO.getProjectId());
        return AjaxResult.success();
    }

    /**
     * 退出项目
     * @param projectVO
     * @return
     */
    @RequiresPermissions("project:manage:quit")
    @PostMapping("/quit")
    public AjaxResult quit(@RequestBody ProjectVO projectVO) {
        projectService.quit(projectVO.getProjectId());
        return AjaxResult.success();
    }

    /**
     * 项目详情-任务列表
     * @param taskReqVO
     * @return
     */
    @RequiresPermissions("project:detail:taskList")
    @PostMapping("/detail/taskList")
    public AjaxResult taskList(@RequestBody TaskReqVO taskReqVO) {

        return AjaxResult.success(projectTaskService.taskList(taskReqVO));
    }
    // 原来的 /updateApprovalSet（写 Flowable 审批设置）和 /startProjectApprove（启动 Flowable 流程实例）
    // 两个接口已删除：项目审批改由 /workflow/apply 这套自研三级审批承担，
    // 前端不再需要调用这两个口子。

}
