package com.laigeoffer.pmhub.project.service.impl;

import com.laigeoffer.pmhub.base.core.utils.PageLimits;
import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.conditions.update.LambdaUpdateChainWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.github.pagehelper.PageInfo;
import com.laigeoffer.pmhub.api.system.UserFeignService;
import com.laigeoffer.pmhub.api.system.domain.dto.SysUserDTO;
import com.laigeoffer.pmhub.base.core.config.PmhubConfig;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.core.domain.dto.ApprovalSetDTO;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysUser;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.core.domain.vo.SysUserVO;
import com.laigeoffer.pmhub.base.core.enums.LogTypeEnum;
import com.laigeoffer.pmhub.base.core.enums.ProjectStatusEnum;
import com.laigeoffer.pmhub.base.core.enums.ProjectTaskPriorityEnum;
import com.laigeoffer.pmhub.base.core.enums.ProjectTaskStatusEnum;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.storage.FileStorage;
import com.laigeoffer.pmhub.base.core.utils.DateUtils;
import com.laigeoffer.pmhub.base.core.utils.file.DownloadWriter;
import com.laigeoffer.pmhub.base.core.utils.file.FileUtils;
import com.laigeoffer.pmhub.base.core.utils.poi.ExcelUtil;
import com.laigeoffer.pmhub.base.security.utils.SecurityUtils;
import com.laigeoffer.pmhub.project.domain.*;
import com.laigeoffer.pmhub.project.domain.vo.project.ProjectVO;
import com.laigeoffer.pmhub.project.domain.vo.project.log.*;
import com.laigeoffer.pmhub.project.domain.vo.project.member.ProjectMemberResVO;
import com.laigeoffer.pmhub.project.domain.vo.project.task.*;
import com.laigeoffer.pmhub.project.mapper.*;
import com.laigeoffer.pmhub.project.domain.dto.ProjectScope;
import com.laigeoffer.pmhub.project.service.ProjectFileAccessGuard;
import com.laigeoffer.pmhub.project.service.ProjectLogService;
import com.laigeoffer.pmhub.project.service.ProjectScopeResolver;
import com.laigeoffer.pmhub.project.service.ProjectTaskService;
import com.laigeoffer.pmhub.project.service.task.QueryTaskLogFactory;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.rmi.ServerException;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * @author canghe
 * @date 2022-12-14 15:00
 */
@Service
@Slf4j
public class ProjectTaskServiceImpl extends ServiceImpl<ProjectTaskMapper, ProjectTask> implements ProjectTaskService {
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    @Autowired
    private ProjectTaskMapper projectTaskMapper;
    @Autowired
    private ProjectMemberMapper projectMemberMapper;
    @Autowired
    private ProjectLogService projectLogService;
    @Autowired
    private ProjectMapper projectMapper;
    @Autowired
    private ProjectStageMapper projectStageMapper;
    @Autowired
    private QueryTaskLogFactory queryTaskLogFactory;
    @Autowired
    private ProjectFileMapper projectFileMapper;

    @Autowired
    private ProjectFileAccessGuard fileAccessGuard;
    @Autowired
    private FileStorage fileStorage;
    @Autowired
    private ProjectScopeResolver scopeResolver;

    // 远程调用用户服务
    @Resource
    private UserFeignService userFeignService;

    @Override
    public Long queryTodayTaskNum() {
        LambdaQueryWrapper<ProjectTask> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.between(ProjectTask::getBeginTime, DateTimeFormatter.ofPattern(DateUtils.YYYY_MM_DD_HH_MM_SS).format(LocalDateTime.now().with(LocalTime.MIN))
                , DateTimeFormatter.ofPattern(DateUtils.YYYY_MM_DD_HH_MM_SS).format(LocalDateTime.now().with(LocalTime.MAX))).eq(ProjectTask::getDeleted, 0);
        if (projectTaskMapper.selectCount(queryWrapper) == null) {
            return 0L;
        }
        return projectTaskMapper.selectCount(queryWrapper);

    }

    @Override
    public List<TaskStatisticsVO> queryTaskStatisticsList() {
        LambdaQueryWrapper<ProjectTask> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(ProjectTask::getDeleted, 0);
        List<TaskStatisticsVO> taskStatisticsVOList = new ArrayList<>(10);
        List<ProjectTask> list = projectTaskMapper.selectList(queryWrapper);
        if (CollectionUtils.isEmpty(list)) {
            // 空数据时仍返回 待认领/进行中/已完成 三个统计桶，不再返回已逾期桶
            taskStatisticsVOList.add(buildTaskStatistics(ProjectTaskStatusEnum.NO_CLAIMED, 0));
            taskStatisticsVOList.add(buildTaskStatistics(ProjectTaskStatusEnum.DOING, 0));
            taskStatisticsVOList.add(buildTaskStatistics(ProjectTaskStatusEnum.FINISHED, 0));
            return taskStatisticsVOList;
        } else {
            // 待认领
            taskStatisticsVOList.add(buildTaskStatistics(ProjectTaskStatusEnum.NO_CLAIMED,
                    (int) list.stream().filter(a -> a.getUserId() == null).count()));
            // 进行中
            List<ProjectTask> doingList = list.stream()
                    .filter(a -> ProjectTaskStatusEnum.DOING.getStatus().equals(a.getStatus()))
                    .collect(Collectors.toList());
            taskStatisticsVOList.add(buildTaskStatistics(ProjectTaskStatusEnum.DOING, doingList.size()));
            // 已完成
            List<ProjectTask> finishList = list.stream()
                    .filter(a -> ProjectTaskStatusEnum.FINISHED.getStatus().equals(a.getStatus()))
                    .collect(Collectors.toList());
            taskStatisticsVOList.add(buildTaskStatistics(ProjectTaskStatusEnum.FINISHED, finishList.size()));
        }

        return taskStatisticsVOList;
    }

    /**
     * 构造工作项状态统计桶。
     */
    private TaskStatisticsVO buildTaskStatistics(ProjectTaskStatusEnum status, int taskNum) {
        TaskStatisticsVO vo = new TaskStatisticsVO();
        vo.setStatus(status.getStatus());
        vo.setStatusName(status.getStatusName());
        vo.setTaskNum(taskNum);
        return vo;
    }

