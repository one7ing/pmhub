package com.laigeoffer.pmhub.project.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.github.pagehelper.PageInfo;
import com.laigeoffer.pmhub.project.domain.vo.project.*;
import com.laigeoffer.pmhub.project.domain.Project;
import com.laigeoffer.pmhub.project.domain.dto.ApplyToProjectDTO;

import java.util.List;

/**
 * @author canghe
 * @date 2022-12-13 10:07
 */
public interface ProjectService extends IService<Project> {

    /**
     * 查询所有项目进度排行
     *
     * @return
     */
    List<ProjectRankVO> queryProjectRankList();

    /**
     * 查询与我有关的项目
     *
     * @return
     */
    List<ProjectVO> queryMyProjectList();

    /**
     * 删除项目
     *
     * @param projectVO
     * @return
     */
    int deleteProject(ProjectVO projectVO);

    ProjectResVO detail(String projectId);

    List<DoingProjectVO> queryDoingProject();

    
    PageInfo<ProjectResVO> list(ProjectReqVO projectReqVO);

    /**
     * 我的项目视图计数：全部 / 进行中 / 已结项 / 已终止
     */
    java.util.Map<String, Object> stageCounts(ProjectReqVO projectReqVO);

    void archived(String projectId);

    void cancelArchived(String projectId);

    void quit(String projectId);

    void editProject(Project project);

    List<ProjectVO> queryAllProject();

    Long countProjectNum();

    /**
     * 项目级到期统计：返回 overdueProjectNum / dueSoonProjectNum。
     * 数据范围与“我的项目”列表一致（SELF）。
     */
    java.util.Map<String, Long> countProjectDeadlineStats();

    /**
     * 审批通过后，用申报单建正式项目（内部服务调用，没有登录态）。
     * <p>
     * 必须幂等：同一张申报单调多少次，最多只建一个项目。
     * 靠 pmhub_project.apply_no 的唯一索引 + 先查后建实现。
     *
     * @param dto 申报单信息
     * @return 建出来的（或已存在的）项目 id
     */
    String createFromApply(ApplyToProjectDTO dto);

    /**
     * 按项目 id 查简要信息，供内部服务校验项目是否存在。
     *
     * @param projectId 项目 id
     * @return 项目简要信息，不存在或已删除时抛业务异常
     */
    ProjectBriefVO brief(String projectId);

}
