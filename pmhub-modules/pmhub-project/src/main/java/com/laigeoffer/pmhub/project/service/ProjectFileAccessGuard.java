package com.laigeoffer.pmhub.project.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.base.security.utils.SecurityUtils;
import com.laigeoffer.pmhub.project.domain.Project;
import com.laigeoffer.pmhub.project.domain.ProjectFile;
import com.laigeoffer.pmhub.project.domain.ProjectMember;
import com.laigeoffer.pmhub.project.domain.ProjectTask;
import com.laigeoffer.pmhub.project.mapper.ProjectMapper;
import com.laigeoffer.pmhub.project.mapper.ProjectMemberMapper;
import com.laigeoffer.pmhub.project.mapper.ProjectTaskMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * 项目文件权限判定。
 * <p>
 * 文件权限不按部门、角色或院领导数据范围放开，只认项目成员关系；
 * 删除等管理操作进一步限制为上传人或项目负责人。
 *
 * @author pmhub
 */
@Component
@RequiredArgsConstructor
public class ProjectFileAccessGuard {

    private static final String MEMBER_TYPE_PROJECT = "project";
    private static final Integer PROJECT_DELETED = 1;
    private static final Integer CREATOR_FLAG = 1;

    private final ProjectMapper projectMapper;
    private final ProjectMemberMapper projectMemberMapper;
    private final ProjectTaskMapper projectTaskMapper;

    /**
     * 获取当前登录用户ID，未登录时直接拒绝。
     */
    public Long currentUserId() {
        Long userId = SecurityUtils.getUserId();
        if (userId == null) {
            throw new ServiceException("登录已失效，请重新登录");
        }
        return userId;
    }

    /**
     * 校验当前用户是项目成员。
     */
    public Project assertProjectMember(String projectId) {
        Long userId = currentUserId();
        return assertProjectMember(projectId, userId);
    }

    /**
     * 校验指定用户是项目成员。
     */
    public Project assertProjectMember(String projectId, Long userId) {
        Project project = requireProject(projectId);
        if (userId == null) {
            throw new ServiceException("登录已失效，请重新登录");
        }
        Long count = projectMemberMapper.selectCount(new LambdaQueryWrapper<ProjectMember>()
                .eq(ProjectMember::getPtId, project.getId())
                .eq(ProjectMember::getType, MEMBER_TYPE_PROJECT)
                .eq(ProjectMember::getUserId, userId));
        if (count == null || count == 0) {
            throw new ServiceException("无权访问该项目文件");
        }
        return project;
    }

    /**
     * 任务附件先解析任务所属项目，再校验成员身份。
     */
    public Project assertTaskMember(String taskId) {
        if (StringUtils.isBlank(taskId)) {
            throw new ServiceException("任务ID不能为空");
        }
        ProjectTask task = projectTaskMapper.selectById(taskId);
        if (task == null || StringUtils.isBlank(task.getProjectId())) {
            throw new ServiceException("任务不存在或已删除");
        }
        return assertProjectMember(task.getProjectId());
    }

    /**
     * 校验文件访问权限。
     */
    public Project assertFileViewable(ProjectFile file) {
        if (file == null) {
            throw new ServiceException("文件不存在或已删除");
        }
        return assertProjectMember(resolveProjectId(file), currentUserId());
    }

    /**
     * 删除、改版本等管理操作：上传人或项目负责人可执行。
     */
    public void assertFileManageable(ProjectFile file) {
        Project project = assertFileViewable(file);
        Long userId = currentUserId();
        boolean uploader = Objects.equals(userId, file.getUserId())
                || Objects.equals(userId, file.getUploaderId());
        boolean leader = Objects.equals(userId, project.getUserId()) || isProjectCreator(project.getId(), userId);
        if (!uploader && !leader) {
            throw new ServiceException("仅上传人或项目负责人可以执行该操作");
        }
    }

    /**
     * 解析文件所属项目ID。任务文件优先使用冗余 projectId。
     */
    public String resolveProjectId(ProjectFile file) {
        if (StringUtils.isNotBlank(file.getProjectId())) {
            return file.getProjectId();
        }
        if (StringUtils.isNotBlank(file.getTaskId())) {
            ProjectTask task = projectTaskMapper.selectById(file.getTaskId());
            if (task != null) {
                return task.getProjectId();
            }
        }
        if (StringUtils.isNotBlank(file.getPtId()) && !"task".equals(file.getType())) {
            return file.getPtId();
        }
        if (StringUtils.isNotBlank(file.getPtId()) && "task".equals(file.getType())) {
            ProjectTask task = projectTaskMapper.selectById(file.getPtId());
            if (task != null) {
                return task.getProjectId();
            }
        }
        return null;
    }

    private Project requireProject(String projectId) {
        if (StringUtils.isBlank(projectId)) {
            throw new ServiceException("文件未关联有效项目");
        }
        Project project = projectMapper.selectById(projectId);
        if (project == null || PROJECT_DELETED.equals(project.getDeleted())) {
            throw new ServiceException("项目不存在或已删除");
        }
        return project;
    }

    private boolean isProjectCreator(String projectId, Long userId) {
        Long count = projectMemberMapper.selectCount(new LambdaQueryWrapper<ProjectMember>()
                .eq(ProjectMember::getPtId, projectId)
                .eq(ProjectMember::getType, MEMBER_TYPE_PROJECT)
                .eq(ProjectMember::getUserId, userId)
                .eq(ProjectMember::getCreator, CREATOR_FLAG));
        return count != null && count > 0;
    }
}
