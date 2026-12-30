package com.laigeoffer.pmhub.project.controller;

import com.laigeoffer.pmhub.base.core.core.domain.AjaxResult;
import com.laigeoffer.pmhub.base.core.enums.ProjectStatusEnum;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.base.core.utils.poi.ExcelUtil;
import com.laigeoffer.pmhub.base.security.annotation.RequiresPermissions;
import com.laigeoffer.pmhub.project.domain.Project;
import com.laigeoffer.pmhub.project.domain.ProjectTask;
import com.laigeoffer.pmhub.project.domain.vo.project.ProjectVO;
import com.laigeoffer.pmhub.project.domain.vo.project.log.LogReqVO;
import com.laigeoffer.pmhub.project.domain.vo.project.task.*;
import com.laigeoffer.pmhub.project.service.ProjectTaskService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;


/**
 * @author canghe
 * @date 2022-12-09 17:50
 */
@RestController
@RequestMapping("/project")
public class ProjectTaskController {

    @Autowired
    private ProjectTaskService projectTaskService;

    @Autowired
    private com.laigeoffer.pmhub.project.async.AsyncTaskService asyncTaskService;

    /**
     * 首页-我的任务
     * @param taskReqVO
     * @return
     */
    @PostMapping("/queryMyTaskList")
//    @RequiresPermissions("project:task:queryMyTaskList")
    public AjaxResult queryMyTaskList(@RequestBody TaskReqVO taskReqVO) {
        return AjaxResult.success(projectTaskService.queryMyTaskList(taskReqVO));
    }

    /**
     * 概况-任务概况
     * @param projectVO
     * @return
     */
    @PostMapping("/task/situation")
    @RequiresPermissions("project:task:situation")
    public AjaxResult queryTaskStatusStats(@RequestBody ProjectVO projectVO) {
        return AjaxResult.success(projectTaskService.queryTaskStatusStats(projectVO));
    }
    /**
     * 删除任务
     * @param taskIdsVO
     * @return
     */
    @DeleteMapping("/task/delete")
    @RequiresPermissions("project:task:delete")
    public AjaxResult deleteTask(@RequestBody TaskIdsVO taskIdsVO) {
        List<ProjectTask> projectTasks = projectTaskService.listByIds(taskIdsVO.getTaskIdList());
        List<String> projectIds = projectTasks.stream().map(ProjectTask::getProjectId).distinct().collect(Collectors.toList());
        List<Project> projects = projectTaskService.queryProjectsStatus(projectIds);
        Map<String, List<Project>> map = projects.stream().collect(Collectors.groupingBy(Project::getId));
        StringBuilder projectMsg = new StringBuilder();
        projectTasks.forEach(projectTask -> {
            List<Project> list = map.get(projectTask.getProjectId());
            if (ProjectStatusEnum.PAUSE.getStatus().equals(list.get(0).getStatus())) {
                projectMsg.append(projectTask.getTaskName()).append(",");
            }
        });
        if (StringUtils.isNotBlank(projectMsg.toString())) {
            throw new ServiceException("[" + projectMsg.substring(0, projectMsg.toString().length() - 1) + "]" + "归属项目已暂停，无法删除任务");
        }
        projectTaskService.deleteTask(taskIdsVO);
        return AjaxResult.success();
    }
    /**
     * 概况-任务详情
     * @param taskReqVO
     * @return
     */
    @PostMapping("/task/detail")
    @RequiresPermissions("project:task:detail")
    public AjaxResult detail(@RequestBody TaskReqVO taskReqVO) {
        return AjaxResult.success(projectTaskService.detail(taskReqVO));
    }

    /**
     * 任务详情-查询执行人
     * @param taskReqVO
     * @return
     */
    @PostMapping("/task/queryExecutorList")
    @RequiresPermissions("project:task:queryExecutorList")
    public AjaxResult queryExecutorList(@RequestBody TaskReqVO taskReqVO) {
        return AjaxResult.success(projectTaskService.queryExecutorList(taskReqVO));
    }

    /**
     * 添加任务
     * @param taskReqVO
     * @return
     */
    @RequiresPermissions("project:task:add")
    @PostMapping("/task/add")
    public AjaxResult add(@RequestBody TaskReqVO taskReqVO) {
        return AjaxResult.success(projectTaskService.add(taskReqVO));
    }
    /**
     * 添加子任务
     * @param taskReqVO
     * @return
     */
    @RequiresPermissions("project:task:addChildTask")
    @PostMapping("/task/addChildTask")
    public AjaxResult addChildTask(@RequestBody TaskReqVO taskReqVO) {
        return AjaxResult.success(projectTaskService.add(taskReqVO));
    }

    /**
     * 修改任务
     * @param taskReqVO
     * @return
     */
    @RequiresPermissions("project:task:edit")
    @PostMapping("/task/edit")
    public AjaxResult edit(@RequestBody TaskReqVO taskReqVO) {
        projectTaskService.edit(taskReqVO);
        return AjaxResult.success();
    }