    @Override
    public PageInfo<TaskResVO> queryMyTaskList(TaskReqVO taskReqVO) {
        PageInfo<TaskResVO> pageInfo;
        PageLimits.start(taskReqVO.getPageNum(), taskReqVO.getPageSize());
        switch (taskReqVO.getType()) {
            // 我执行的
            case 1:
                pageInfo = new PageInfo<>(projectTaskMapper.queryMyExecutedTaskList(taskReqVO.getProjectId(), SecurityUtils.getUserId()));
                if (CollectionUtils.isNotEmpty(pageInfo.getList())) {
                    pageInfo.getList().forEach(a -> a.setStatusName(ProjectTaskStatusEnum.getStatusNameByStatus(a.getStatus())));
                }
                return pageInfo;
            // 我参与的
            case 2:
                pageInfo = new PageInfo<>(projectTaskMapper.queryMyPartookTaskList(taskReqVO.getProjectId(), SecurityUtils.getUserId()));
                if (CollectionUtils.isNotEmpty(pageInfo.getList())) {
                    pageInfo.getList().forEach(a -> a.setStatusName(ProjectTaskStatusEnum.getStatusNameByStatus(a.getStatus())));
                }
                return pageInfo;
            // 我创建的
            case 3:
                pageInfo = new PageInfo<>(projectTaskMapper.queryMyCreatedTaskList(taskReqVO.getProjectId(), SecurityUtils.getUsername()));
                if (CollectionUtils.isNotEmpty(pageInfo.getList())) {
                    pageInfo.getList().forEach(a -> a.setStatusName(ProjectTaskStatusEnum.getStatusNameByStatus(a.getStatus())));
                }
                return pageInfo;
        }
        return new PageInfo<>();
    }

