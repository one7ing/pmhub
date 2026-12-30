package com.laigeoffer.pmhub.project.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.laigeoffer.pmhub.project.domain.Project;
import com.laigeoffer.pmhub.project.domain.ProjectTask;
import com.laigeoffer.pmhub.project.domain.vo.project.task.TaskExportVO;
import com.laigeoffer.pmhub.project.domain.vo.project.task.TaskNotifyDTO;
import com.laigeoffer.pmhub.project.domain.vo.project.task.TaskReqVO;
import com.laigeoffer.pmhub.project.domain.vo.project.task.TaskResVO;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

/**
 * @author canghe
 * @date 2022-12-12 14:34
 */
public interface ProjectTaskMapper extends BaseMapper<ProjectTask> {

    List<TaskResVO> queryMyCreatedTaskList(@Param("projectId") String projectId, @Param("username") String username);
    List<TaskResVO> queryMyExecutedTaskList(@Param("projectId") String projectId, @Param("userId") Long userId);
    List<TaskResVO> queryMyPartookTaskList(@Param("projectId") String projectId, @Param("userId") Long userId);
    TaskResVO detail(@Param("taskId") String taskId);
    List<TaskResVO> queryChildTask(@Param("taskId") String taskId);
    List<TaskResVO> list(@Param("data") TaskReqVO taskReqVO,
                         @Param("userId") Long userId,
                         @Param("username") String username,
                         @Param("scopeType") String scopeType,
                         @Param("scopeDeptIds") Collection<Long> scopeDeptIds);

    /**
     * 按工作项类型分组计数，筛选条件与 {@link #list} 完全一致（不含分页）。
     */
    List<java.util.Map<String, Object>> countByType(@Param("data") TaskReqVO taskReqVO,
                                                    @Param("userId") Long userId,
                                                    @Param("username") String username,
                                                    @Param("scopeType") String scopeType,
                                                    @Param("scopeDeptIds") Collection<Long> scopeDeptIds);
    List<TaskResVO> taskList(@Param("data") TaskReqVO taskReqVO);
    List<TaskExportVO> exportAll(@Param("userId") Long userId);
    List<TaskExportVO> exportAllPage(@Param("userId") Long userId,
                                     @Param("offset") long offset,
                                     @Param("pageSize") int pageSize);
    List<TaskExportVO> export(@Param("taskIdList") List<String> taskIdList);
    String queryVxUserName(@Param("userId") Long userId);

    String queryApproved(@Param("taskId") String taskId);
    Integer queryProjectStatus(@Param("projectId") String projectId);
    List<Project> queryProjectsStatus(@Param("projectIds") List<String> projectIds);

    /**
     * 项目内当前最大工作项序号，用于生成 identifier
     */
    @Select("select coalesce(max(seq_no), 0) from pmhub_project_task where project_id = #{projectId} and deleted = 0")
    int selectMaxSeqNo(@Param("projectId") String projectId);

}