    /**
     * 我的任务列表
     * @param taskReqVO
     * @return
     */
    @RequiresPermissions("project:task:list")
    @PostMapping("/task/list")
    public AjaxResult list(@RequestBody TaskReqVO taskReqVO) {
        return AjaxResult.success(projectTaskService.list(taskReqVO));
    }

    /**
     * 工作项类型分组计数（需求 / 任务 / 缺陷）
     */
    @RequiresPermissions("project:task:list")
    @PostMapping("/task/type-counts")
    public AjaxResult typeCounts(@RequestBody(required = false) TaskReqVO taskReqVO) {
        return AjaxResult.success(projectTaskService.typeCounts(taskReqVO));
    }
    /**
     * 查询子任务
     * @param taskReqVO
     * @return
     */
    @RequiresPermissions("project:task:queryChildTask")
    @PostMapping("/task/queryChildTask")
    public AjaxResult queryChildTask(@RequestBody TaskReqVO taskReqVO) {
        return AjaxResult.success(projectTaskService.queryChildTask(taskReqVO));
    }

    /**
     * 任务交付物模板下载
     * @throws IOException
     */
    @PostMapping("/task/file/downloadTemplate")
    public void downloadTemplate(@RequestParam("taskId") String taskId, HttpServletResponse response) throws IOException {
        projectTaskService.downloadTemplate(taskId, response);
    }
    /**
     * 任务模板下载
     * @throws IOException
     */
    @PostMapping("/task/downloadTaskTemplate")
    @RequiresPermissions("project:task:import")
    public void downloadTaskTemplate(HttpServletResponse response) {
        new ExcelUtil<>(TaskExcelVO.class).importTemplateExcel(response, "任务导入模板");
    }

    /**
     * 概况-任务燃尽图
     * @param projectVO
     * @return
     */
    @PostMapping("/task/burnDownChart")
    public AjaxResult burnDownChart(@RequestBody ProjectVO projectVO) {
        return AjaxResult.success(projectTaskService.burnDownChart(projectVO));
    }
    /**
     * 添加评论
     * @param taskCommentVO
     * @return
     */
    @RequiresPermissions("project:task:addComment")
    @PostMapping("/task/addComment")
    public AjaxResult addComment(@RequestBody TaskCommentVO taskCommentVO) {
        projectTaskService.addComment(taskCommentVO);
        return AjaxResult.success();
    }
    /**
     * 查询任务成员
     * @param projectTaskReqVO
     * @return
     */
    @PostMapping("/task/queryUserList")
    public AjaxResult queryUserList(@RequestBody ProjectTaskReqVO projectTaskReqVO) {
        return AjaxResult.success(projectTaskService.queryUserList(projectTaskReqVO));
    }

    /**
     * 任务动态
     * @param logReqVO
     * @return
     */
    @PostMapping("/task/log/list")
    @RequiresPermissions("project:task:logList")
    public AjaxResult queryTaskLogList(@RequestBody LogReqVO logReqVO) {
        return AjaxResult.success(projectTaskService.queryTaskLogList(logReqVO));
    }

    /**
     * 异步导出全部任务。
     */
    @PostMapping("/task/exportAll")
    public AjaxResult exportAll() {
        return AjaxResult.success("导出任务已创建，可在任务中心下载",
                asyncTaskService.submitTaskExportAll());
    }

    /**
     * 异步导出选中任务。
     */
    @PostMapping("/task/export")
    public AjaxResult export(@RequestParam("taskIds") String taskIds) {
        if (StringUtils.isEmpty(taskIds)) {
            return AjaxResult.error("请选择需要导出的任务");
        }
        java.util.List<String> ids = java.util.Arrays.stream(taskIds.split(","))
                .map(String::trim)
                .filter(StringUtils::isNotEmpty)
                .collect(java.util.stream.Collectors.toList());
        return AjaxResult.success("导出任务已创建，可在任务中心下载",
                asyncTaskService.submitSelectedTaskExport(ids));
    }

    /**
     * 导入任务
     * @param file
     * @return
     */
    @PostMapping("/task/import")
    @RequiresPermissions("project:task:import")
    public AjaxResult importData(@RequestParam("file") MultipartFile file) {
        return AjaxResult.success("导入任务已创建，可在任务中心查看结果",
                asyncTaskService.submitTaskImport(file));
    }

    // 原来的 /task/updateApprovalSet、/startTaskApprove、/task/insertApprovalSet
    // 三个接口已删除：它们都是给 Flowable 配流程定义、启动流程实例用的。
    // 审批改成自研三级审批之后（/workflow/apply），任务粒度不再挂审批流程，
    // 项目申报的审批走申报单那条线。

}