    @Override
    public TaskStatusStatsVO queryTaskStatusStats(ProjectVO projectVO) {
        TaskStatusStatsVO taskStatusStatsVO = new TaskStatusStatsVO();
        LambdaQueryWrapper<ProjectTask> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(ProjectTask::getProjectId, projectVO.getProjectId());
        queryWrapper.eq(ProjectTask::getDeleted, 0);
        List<ProjectTask> projectTasks = projectTaskMapper.selectList(queryWrapper);
        if (CollectionUtils.isNotEmpty(projectTasks)) {
            taskStatusStatsVO.setTotal(projectTasks.size());
            taskStatusStatsVO.setToBeAssign((int) projectTasks.stream().filter(a -> a.getUserId() == null).count());
            taskStatusStatsVO.setUnDone((int) projectTasks.stream().filter(a -> !Objects.equals(a.getStatus(), ProjectTaskStatusEnum.FINISHED.getStatus())).count());
            taskStatusStatsVO.setDone((int) projectTasks.stream().filter(a -> Objects.equals(a.getStatus(), ProjectTaskStatusEnum.FINISHED.getStatus())).count());
        } else {
            taskStatusStatsVO.setTotal(0);
            taskStatusStatsVO.setToBeAssign(0);
            taskStatusStatsVO.setUnDone(0);
            taskStatusStatsVO.setDone(0);
        }
        // 工作项不再维护截止/结束时间，历史逾期/到期字段只保留兼容，固定返回 0
        taskStatusStatsVO.setDoneOverdue(0);
        taskStatusStatsVO.setExpireToday(0);
        taskStatusStatsVO.setTimeUndetermined(0);
        taskStatusStatsVO.setOverdue(0);
        return taskStatusStatsVO;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void  deleteTask(TaskIdsVO taskIdsVO) {
        LambdaUpdateChainWrapper<ProjectTask> wrapper = lambdaUpdate().in(ProjectTask::getId, taskIdsVO.getTaskIdList());
        wrapper.set(ProjectTask::getDeleted, 1).set(ProjectTask::getDeletedTime, new Date());
        wrapper.update();
    }

    @Override
    public TaskResVO detail(TaskReqVO taskReqVO) {
        TaskResVO detail = projectTaskMapper.detail(taskReqVO.getTaskId());
        detail.setStatusName(ProjectTaskStatusEnum.getStatusNameByStatus(detail.getStatus()));
        detail.setExecuteStatusName(ProjectTaskStatusEnum.getStatusNameByStatus(detail.getExecuteStatus()));
        String createdBy = "";
        if (detail.getUserId() != null) {
            // 查询用户信息
            List<SysUser> sysUsers = getSysUserList(Collections.singletonList(detail.getUserId()));
            createdBy = sysUsers.get(0).getNickName();
            detail.setExecutor(createdBy);
        }
        detail.setCreatedBy(createdBy);
        detail.setTaskPriorityName(ProjectTaskPriorityEnum.getStatusNameByStatus(detail.getTaskPriority()));
        detail.setWorkItemType(normalizeWorkItemType(detail.getWorkItemType()));
        detail.setWorkItemTypeName(workItemTypeName(detail.getWorkItemType()));
        // 能不能改这个任务，由后端算好给前端，别让前端自己猜
        detail.setCanEdit(canEditTask(detail.getProjectId()));
        return detail;
    }

    /**
     * 当前登录人能不能改这个任务。
     * 口径跟台账详情的 canEdit 保持一致：项目负责人、导师、项目成员、超管。
     * 学院领导/学校领导的数据范围虽然是全院/全校，但他们是审核方，不给写权限。
     */
    private boolean canEditTask(String projectId) {
        try {
            LoginUser loginUser = SecurityUtils.getLoginUser();
            if (loginUser == null || loginUser.getUser() == null) {
                return false;
            }
            SysUser user = loginUser.getUser();
            if (user.isAdmin()) {
                return true;
            }
            Long userId = user.getUserId();
            Project project = projectMapper.selectById(projectId);
            if (project == null || userId == null) {
                return false;
            }
            if (userId.equals(project.getUserId()) || userId.equals(project.getAdvisorId())) {
                return true;
            }
            Long memberCount = projectMemberMapper.selectCount(new LambdaQueryWrapper<ProjectMember>()
                    .eq(ProjectMember::getPtId, projectId)
                    .eq(ProjectMember::getUserId, userId));
            return memberCount != null && memberCount > 0;
        } catch (Exception e) {
            // 拿不到登录信息（内部调用、定时任务）时按无权限处理，宁可只读也别放开
            return false;
        }
    }

    private List<SysUser> getSysUserList(List<Long> userIds) {
        // 查询用户信息
        SysUserDTO sysUserDTO = new SysUserDTO();
        sysUserDTO.setUserIds(userIds);
        R<List<SysUserVO>> userResult = userFeignService.listOfInner(sysUserDTO, SecurityConstants.INNER);

        if (Objects.isNull(userResult) || CollectionUtils.isEmpty(userResult.getData())) {
            throw new ServiceException("远程调用查询用户列表：" + userIds + " 失败");
        }
        List<SysUserVO> userVOList = userResult.getData();
        return userVOList.stream()
                .map(userVO -> (SysUser) userVO)
                .collect(Collectors.toList());
    }

    @Override
    public List<ProjectMemberResVO> queryExecutorList(TaskReqVO taskReqVO) {
        List<ProjectMemberResVO> list = projectMemberMapper.queryExecutorList(taskReqVO.getProjectId());
        if (CollectionUtils.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 拿到userids
        List<Long> userIds = list.stream().map(ProjectMemberResVO::getUserId)
                .distinct()
                .collect(Collectors.toList());
        SysUserDTO sysUserDTO = new SysUserDTO();
        sysUserDTO.setUserIds(userIds);
        R<List<SysUserVO>> userResult = userFeignService.listOfInner(sysUserDTO, SecurityConstants.INNER);

        if (Objects.isNull(userResult) || CollectionUtils.isEmpty(userResult.getData())) {
            throw new ServiceException("远程调用查询用户列表：" + userIds + " 失败");
        }
        List<SysUserVO> userVOList = userResult.getData();

        // 匹配设置值
        Map<Long, SysUserVO> userMap = userVOList.stream().collect(Collectors.toMap(SysUserVO::getUserId, a -> a));
        list.forEach(projectMemberResVO -> {
            SysUserVO sysUserVO = userMap.get(projectMemberResVO.getUserId());
            if (Objects.nonNull(sysUserVO)) {
                projectMemberResVO.setUserName(sysUserVO.getUserName());
                projectMemberResVO.setNickName(sysUserVO.getNickName());
                projectMemberResVO.setEmail(sysUserVO.getEmail());
                projectMemberResVO.setAvatar(sysUserVO.getAvatar());
            }
        });
        return list;
    }

    @Override
    public PageInfo<TaskResVO> list(TaskReqVO taskReqVO) {
        TaskReqVO query = taskReqVO == null ? new TaskReqVO() : taskReqVO;
        ProjectScope scope = scopeResolver.resolve();
        PageLimits.start(query.getPageNum(), query.getPageSize());
        List<TaskResVO> list = projectTaskMapper.list(query, scope.getUserId(), SecurityUtils.getUsername(),
                scope.getScopeType(), scope.getDeptIds());
        if (CollectionUtils.isEmpty(list)) {
            return new PageInfo<>(list);
        }
        fillTaskRows(list);
        return new PageInfo<>(list);
    }

    @Override
    public Map<String, Object> typeCounts(TaskReqVO taskReqVO) {
        TaskReqVO query = taskReqVO == null ? new TaskReqVO() : taskReqVO;
        ProjectScope scope = scopeResolver.resolve();
        List<Map<String, Object>> rows = projectTaskMapper.countByType(query, scope.getUserId(),
                SecurityUtils.getUsername(), scope.getScopeType(), scope.getDeptIds());
        long requirement = 0L;
        long task = 0L;
        long bug = 0L;
        long total = 0L;
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                long cnt = row.get("cnt") instanceof Number ? ((Number) row.get("cnt")).longValue() : 0L;
                String type = row.get("type") == null ? WORK_ITEM_TYPE_TASK : String.valueOf(row.get("type"));
                total += cnt;
                if (WORK_ITEM_TYPE_REQUIREMENT.equals(type)) {
                    requirement += cnt;
                } else if (WORK_ITEM_TYPE_BUG.equals(type)) {
                    bug += cnt;
                } else {
                    task += cnt;
                }
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", total);
        result.put(WORK_ITEM_TYPE_REQUIREMENT, requirement);
        result.put(WORK_ITEM_TYPE_TASK, task);
        result.put(WORK_ITEM_TYPE_BUG, bug);
        return result;
    }

    /**
     * 补齐工作项列表的展示字段：执行人/创建人昵称、类型与状态中文名、周期。
     * 执行人按 userId 批量查一次用户服务；创建人 created_by 存登录名，逐个小范围反查昵称，
     * 查不到（用户被删/服务异常）时回落登录名，不影响列表返回。
     */
    private void fillTaskRows(List<TaskResVO> list) {
        List<Long> userIds = list.stream().map(TaskResVO::getUserId).filter(Objects::nonNull)
                .distinct().collect(Collectors.toList());
        Map<Long, SysUserVO> userMap = new HashMap<>();
        if (CollectionUtils.isNotEmpty(userIds)) {
            SysUserDTO sysUserDTO = new SysUserDTO();
            sysUserDTO.setUserIds(userIds);
            R<List<SysUserVO>> userResult = userFeignService.listOfInner(sysUserDTO, SecurityConstants.INNER);
            if (Objects.isNull(userResult) || CollectionUtils.isEmpty(userResult.getData())) {
                throw new ServiceException("远程调用查询用户列表：" + userIds + " 失败");
            }
            userMap = userResult.getData().stream()
                    .collect(Collectors.toMap(SysUserVO::getUserId, a -> a, (a, b) -> a));
        }
        Set<String> creatorNames = list.stream().map(TaskResVO::getCreatedBy)
                .filter(StringUtils::isNotBlank).collect(Collectors.toSet());
        Map<String, String> creatorNickMap = new HashMap<>();
        for (String username : creatorNames) {
            creatorNickMap.put(username, resolveNickName(username));
        }
        for (TaskResVO row : list) {
            row.setTaskPriorityName(ProjectTaskPriorityEnum.getStatusNameByStatus(row.getTaskPriority()));
            row.setStatusName(ProjectTaskStatusEnum.getStatusNameByStatus(row.getStatus()));
            row.setExecuteStatusName(ProjectTaskStatusEnum.getStatusNameByStatus(row.getExecuteStatus()));
            row.setWorkItemType(normalizeWorkItemType(row.getWorkItemType()));
            row.setWorkItemTypeName(workItemTypeName(row.getWorkItemType()));
            if (row.getEndTime() != null && row.getBeginTime() != null) {
                row.setPeriod(DateUtils.differentDaysByMillisecond(row.getEndTime(), row.getBeginTime()));
            }
            SysUserVO executor = userMap.get(row.getUserId());
            if (Objects.nonNull(executor)) {
                row.setExecutor(executor.getNickName());
            }
            String creator = row.getCreatedBy();
            if (StringUtils.isNotBlank(creator)) {
                row.setCreatedByName(creatorNickMap.getOrDefault(creator, creator));
            }
        }
    }

    private String resolveNickName(String username) {
        try {
            R<LoginUser> result = userFeignService.info(username, SecurityConstants.INNER);
            if (result != null && result.getData() != null && result.getData().getUser() != null
                    && StringUtils.isNotBlank(result.getData().getUser().getNickName())) {
                return result.getData().getUser().getNickName();
            }
        } catch (Exception e) {
            log.warn("[工作项] 查询创建人昵称失败，回落登录名：{}", username, e);
        }
        return username;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String add(TaskReqVO taskReqVO) {
        // 原来这里是 @GlobalTransactional（Seata AT 模式），但 seata.enabled 一直是 false，
        // 注解实际没生效，方法连本地事务都没有——中途抛异常会留下"任务建了、成员没建"的脏数据。
        // 审批改成自研之后，这里也不再远程调用 workflow 写审批设置，跨库写入消失，
        // 直接用本地事务就够了。

        if (ProjectStatusEnum.PAUSE.getStatus().equals(projectTaskMapper.queryProjectStatus(taskReqVO.getProjectId()))) {
            throw new ServiceException("归属项目已暂停，无法新增任务");
        }

        // 1、添加任务
        ProjectTask projectTask = new ProjectTask();
        if (StringUtils.isNotBlank(taskReqVO.getTaskId())) {
            projectTask.setTaskPid(taskReqVO.getTaskId());
        }
        BeanUtils.copyProperties(taskReqVO, projectTask);
        // 新建任务时前端可能不指定执行人，默认落到当前登录人，避免 user_id 为空插入失败
        if (projectTask.getUserId() == null) {
            projectTask.setUserId(SecurityUtils.getUserId());
        }
        // 前端只选项目和名称时，阶段默认落到项目的第一个阶段，避免 project_stage_id 为空
        if (StringUtils.isBlank(projectTask.getProjectStageId())) {
            LambdaQueryWrapper<ProjectStage> stageQw = new LambdaQueryWrapper<>();
            stageQw.eq(ProjectStage::getProjectId, projectTask.getProjectId())
                    .eq(ProjectStage::getDeleted, 0)
                    .orderByAsc(ProjectStage::getStageCode);
            List<ProjectStage> stages = projectStageMapper.selectList(stageQw);
            if (CollectionUtils.isEmpty(stages)) {
                throw new ServiceException("项目还没有配置阶段，无法新建任务");
            }
            projectTask.setProjectStageId(stages.get(0).getId());
        }
        projectTask.setCreatedBy(SecurityUtils.getUsername());
        projectTask.setCreatedTime(new Date());
        projectTask.setUpdatedBy(SecurityUtils.getUsername());
        projectTask.setUpdatedTime(new Date());
        // 工作项类型与编号：identifier 形如 PREFIX-序号，序号在项目内自增
        projectTask.setWorkItemType(normalizeWorkItemType(taskReqVO.getWorkItemType()));
        int nextSeqNo = projectTaskMapper.selectMaxSeqNo(projectTask.getProjectId()) + 1;
        projectTask.setSeqNo(nextSeqNo);
        Project projectForPrefix = projectMapper.selectById(projectTask.getProjectId());
        String prefix = "ITEM";
        if (projectForPrefix != null) {
            if (StringUtils.isNotBlank(projectForPrefix.getPrefix())) {
                prefix = projectForPrefix.getPrefix();
            } else if (StringUtils.isNotBlank(projectForPrefix.getProjectCode())) {
                prefix = projectForPrefix.getProjectCode();
            }
        }
        projectTask.setIdentifier(prefix + "-" + nextSeqNo);
        if (projectTask.getTaskProcess() == null) {
            projectTask.setTaskProcess(BigDecimal.ZERO);
        }
        projectTaskMapper.insert(projectTask);

        // 2、添加任务成员
        insertMember(projectTask.getId(), 1, SecurityUtils.getUserId());
        // 3、添加日志
        saveLog("addTask", projectTask.getId(), taskReqVO.getProjectId(), taskReqVO.getTaskName(), "参与了任务", null);
        // 将执行人加入
        if (taskReqVO.getUserId() != null && !Objects.equals(taskReqVO.getUserId(), SecurityUtils.getUserId())) {
            insertMember(projectTask.getId(), 0, taskReqVO.getUserId());
            // 添加日志
            saveLog("invitePartakeTask", projectTask.getId(), taskReqVO.getProjectId(), taskReqVO.getTaskName(), "邀请 " + getSysUserList(Collections.singletonList(taskReqVO.getUserId())).get(0).getNickName() + " 参与任务", taskReqVO.getUserId());
        }
        // 4、任务指派消息提醒
        extracted(taskReqVO.getTaskName(), taskReqVO.getUserId(), SecurityUtils.getUsername(), projectTask.getId());

        // 5、原来这里要远程调用 workflow 服务写"任务审批设置"（Flowable 的 definitionId/deploymentId）。
        // 审批已改成自研三级审批（项目申报单走 /workflow/apply 那套），任务粒度的审批设置不再需要，
        // 这段远程调用连同它依赖的 Seata 全局事务一起移除。
        return projectTask.getId();
    }

    private void extracted(String taskName, Long userId, String username, String taskId) {
//        String name = projectTaskMapper.queryVxUserName(userId);
//        if (StringUtils.isNotBlank(name)) {
            // TODO: 2024.04.25 逾期任务提醒暂时关闭
//            TaskAssignRemindDTO taskAssignRemindDTO = new TaskAssignRemindDTO();
//            taskAssignRemindDTO.setTaskName(taskName);
//            taskAssignRemindDTO.setUserIds(Collections.singletonList(name));
//            taskAssignRemindDTO.setCreator(projectTaskMapper.queryNickName(username));
//            // 设置任务详情地址
//            String url = SsoUrlUtils.ssoCreate(appid, agentid, host + path + ssoPath + URLEncoder.encode(host + "/pmhub-project/my-task/info?taskId=" + taskId));
//            taskAssignRemindDTO.setDetailUrl(url);
//            taskAssignRemindDTO.setUserName(username);
//            taskAssignRemindDTO.setOaTitle("任务指派提醒");
//            taskAssignRemindDTO.setOaContext("【" + projectTaskMapper.queryNickName(username) + "】给您指派了任务【" + taskName + "】，请及时处理！");
//            taskAssignRemindDTO.setLinkUrl(OAUtils.ssoCreate(host + "/pmhub-project/my-task/info?taskId=" + taskId));
            // TODO: 2024.03.03 @canghe 推送消息暂时关闭
//            RocketMqUtils.push2Wx(taskAssignRemindDTO);
//        }

    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void edit(TaskReqVO taskReqVO) {
        ProjectTask oldObj = projectTaskMapper.selectById(taskReqVO.getTaskId());
        if (ProjectStatusEnum.PAUSE.getStatus().equals(projectTaskMapper.queryProjectStatus(oldObj.getProjectId()))) {
            throw new ServiceException("归属项目已暂停，无法操作任务");
        }
        if (ProjectStatusEnum.PAUSE.getStatus().equals(projectTaskMapper.queryProjectStatus(taskReqVO.getProjectId()))) {
            throw new ServiceException("该任务不能切换到已暂停的项目");
        }
         // TODO: 2024.06.24 暂时注释掉审批过滤，待远程调用
//        if (!Objects.equals(oldObj.getStatus(), taskReqVO.getStatus())) {
//            // 根据 taskId 去查询 是否需要审批
//            String queryApproved = projectTaskMapper.queryApproved(taskReqVO.getTaskId());
//            String approved = "0";
//            if (approved.equals(queryApproved)) {
//                throw new ServiceException("该任务需要审批，任务状态不允许手动修改");
//            } else {
//                if (!SecurityUtils.getUsername().equals(oldObj.getCreatedBy())) {
//                    throw new ServiceException("该任务不需要审批，只有创建人才能修改任务状态");
//                }
//            }
//        }
        ProjectTask projectTask = new ProjectTask();
        BeanUtils.copyProperties(taskReqVO, projectTask);
        projectTask.setId(taskReqVO.getTaskId());
        projectTask.setProjectId(taskReqVO.getProjectId());
        projectTask.setUpdatedTime(new Date());
        if (StringUtils.isNotBlank(taskReqVO.getWorkItemType())) {
            projectTask.setWorkItemType(normalizeWorkItemType(taskReqVO.getWorkItemType()));
        }
        // 状态和进度必须是同一件事：项目完成率是按 status 统计的，
        // 只把进度拖到 100 而状态还挂在"进行中"，台账那边永远不会涨。
        normalizeStatusAndProcess(projectTask, oldObj);
        projectTaskMapper.updateById(projectTask);

        LambdaQueryWrapper<ProjectMember> qw = new LambdaQueryWrapper<>();
        qw.eq(ProjectMember::getPtId, taskReqVO.getTaskId()).eq(ProjectMember::getType, ProjectStatusEnum.TASK.getStatusName());
        List<ProjectMember> projectMembers = projectMemberMapper.selectList(qw);
        if (projectMembers.size() == 1) {
            if (!Objects.equals(taskReqVO.getUserId(), projectMembers.get(0).getUserId())) {
                ProjectMember projectMember = new ProjectMember();
                projectMember.setPtId(taskReqVO.getTaskId());
                projectMember.setType(ProjectStatusEnum.TASK.getStatusName());
                projectMember.setJoinedTime(new Date());
                projectMember.setUserId(taskReqVO.getUserId());
                projectMember.setCreatedBy(SecurityUtils.getUsername());
                projectMember.setCreatedTime(new Date());
                projectMember.setUpdatedBy(SecurityUtils.getUsername());
                projectMember.setUpdatedTime(new Date());
                projectMemberMapper.insert(projectMember);
            }
        } else if (projectMembers.size() == 2) {
            Map<Long, List<ProjectMember>> map = projectMembers.stream().collect(Collectors.groupingBy(ProjectMember::getUserId));
            List<ProjectMember> pms = map.get(taskReqVO.getUserId());
            if (CollectionUtils.isEmpty(pms)) {
                // 将creator为0的进行更新
                LambdaQueryWrapper<ProjectMember> lqw = new LambdaQueryWrapper<>();
                lqw.eq(ProjectMember::getPtId, taskReqVO.getTaskId()).eq(ProjectMember::getCreator, 0);
                ProjectMember projectMember = projectMemberMapper.selectOne(lqw);
                projectMember.setUserId(taskReqVO.getUserId());
                projectMember.setUpdatedBy(SecurityUtils.getUsername());
                projectMember.setUpdatedTime(new Date());
                projectMember.setJoinedTime(new Date());
                projectMemberMapper.updateById(projectMember);
            } else {
                if (pms.get(0).getCreator() == 1) {
                    // 删除creator为0的
                    LambdaQueryWrapper<ProjectMember> lqw = new LambdaQueryWrapper<>();
                    lqw.eq(ProjectMember::getPtId, taskReqVO.getTaskId()).eq(ProjectMember::getCreator, 0);
                    projectMemberMapper.delete(lqw);
                }
            }
        }
        if (!Objects.equals(oldObj.getUserId(), taskReqVO.getUserId())) {
            // 任务指派消息提醒
            extracted(taskReqVO.getTaskName(), taskReqVO.getUserId(), SecurityUtils.getUsername(), taskReqVO.getTaskId());
        }
        ProjectTask newObj = projectTaskMapper.selectById(taskReqVO.getTaskId());
        List<LogDataVO> data = FieldUtils.getChangedFields(newObj, oldObj);
        data.forEach(a -> {
            // 添加日志
            LogVO lv = new LogVO();
            lv.setLogType(LogTypeEnum.TRENDS.getStatus());
            lv.setOperateType("editTask");
            lv.setType(ProjectStatusEnum.TASK.getStatusName());
            lv.setPtId(projectTask.getId());
            lv.setProjectId(projectTask.getProjectId());
            lv.setUserId(SecurityUtils.getUserId());

            lv.setRemark(a.getRemark());
            List<LogContentVO> logContentVOList = a.getLogContentVOList();
            logContentVOList.forEach(logContentVO -> {
                switch (logContentVO.getField()) {
                    case "userId":
                        logContentVO.setOldValue(nickNameOf(logContentVO.getOldValue()));
                        logContentVO.setNewValue(nickNameOf(logContentVO.getNewValue()));
                        break;
                    case "status":
                    case "executeStatus":
                        logContentVO.setOldValue(taskStatusName(logContentVO.getOldValue()));
                        logContentVO.setNewValue(taskStatusName(logContentVO.getNewValue()));
                        break;
                    case "taskPriority":
                        logContentVO.setOldValue(taskPriorityName(logContentVO.getOldValue()));
                        logContentVO.setNewValue(taskPriorityName(logContentVO.getNewValue()));
                        break;
                }
            });
            lv.setContent(JSON.toJSONString(logContentVOList));
            lv.setCreatedBy(SecurityUtils.getUsername());
            lv.setCreatedTime(new Date());
            lv.setUpdatedBy(SecurityUtils.getUsername());
            lv.setUpdatedTime(new Date());
            projectLogService.run(lv);
        });
    }

    /**
     * 日志里的状态/优先级要显示中文。历史数据里可能已经是中文或空值，
     * 直接 parseInt 会抛异常连带整个保存失败，所以解析不了就原样返回。
     */
    private String taskStatusName(String value) {
        try {
            String name = ProjectTaskStatusEnum.getStatusNameByStatus(Integer.parseInt(value));
            return name == null ? value : name;
        } catch (RuntimeException e) {
            return value;
        }
    }

    private String taskPriorityName(String value) {
        try {
            String name = ProjectTaskPriorityEnum.getStatusNameByStatus(Integer.parseInt(value));
            return name == null ? value : name;
        } catch (RuntimeException e) {
            return value;
        }
    }

    /**
     * 状态和进度收敛成一致的：谁被改了就以谁为准，另一个跟着走。
     * <p>
     * 起因是任务进度拖到 100% 后状态还挂在"进行中"，而项目完成率是按 status 统计的，
     * 于是看着任务做完了、项目进度一动不动。两边都留值而没有约束，迟早会打架，
     * 所以在入口这里一次性归一，别指望前端每次都传对。
     */
    private void normalizeStatusAndProcess(ProjectTask task, ProjectTask old) {
        BigDecimal process = task.getTaskProcess();
        Integer status = task.getStatus();
        boolean statusChanged = status != null && !Objects.equals(status, old.getStatus());
        boolean processChanged = process != null
                && (old.getTaskProcess() == null || old.getTaskProcess().compareTo(process) != 0);

        if (statusChanged) {
            if (ProjectTaskStatusEnum.FINISHED.getStatus().equals(status)) {
                task.setTaskProcess(HUNDRED);
            } else if (ProjectTaskStatusEnum.NO_STARTED.getStatus().equals(status)) {
                task.setTaskProcess(BigDecimal.ZERO);
            } else if (process != null && process.compareTo(HUNDRED) >= 0) {
                // 从"已完成"退回进行中：进度得跟着降，不然下次又被判回已完成
                task.setTaskProcess(new BigDecimal("99"));
            }
            task.setExecuteStatus(status);
            return;
        }
        if (!processChanged) {
            return;
        }
        if (process.compareTo(HUNDRED) >= 0) {
            // 进度拉满就是做完了，替用户把状态改掉
            task.setTaskProcess(HUNDRED);
            task.setStatus(ProjectTaskStatusEnum.FINISHED.getStatus());
            task.setExecuteStatus(ProjectTaskStatusEnum.FINISHED.getStatus());
        } else if (process.compareTo(BigDecimal.ZERO) > 0) {
            // 有进度说明已经开工，别还挂着"未开始"或"已完成"
            if (ProjectTaskStatusEnum.NO_STARTED.getStatus().equals(status)
                    || ProjectTaskStatusEnum.FINISHED.getStatus().equals(status)) {
                task.setStatus(ProjectTaskStatusEnum.DOING.getStatus());
                task.setExecuteStatus(ProjectTaskStatusEnum.DOING.getStatus());
            }
        } else if (ProjectTaskStatusEnum.FINISHED.getStatus().equals(status)) {
            // 进度清零 = 退回未开始
            task.setStatus(ProjectTaskStatusEnum.NO_STARTED.getStatus());
            task.setExecuteStatus(ProjectTaskStatusEnum.NO_STARTED.getStatus());
        }
    }

    @Override
    public List<TaskResVO> queryChildTask(TaskReqVO taskReqVO) {
        List<TaskResVO> taskResVOList = projectTaskMapper.queryChildTask(taskReqVO.getTaskId());
        taskResVOList.forEach(detail -> {
            detail.setStatusName(ProjectTaskStatusEnum.getStatusNameByStatus(detail.getStatus()));
            detail.setExecuteStatusName(ProjectTaskStatusEnum.getStatusNameByStatus(detail.getExecuteStatus()));
            String createdBy = "";
            if (detail.getUserId() != null) {
                createdBy = getSysUserList(Collections.singletonList(detail.getUserId())).get(0).getNickName();
                detail.setExecutor(createdBy);
            }
            detail.setCreatedBy(createdBy);
            detail.setTaskPriorityName(ProjectTaskPriorityEnum.getStatusNameByStatus(detail.getTaskPriority()));
            detail.setWorkItemType(normalizeWorkItemType(detail.getWorkItemType()));
            detail.setWorkItemTypeName(workItemTypeName(detail.getWorkItemType()));
        });
        return taskResVOList;
    }

    @Override
    public List<BurnDownChartVO> burnDownChart(ProjectVO projectVO) {
        List<BurnDownChartVO> list = new ArrayList<>(10);
        LambdaQueryWrapper<ProjectTask> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(ProjectTask::getProjectId, projectVO.getProjectId()).orderByAsc(ProjectTask::getCreatedTime);
        List<ProjectTask> projectTasks = projectTaskMapper.selectList(queryWrapper);

        if (CollectionUtils.isNotEmpty(projectTasks)) {
            Date createdTime = projectTasks.get(0).getCreatedTime();
            String beginDate = DateUtils.dateTime(createdTime);
            String endDate = DateUtils.dateTime(new Date());
            List<String> betweenDate = DateUtils.getBetweenDate(beginDate, endDate);
            betweenDate.forEach(date -> {
                LocalDate now = LocalDate.parse(date, DateTimeFormatter.ofPattern(DateUtils.YYYY_MM_DD)).plusDays(1);
                BurnDownChartVO burnDownChartVO = new BurnDownChartVO();
                burnDownChartVO.setDate(date);
                LambdaQueryWrapper<ProjectTask> qw = new LambdaQueryWrapper<>();
                qw.eq(ProjectTask::getProjectId, projectVO.getProjectId()).lt(ProjectTask::getCreatedTime, now);
                List<ProjectTask> projectTasks2 = projectTaskMapper.selectList(qw);
                burnDownChartVO.setTaskNum(projectTasks2.size());
                burnDownChartVO.setUnDoneTaskNum((int) projectTasks2.stream().filter(a -> !Objects.equals(a.getStatus(), ProjectTaskStatusEnum.FINISHED.getStatus())).count());
                burnDownChartVO.setBaseLineNum((int) projectTasks2.stream().filter(a -> !Objects.equals(a.getStatus(), ProjectTaskStatusEnum.FINISHED.getStatus())).filter(o -> {
                    if (o.getEndTime() == null) {
                        if (o.getCreatedTime() != null) {
                            Instant instant = o.getCreatedTime().toInstant();
                            ZoneId zoneId = ZoneId.systemDefault();
                            LocalDate create = instant.atZone(zoneId).toLocalDate();
                            return create.plusDays(5).isAfter(now);
                        }
                        return true;
                    } else {
                        Instant instant = o.getEndTime().toInstant();
                        ZoneId zoneId = ZoneId.systemDefault();
                        LocalDate end = instant.atZone(zoneId).toLocalDate();
                        return end.plusDays(-1).isBefore(now);
                    }
                }).count());
                list.add(burnDownChartVO);
            });
        }
        return list;
    }

    @Override
    public List<ProjectMemberResVO> queryUserList(ProjectTaskReqVO projectTaskReqVO) {
        List<ProjectMemberResVO> list = projectMemberMapper.queryTaskUserList(projectTaskReqVO.getTaskId());
        if (CollectionUtils.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 拿到userids
        List<Long> userIds = list.stream().map(ProjectMemberResVO::getUserId)
                .distinct()
                .collect(Collectors.toList());
        SysUserDTO sysUserDTO = new SysUserDTO();
        sysUserDTO.setUserIds(userIds);
        R<List<SysUserVO>> userResult = userFeignService.listOfInner(sysUserDTO, SecurityConstants.INNER);

        if (Objects.isNull(userResult) || CollectionUtils.isEmpty(userResult.getData())) {
            throw new ServiceException("远程调用查询用户列表：" + userIds + " 失败");
        }
        List<SysUserVO> userVOList = userResult.getData();

        // 匹配设置值
        Map<Long, SysUserVO> userMap = userVOList.stream().collect(Collectors.toMap(SysUserVO::getUserId, a -> a));
        list.forEach(projectMemberResVO -> {
            SysUserVO sysUserVO = userMap.get(projectMemberResVO.getUserId());
            if (Objects.nonNull(sysUserVO)) {
                projectMemberResVO.setUserName(sysUserVO.getUserName());
                projectMemberResVO.setNickName(sysUserVO.getNickName());
            }
        });
        return list;

    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addComment(TaskCommentVO taskCommentVO) {
        ProjectLog projectLog = new ProjectLog();
        projectLog.setProjectId(taskCommentVO.getProjectId());
        projectLog.setOperateType("comment");
        projectLog.setUserId(SecurityUtils.getUserId());
        projectLog.setRemark("添加了评论");
        projectLog.setContent(taskCommentVO.getComment());
        projectLog.setLogType(LogTypeEnum.COMMENT.getStatus());
        projectLog.setPtId(taskCommentVO.getTaskId());
        projectLog.setType(ProjectStatusEnum.TASK.getStatusName());
        projectLog.setCreatedBy(SecurityUtils.getUsername());
        projectLog.setCreatedTime(new Date());
        projectLog.setUpdatedBy(SecurityUtils.getUsername());
        projectLog.setUpdatedTime(new Date());
        projectLogService.save(projectLog);
    }

    /**
     *
     * @param logReqVO
     * @return
     */
    @Override
    public List<ProjectLogVO> queryTaskLogList(LogReqVO logReqVO) {
        PageLimits.start(logReqVO.getPageNum(), logReqVO.getPageSize());
        return queryTaskLogFactory.execute(logReqVO.getLogType(), logReqVO.getTaskId());
    }

    @Override
    public void downloadTemplate(String taskId, HttpServletResponse response) throws IOException {
        if (StringUtils.isBlank(taskId)) {
            throw new ServiceException("任务ID不能为空");
        }
        // 成员鉴权：任务所属项目成员才能下载该任务交付物模板
        fileAccessGuard.assertTaskMember(taskId);

        // 如存在通过新存储上传的模板记录，优先使用；否则动态生成默认模板，不再依赖本地静态文件
        LambdaQueryWrapper<ProjectFile> lw = new LambdaQueryWrapper<>();
        lw.eq(ProjectFile::getPtId, taskId)
                .eq(ProjectFile::getType, ProjectStatusEnum.TEMPLATE.getStatusName())
                .eq(ProjectFile::getDeleted, 0)
                .isNotNull(ProjectFile::getStorageKey)
                .orderByDesc(ProjectFile::getCreatedTime);
        List<ProjectFile> projectFiles = projectFileMapper.selectList(lw);
        if (CollectionUtils.isNotEmpty(projectFiles)) {
            ProjectFile template = projectFiles.get(0);
            if (StringUtils.isBlank(template.getStorageKey()) || !fileStorage.exists(template.getStorageKey())) {
                throw new ServiceException("模板文件在服务器上不存在，请重新上传");
            }
            try (InputStream input = fileStorage.open(template.getStorageKey())) {
                // 统一走公共下载写出
                DownloadWriter.writeAttachment(response, input, template.getFileName(), template.getSizeBytes());
            }
            return;
        }
        FileUtils.setAttachmentResponseHeader(response, "任务交付物模板.xlsx");
        new ExcelUtil<>(DeliverableTemplateVO.class).importTemplateExcel(response, "任务交付物模板");
    }

    @Override
    public List<TaskExportVO> exportAll() {
        List<TaskExportVO> list = projectTaskMapper.exportAll(SecurityUtils.getUserId());
        enrichExportList(list);
        return list;
    }

    @Override
    public List<TaskExportVO> exportAllPage(int pageNum, int pageSize) {
        int safePageNum = Math.max(pageNum, 1);
        int safePageSize = Math.min(Math.max(pageSize, 1), 1000);
        long offset = (long) (safePageNum - 1) * safePageSize;
        List<TaskExportVO> list = projectTaskMapper.exportAllPage(
                SecurityUtils.getUserId(), offset, safePageSize);
        enrichExportList(list);
        return list;
    }

    private void enrichExportList(List<TaskExportVO> list) {
        if (CollectionUtils.isEmpty(list)) {
            return;
        }
        // 拿到userids
        List<Long> userIds = list.stream().map(TaskExportVO::getUserId)
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        if (CollectionUtils.isEmpty(userIds)) {
            list.forEach(this::fillExportStatusName);
            return;
        }
        SysUserDTO sysUserDTO = new SysUserDTO();
        sysUserDTO.setUserIds(userIds);
        R<List<SysUserVO>> userResult = userFeignService.listOfInner(sysUserDTO, SecurityConstants.INNER);

        if (Objects.isNull(userResult) || CollectionUtils.isEmpty(userResult.getData())) {
            throw new ServiceException("远程调用查询用户列表：" + userIds + " 失败");
        }
        Map<Long, SysUserVO> userMap = userResult.getData().stream()
                .collect(Collectors.toMap(SysUserVO::getUserId, a -> a, (a, b) -> a));
        list.forEach(a -> {
            fillExportStatusName(a);
            SysUserVO sysUserVO = userMap.get(a.getUserId());
            if (Objects.nonNull(sysUserVO)) {
                a.setExecutor(sysUserVO.getNickName());
                a.setCreatedBy(sysUserVO.getNickName());
            }
        });
    }

    private void fillExportStatusName(TaskExportVO a) {
        a.setExecuteStatusName(ProjectTaskStatusEnum.getStatusNameByStatus(a.getExecuteStatus()));
        a.setStatusName(ProjectTaskStatusEnum.getStatusNameByStatus(a.getStatus()));
        a.setTaskPriorityName(ProjectTaskPriorityEnum.getStatusNameByStatus(a.getTaskPriority()));
    }

    @Override
    public List<TaskExportVO> export(String taskIds) {
        // 不要直接传 Arrays$ArrayList：JDK17 下 MyBatis OGNL 反射其 size() 可能触发模块访问限制。
        List<String> taskIdList = new ArrayList<>(Arrays.asList(taskIds.split(",")));
        List<TaskExportVO> list = projectTaskMapper.export(taskIdList);
        enrichExportList(list);
        return list;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void importTask(List<TaskExcelVO> taskList) {
        if (CollectionUtils.isEmpty(taskList)) {
            throw new ServiceException("导入任务数据不能为空");
        }
        // todo 后期优化成批量查询，性能优化
        taskList.forEach(task -> {
            // 查询用户信息
            R<LoginUser> userResult = userFeignService.info(task.getUsername(), SecurityConstants.INNER);

            if (Objects.isNull(userResult) || Objects.isNull(userResult.getData())) {
                throw new ServiceException("登录用户：" + task.getUsername() + " 不存在");
            }

            LoginUser loginUser = userResult.getData();
            if (Objects.isNull(loginUser)) {
                return;
            }
            SysUser sysUser =  loginUser.getUser();

            ProjectTask projectTask = new ProjectTask();
            projectTask.setTaskName(task.getTaskName());
            projectTask.setBeginTime(DateUtils.parseDate(task.getBeginTime()));
            projectTask.setTaskPriority(Integer.valueOf(task.getTaskPriority()));
            LambdaQueryWrapper<Project> qw = new LambdaQueryWrapper<>();
            qw.eq(Project::getProjectCode, task.getProjectCode());
            String projectId = projectMapper.selectOne(qw).getId();
            if (StringUtils.isBlank(projectId)) {
                return;
            }
            // 根据项目id查询成员
            LambdaQueryWrapper<ProjectMember> queryWrapper = new LambdaQueryWrapper<>();
            queryWrapper.eq(ProjectMember::getPtId, projectId).eq(ProjectMember::getType, ProjectStatusEnum.PROJECT.getStatusName());
            List<ProjectMember> projectMembers = projectMemberMapper.selectList(queryWrapper);
            List<Long> userIds = projectMembers.stream().map(ProjectMember::getUserId).collect(Collectors.toList());
            if (!userIds.contains(sysUser.getUserId())) {
                return;
            }
            projectTask.setProjectId(projectId);
            LambdaQueryWrapper<ProjectStage> qw2 = new LambdaQueryWrapper<>();
            qw2.eq(ProjectStage::getProjectId, projectId).orderByAsc(ProjectStage::getStageCode);
            projectTask.setProjectStageId(projectStageMapper.selectList(qw2).get(0).getId());
            projectTask.setUserId(sysUser.getUserId());
            projectTask.setCreatedBy(SecurityUtils.getUsername());
            projectTask.setCreatedTime(new Date());
            projectTask.setUpdatedBy(SecurityUtils.getUsername());
            projectTask.setUpdatedTime(new Date());
            projectTaskMapper.insert(projectTask);
            insertMember(projectTask.getId(), 1, SecurityUtils.getUserId());
            // 添加日志
            saveLog("importTask", projectTask.getId(), projectTask.getProjectId(), projectTask.getTaskName()
                    , "导入了任务", null);
            // 将执行人加入
            if (projectTask.getUserId() != null && !Objects.equals(projectTask.getUserId(), SecurityUtils.getUserId())) {
                insertMember(projectTask.getId(), 0, projectTask.getUserId());
                // 添加日志
                saveLog("invitePartakeTask", projectTask.getId(), projectTask.getProjectId(), projectTask.getTaskName()
                        ,"邀请 " + getSysUserList(Collections.singletonList(projectTask.getUserId())).get(0).getNickName() + " 参与任务"
                        , projectTask.getUserId());
            }
        });
    }

    void insertMember(String taskId, Integer creator, Long userId) {
        ProjectMember projectMember = new ProjectMember();
        projectMember.setPtId(taskId);
        projectMember.setType(ProjectStatusEnum.TASK.getStatusName());
        projectMember.setJoinedTime(new Date());
        projectMember.setUserId(userId);
        projectMember.setCreatedBy(SecurityUtils.getUsername());
        projectMember.setCreatedTime(new Date());
        projectMember.setUpdatedBy(SecurityUtils.getUsername());
        projectMember.setUpdatedTime(new Date());
        // 是创建者
        projectMember.setCreator(creator);
        projectMemberMapper.insert(projectMember);
    }

    void saveLog(String operateType, String taskId, String projectId, String taskName, String remark, Long userId) {
        LogVO logVO = new LogVO();
        logVO.setLogType(LogTypeEnum.TRENDS.getStatus());
        logVO.setOperateType(operateType);
        logVO.setType(ProjectStatusEnum.TASK.getStatusName());
        logVO.setPtId(taskId);
        logVO.setProjectId(projectId);
        logVO.setUserId(SecurityUtils.getUserId());
        if (userId != null) {
            logVO.setToUserId(userId);
        }
        logVO.setRemark(remark);
        logVO.setContent(taskName);
        logVO.setCreatedBy(SecurityUtils.getUsername());
        logVO.setCreatedTime(new Date());
        logVO.setUpdatedBy(SecurityUtils.getUsername());
        logVO.setUpdatedTime(new Date());
        projectLogService.run(logVO);
    }

    @Override
    public PageInfo<TaskResVO> taskList(TaskReqVO taskReqVO) {
        TaskReqVO query = taskReqVO == null ? new TaskReqVO() : taskReqVO;
        PageLimits.start(query.getPageNum(), query.getPageSize());
        List<TaskResVO> list = projectTaskMapper.taskList(query);
        if (CollectionUtils.isEmpty(list)) {
            return new PageInfo<>(list);
        }
        fillTaskRows(list);
        return new PageInfo<>(list);
    }

    @Override
    public Long countTaskNum() {
        LambdaQueryWrapper<ProjectTask> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(ProjectTask::getDeleted, 0);
        if (projectTaskMapper.selectCount(queryWrapper) == null) {
            return 0L;
        }
        return projectTaskMapper.selectCount(queryWrapper);
    }

    /**
     * 归一工作项类型，仅允许 REQUIREMENT / TASK / BUG，缺省为 TASK
     */
    private String normalizeWorkItemType(String workItemType) {
        if (WORK_ITEM_TYPE_REQUIREMENT.equals(workItemType) || WORK_ITEM_TYPE_BUG.equals(workItemType)) {
            return workItemType;
        }
        return WORK_ITEM_TYPE_TASK;
    }

    /**
     * 工作项类型中文名
     */
    private String workItemTypeName(String workItemType) {
        String type = normalizeWorkItemType(workItemType);
        switch (type) {
            case WORK_ITEM_TYPE_REQUIREMENT:
                return "需求";
            case WORK_ITEM_TYPE_BUG:
                return "缺陷";
            default:
                return "任务";
        }
    }

    /**
     * 将变更日志中的用户ID安全转为昵称，兼容历史数据为空的情况
     */
    private String nickNameOf(String userIdStr) {
        if (StringUtils.isBlank(userIdStr)) {
            return "";
        }
        try {
            List<SysUser> users = getSysUserList(Collections.singletonList(Long.valueOf(userIdStr)));
            return CollectionUtils.isEmpty(users) ? "" : users.get(0).getNickName();
        } catch (NumberFormatException e) {
            return userIdStr;
        }
    }

    private static final String WORK_ITEM_TYPE_REQUIREMENT = "REQUIREMENT";
    private static final String WORK_ITEM_TYPE_TASK = "TASK";
    private static final String WORK_ITEM_TYPE_BUG = "BUG";

    @Override
    public List<Project> queryProjectsStatus(List<String> projectIds) {
        return projectTaskMapper.queryProjectsStatus(projectIds);
    }


}
