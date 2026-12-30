package com.laigeoffer.pmhub.project.service.impl;

import com.laigeoffer.pmhub.base.core.utils.PageLimits;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.conditions.update.LambdaUpdateChainWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import com.laigeoffer.pmhub.api.system.UserFeignService;
import com.laigeoffer.pmhub.api.system.domain.dto.SysUserDTO;
import com.laigeoffer.pmhub.base.core.constant.DataScopes;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysUser;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.core.domain.vo.SysUserVO;
import com.laigeoffer.pmhub.base.core.enums.LogTypeEnum;
import com.laigeoffer.pmhub.base.core.enums.ProjectStageEnum;
import com.laigeoffer.pmhub.base.core.enums.ProjectStatusEnum;
import com.laigeoffer.pmhub.base.core.enums.ProjectTaskStatusEnum;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.uuid.Seq;
import com.laigeoffer.pmhub.base.security.utils.SecurityUtils;
import com.laigeoffer.pmhub.project.domain.*;
import com.laigeoffer.pmhub.project.domain.dto.ApplyToProjectDTO;
import com.laigeoffer.pmhub.project.domain.vo.project.*;
import com.laigeoffer.pmhub.project.domain.vo.project.log.LogVO;
import com.laigeoffer.pmhub.project.mapper.*;
import com.laigeoffer.pmhub.project.enums.ProjectRunStageEnum;
import com.laigeoffer.pmhub.project.service.ProjectLogService;
import com.laigeoffer.pmhub.project.service.ProjectService;
import com.laigeoffer.pmhub.project.service.project.ProjectDeadlinePolicy;
import com.laigeoffer.pmhub.project.service.project.QueryProjectFactory;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.util.*;
import java.util.stream.Collectors;

/**
 * @author canghe
 * @date 2022-12-13 10:08
 */
@Slf4j
@Service
public class ProjectServiceImpl extends ServiceImpl<ProjectMapper, Project> implements ProjectService {
    @Autowired
    private ProjectMapper projectMapper;
    @Autowired
    private ProjectTaskMapper projectTaskMapper;
    @Autowired
    private ProjectMemberMapper projectMemberMapper;
    @Autowired
    private ProjectStageMapper projectStageMapper;
    @Autowired
    private ProjectLogService projectLogService;
    @Autowired
    private ProjectCollectionMapper projectCollectionMapper;
    @Autowired
    private QueryProjectFactory queryProjectFactory;

    @Resource
    private UserFeignService userFeignService;
    @Autowired
    private ProjectLogMapper projectLogMapper;

    private final String NO_PUBLISHED_NAME = "未发布";
    private final String PUBLISHED_NAME = "已发布";
    private final String PUBLIC = "公开项目";
    private final String PRIVATE = "私有项目";

    @Override
    public List<ProjectRankVO> queryProjectRankList() {
        List<ProjectRankVO> projectRankVOList = new ArrayList<>(10);
        LoginUser loginUser = SecurityUtils.getLoginUser();
        LambdaQueryWrapper<Project> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(Project::getDeleted, 0);
        List<Project> list = projectMapper.selectList(queryWrapper);
        if (CollectionUtils.isEmpty(list)) {
            return projectRankVOList;
        }
        // 对项目进度降序
        List<Project> collect = list.stream().sorted(Comparator.comparing(Project::getProjectProcess).reversed())
                .collect(Collectors.toList());
        collect.forEach(project -> {
            ProjectRankVO projectRankVO = new ProjectRankVO();
            projectRankVO.setProjectId(project.getId());
            projectRankVO.setProjectName(project.getProjectName());
            projectRankVO.setProcess(project.getProjectProcess());
            projectRankVO.setUserName(loginUser.getUsername());
            projectRankVO.setNickName(loginUser.getUser().getNickName());
            projectRankVOList.add(projectRankVO);
        });
        return projectRankVOList;
    }

    @Override
    public List<ProjectVO> queryMyProjectList() {
        List<ProjectVO> projects = projectMapper.queryMyProjectList(SecurityUtils.getUserId());
        projects.forEach( project -> {
            project.setStatusName(ProjectStatusEnum.getStatusNameByStatus(project.getStatus()));
        });
        return projects;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int deleteProject(ProjectVO projectVO) {
        Project project = projectMapper.selectById(projectVO.getProjectId());
        LambdaQueryWrapper<ProjectTask> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(ProjectTask::getProjectId, project.getId()).eq(ProjectTask::getDeleted, 0);
        boolean exist = projectTaskMapper.exists(queryWrapper);
        if (exist) {
            throw new ServiceException("该项目下存在任务不允许删除");
        }
        project.setDeleted(1);
        project.setDeletedTime(new Date());
        project.setUpdatedBy(SecurityUtils.getUsername());
        project.setUpdatedTime(new Date());
        int i = projectMapper.updateById(project);
        // 添加项目日志
        LogVO logVO = new LogVO();
        logVO.setLogType(LogTypeEnum.TRENDS.getStatus());
        logVO.setOperateType("delete");
        logVO.setType(ProjectStatusEnum.PROJECT.getStatusName());
        logVO.setPtId(project.getId());
        logVO.setProjectId(project.getId());
        logVO.setUserId(SecurityUtils.getUserId());
        logVO.setCreatedBy(SecurityUtils.getUsername());
        logVO.setCreatedTime(new Date());
        logVO.setUpdatedBy(SecurityUtils.getUsername());
        logVO.setUpdatedTime(new Date());
        projectLogService.run(logVO);
        return i;
    }

    @Override
    public ProjectResVO detail(String projectId) {
        ProjectResVO detail = projectMapper.detail(projectId);
        // 已删除或不存在的项目不允许通过详情接口继续进入
        if (detail == null) {
            throw new ServiceException("项目不存在或已删除");
        }
        if (StringUtils.isNotBlank(detail.getPrefix())) {
            detail.setProjectCode(detail.getPrefix());
        }
        detail.setStatusName(ProjectStatusEnum.getStatusNameByStatus(detail.getStatus()));
        detail.setRunStageName(ProjectRunStageEnum.getLabelByCode(detail.getRunStage()));
        detail.setOverdue(isProjectOverdue(detail));
        LambdaQueryWrapper<ProjectStage> stageQw = new LambdaQueryWrapper<>();
        stageQw.eq(ProjectStage::getProjectId, projectId).eq(ProjectStage::getDeleted, 0)
                .orderByAsc(ProjectStage::getStageCode);
        detail.setStages(projectStageMapper.selectList(stageQw));
        LambdaQueryWrapper<ProjectCollection> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(ProjectCollection::getUserId, detail.getUserId()).eq(ProjectCollection::getProjectId, detail.getProjectId());
        ProjectCollection projectCollection = projectCollectionMapper.selectOne(queryWrapper);
        detail.setCollected(projectCollection != null);
        detail.setPublishedName(detail.getPublished() == 0 ? NO_PUBLISHED_NAME : PUBLISHED_NAME);

        // 根据userid远程查询用户信息
        R<LoginUser> userResult = userFeignService.getInfoByUserId(detail.getUserId(), SecurityConstants.INNER);

        if (Objects.isNull(userResult) || Objects.isNull(userResult.getData())) {
            throw new ServiceException("远程调用查询用户：" + detail.getUserId() + " 不存在");
        }
        LoginUser userInfo = userResult.getData();
        detail.setNickName(userInfo.getNickName());
        return detail;
    }

    @Override
    public List<DoingProjectVO> queryDoingProject() {
        List<DoingProjectVO> list = new ArrayList<>(10);
        LambdaQueryWrapper<Project> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(Project::getStatus, ProjectStatusEnum.DOING.getStatus()).eq(Project::getDeleted, 0)
                .orderByDesc(Project::getProjectProcess);
        List<Project> projects = projectMapper.selectList(queryWrapper);

        if (CollectionUtils.isNotEmpty(projects)) {
            // 根据 userIds 查询用户列表
            List<Long> userIds = projects.stream().map(Project::getUserId).distinct().collect(Collectors.toList());
            SysUserDTO sysUserDTO = new SysUserDTO();
            sysUserDTO.setUserIds(userIds);
            R<List<SysUserVO>> userResult = userFeignService.listOfInner(sysUserDTO, SecurityConstants.INNER);

            if (Objects.isNull(userResult) || CollectionUtils.isEmpty(userResult.getData())) {
                throw new ServiceException("远程调用查询用户列表：" + userIds + " 失败");
            }
            List<SysUserVO> userVOList = userResult.getData();
            List<SysUser> sysUsers = userVOList.stream()
                    .map(userVO -> (SysUser) userVO)
                    .collect(Collectors.toList());
            Map<Long, List<SysUser>> map = sysUsers.stream().collect(Collectors.groupingBy(SysUser::getUserId));
            projects.forEach(a -> {
                DoingProjectVO doingProjectVO = new DoingProjectVO();
                doingProjectVO.setProjectId(a.getId());
                doingProjectVO.setProjectName(a.getProjectName());
                doingProjectVO.setCover(a.getCover());
                doingProjectVO.setProcess(a.getProjectProcess());
                doingProjectVO.setUserId(a.getUserId());
                doingProjectVO.setNickName(map.get(a.getUserId()).get(0).getNickName());
                list.add(doingProjectVO);
            });

        }
        return list;
    }

    /**
     * 查询项目简要信息，供审批服务校验关联项目。
     * <p>
     * 内部调用没有登录态，不走数据范围；项目不存在或已逻辑删除直接抛业务异常。
     */
    @Override
    public ProjectBriefVO brief(String projectId) {
        // 项目 id 为空无法查询
        if (StringUtils.isBlank(projectId)) {
            throw new ServiceException("项目ID不能为空");
        }
        // 按主键查询项目，包含已删除记录以便明确区分
        Project project = projectMapper.selectById(projectId);
        // 项目不存在或已删除都不能作为关联项目
        if (project == null || Integer.valueOf(1).equals(project.getDeleted())) {
            throw new ServiceException("关联项目不存在或已删除");
        }
        ProjectBriefVO vo = new ProjectBriefVO();
        vo.setId(project.getId());
        vo.setProjectName(project.getProjectName());
        vo.setBudget(project.getBudget());
        return vo;
    }

    // ==================================================================
    // 审批通过后自动立项
    // ==================================================================

    /**
     * 用申报单建正式项目。
     * <p>
     * 这个方法是给立项落地任务调用的，三个要点：
     * <p>
     * <b>1. 必须幂等。</b>按 applyId 查已有项目，查到直接返回；project.apply_id 唯一索引兜底并发。
     * <p>
     * <b>2. 不能用 SecurityUtils。</b>内部调用没有登录态，所有人名、用户 id 从入参 dto 取。
     * <p>
     * <b>3. 失败要如实抛出去。</b>不能 catch 住返回成功，否则调用方会把空项目 id 当成功。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public String createFromApply(ApplyToProjectDTO dto) {
        // 参数兜底：宁可这次失败让调用方重试，也不要建出半条脏数据
        if (dto == null || StringUtils.isBlank(dto.getApplyId()) || StringUtils.isBlank(dto.getApplyNo())
                || StringUtils.isBlank(dto.getProjectName())) {
            throw new ServiceException("立项参数不完整：申报单 id、申报编号和项目名称不能为空");
        }
        if (dto.getLeaderId() == null) {
            throw new ServiceException("立项参数不完整：缺少项目负责人");
        }

        // 幂等第一道：按 applyId 查到已有项目直接返回
        Project exist = selectByApplyId(dto.getApplyId());
        if (exist != null) {
            log.info("[立项] 申报单 {} 已有项目 {}，直接返回", dto.getApplyId(), exist.getId());
            return exist.getId();
        }

        try {
            return doCreateFromApply(dto);
        } catch (DuplicateKeyException e) {
            // 并发第二道：apply_id 唯一索引挡住第二个请求，交给调用方重试后走查询分支
            log.warn("[立项] 申报单 {} 并发冲突，本次放弃由调用方重试", dto.getApplyId());
            throw new ServiceException("立项并发冲突，请稍后重试");
        }
    }

    /**
     * 真正的建项目动作：主记录 + 阶段 + 成员 + 一条项目动态。
     * <p>
     * 不单独加 @Transactional —— 同类内部调用不走代理，加了也不生效，
     * 由外层 {@link #createFromApply} 的事务统一管。
     */
    private String doCreateFromApply(ApplyToProjectDTO dto) {
        Date now = new Date();
        // 内部调用没有登录用户，操作人就记申报单上的负责人姓名
        String operator = StringUtils.isNotBlank(dto.getLeaderName()) ? dto.getLeaderName() : "审批系统";

        // 1. 项目主记录
        Project project = new Project();
        project.setProjectCode("P" + Seq.getId());
        project.setProjectName(dto.getProjectName());
        project.setDescription(truncate(dto.getDescription(), 500));
        project.setCloseBeginTime(dto.getBeginTime());
        project.setCloseEndTime(dto.getEndTime());
        project.setStageCode(ProjectStageEnum.STAGE_0.getStatus());
        project.setPublished(0);
        project.setUserId(dto.getLeaderId());
        project.setStatus(0);
        project.setAutoUpdateProcess(0);
        project.setOpenBeginTime(0);
        project.setOpenTaskPrivate(0);
        project.setMsgNotify(0);
        project.setNotifyDay(2);
        project.setApplyId(dto.getApplyId());
        project.setApplyNo(dto.getApplyNo());
        // 立项之后要能看出这个项目是谁的、哪个学院、谁指导的，
        // 否则台账里只有一串 user_id，学校查项目还得反查用户表
        project.setLeaderName(dto.getLeaderName());
        project.setCollegeId(dto.getCollegeId());
        project.setCollegeName(dto.getCollegeName());
        project.setBudget(dto.getBudget());
        // 立项后还没有工作项，完成度从 0 开始，后续统一按工作项完成率计算
        project.setRunStage(ProjectRunStageEnum.DOING.getCode());
        project.setProjectProcess(java.math.BigDecimal.ZERO);
        // 计划中期 = 起止中点，计划结题 = 结束时间。
        // 没有这两个时间就没法判断"中期该交了没""是不是逾期了"
        if (dto.getBeginTime() != null && dto.getEndTime() != null) {
            long mid = dto.getBeginTime().getTime()
                    + (dto.getEndTime().getTime() - dto.getBeginTime().getTime()) / 2;
            project.setPlanMidTime(new Date(mid));
        }
        project.setPlanFinishTime(dto.getEndTime());
        project.setCreatedBy(operator);
        project.setCreatedTime(now);
        project.setUpdatedBy(operator);
        project.setUpdatedTime(now);
        projectMapper.insert(project);

        // 2. 五个阶段。原逻辑就是建项目时一次全建出来，
        //    少了这段，后面任务模块挂阶段会拿到空，所以不能省
        String stage0Id = null;
        for (ProjectStageEnum value : ProjectStageEnum.values()) {
            ProjectStage stage = new ProjectStage();
            stage.setProjectId(project.getId());
            stage.setStageCode(value.getStatus());
            stage.setStageName(value.getStatusName());
            stage.setCreatedBy(operator);
            stage.setCreatedTime(now);
            stage.setUpdatedBy(operator);
            stage.setUpdatedTime(now);
            projectStageMapper.insert(stage);
            if (ProjectStageEnum.STAGE_0.getStatus().equals(value.getStatus())) {
                stage0Id = stage.getId();
            }
        }
        // 当前阶段指向第一个阶段
        if (stage0Id != null) {
            project.setProjectStageId(stage0Id);
            projectMapper.updateById(project);
        }

        // 3. 成员：项目负责人是创建者（审批流程不再设指导教师字段）
        insertMember(project.getId(), dto.getLeaderId(), 1, operator, now);

        // 4. 项目动态，前端"项目动态"里能看到"创建了项目"
        insertCreateLog(project.getId(), project.getProjectName(), dto.getApplyNo(), dto.getLeaderId(), operator, now);

        log.info("[立项] 申报单 {} 立项成功，项目 id={}，编码={}",
                dto.getApplyNo(), project.getId(), project.getProjectCode());
        return project.getId();
    }

    /** 按申报单内部 id 查项目，立项幂等统一用 applyId */
    private Project selectByApplyId(String applyId) {
        LambdaQueryWrapper<Project> qw = new LambdaQueryWrapper<>();
        qw.eq(Project::getApplyId, applyId).last("limit 1");
        return projectMapper.selectOne(qw);
    }

    private void insertMember(String projectId, Long userId, int creator, String operator, Date now) {
        ProjectMember member = new ProjectMember();
        member.setPtId(projectId);
        member.setType(ProjectStatusEnum.PROJECT.getStatusName());
        member.setUserId(userId);
        member.setCreator(creator);
        member.setJoinedTime(now);
        member.setCreatedBy(operator);
        member.setCreatedTime(now);
        member.setUpdatedBy(operator);
        member.setUpdatedTime(now);
        projectMemberMapper.insert(member);
    }

    private void insertCreateLog(String projectId, String projectName, String applyNo,
                                 Long userId, String operator, Date now) {
        ProjectLog projectLog = new ProjectLog();
        projectLog.setType(ProjectStatusEnum.PROJECT.getStatusName());
        projectLog.setPtId(projectId);
        projectLog.setProjectId(projectId);
        projectLog.setOperateType("create");
        projectLog.setLogType(LogTypeEnum.TRENDS.getStatus());
        projectLog.setUserId(userId);
        projectLog.setContent("申报「" + projectName + "」审批通过，自动立项（申报编号 " + applyNo + "）");
        projectLog.setCreatedBy(operator);
        projectLog.setCreatedTime(now);
        projectLog.setUpdatedBy(operator);
        projectLog.setUpdatedTime(now);
        projectLogMapper.insert(projectLog);
    }

    /** 按列宽截断，超长会直接导致 insert 报错 */
    private String truncate(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() <= max ? s : s.substring(0, max);
    }

    /**
     * 添加日志
     * @param operateType
     * @param projectId
     * @param userId
     */
    public void saveLog(String operateType, String projectId, Long userId) {
        LogVO logVO = new LogVO();
        logVO.setLogType(LogTypeEnum.TRENDS.getStatus());
        logVO.setOperateType(operateType);
        logVO.setType(ProjectStatusEnum.PROJECT.getStatusName());
        logVO.setPtId(projectId);
        logVO.setProjectId(projectId);
        logVO.setUserId(SecurityUtils.getUserId());
        if (userId != null) {
            logVO.setToUserId(userId);
        }
        logVO.setCreatedBy(SecurityUtils.getUsername());
        logVO.setCreatedTime(new Date());
        logVO.setUpdatedBy(SecurityUtils.getUsername());
        logVO.setUpdatedTime(new Date());
        projectLogService.run(logVO);
    }

    /**
     *
     * @param projectReqVO
     * @return
     */
    @Override
    public PageInfo<ProjectResVO> list(ProjectReqVO projectReqVO) {

        PageLimits.start(projectReqVO.getPageNum(), projectReqVO.getPageSize());
        List<ProjectResVO> list = queryProjectFactory.execute(projectReqVO);
        if (list == null) {
            // type 不认识时工厂返回 null。这里必须把分页参数清掉，
            // 否则 PageHelper 的 ThreadLocal 会带到下一次查询，出现"第一页只有 5 条"这种怪事
            PageHelper.clearPage();
            return new PageInfo<>(new ArrayList<>());
        }
        if (CollectionUtils.isNotEmpty(list)) {
            // 查询用户信息
            List<Long> userIds =  list.stream().map(ProjectResVO::getUserId).distinct().collect(Collectors.toList());
            SysUserDTO sysUserDTO = new SysUserDTO();
            sysUserDTO.setUserIds(userIds);
            R<List<SysUserVO>> userResult = userFeignService.listOfInner(sysUserDTO, SecurityConstants.INNER);

            if (Objects.isNull(userResult) || CollectionUtils.isEmpty(userResult.getData())) {
                throw new ServiceException("远程调用查询用户列表：" + userIds + " 失败");
            }
            List<SysUserVO> userVOList = userResult.getData();
            List<SysUser> sysUsers = userVOList.stream()
                    .map(userVO -> (SysUser) userVO)
                    .collect(Collectors.toList());
            Map<Long, List<SysUser>> map = sysUsers.stream().collect(Collectors.groupingBy(SysUser::getUserId));

            // 进度统一按工作项完成率计算；没有工作项时固定为 0%，不再沿用项目表上的阶段默认进度
            Map<String, long[]> taskStat = loadTaskStat(
                    list.stream().map(ProjectResVO::getProjectId).collect(Collectors.toList()));

            list.forEach(a -> {
                if (StringUtils.isNotBlank(a.getPrefix())) {
                    a.setProjectCode(a.getPrefix());
                }
                long[] stat = taskStat.get(a.getProjectId());
                a.setTaskCount(0);
                a.setFinishRate(0);
                a.setProjectProcess(java.math.BigDecimal.ZERO);
                if (stat != null && stat[0] > 0) {
                    a.setTaskCount((int) stat[0]);
                    a.setFinishRate((int) (stat[1] * 100L / stat[0]));
                    a.setProjectProcess(java.math.BigDecimal.valueOf(stat[1] * 100L)
                            .divide(java.math.BigDecimal.valueOf(stat[0]), 2, java.math.RoundingMode.HALF_UP));
                }
                a.setStatusName(ProjectStatusEnum.getStatusNameByStatus(a.getStatus()));
                a.setPublishedName(a.getPublished() == 0 ? NO_PUBLISHED_NAME : PUBLISHED_NAME);
                a.setRunStageName(ProjectRunStageEnum.getLabelByCode(a.getRunStage()));
                a.setOverdue(isProjectOverdue(a));
                // 项目负责人可能已经被删号，直接 get(0) 会 NPE 把整页打成 500
                List<SysUser> owner = a.getUserId() == null ? null : map.get(a.getUserId());
                if (CollectionUtils.isNotEmpty(owner)) {
                    a.setNickName(owner.get(0).getNickName());
                }
                LambdaQueryWrapper<ProjectCollection> queryWrapper = new LambdaQueryWrapper<>();
                queryWrapper.eq(ProjectCollection::getUserId, SecurityUtils.getUserId()).eq(ProjectCollection::getProjectId, a.getProjectId());
                ProjectCollection projectCollection = projectCollectionMapper.selectOne(queryWrapper);
                a.setCollected(projectCollection != null);

            });
        }

        return new PageInfo<>(list);
    }

    @Override
    public Map<String, Object> stageCounts(ProjectReqVO projectReqVO) {
        ProjectReqVO query = projectReqVO == null ? new ProjectReqVO() : projectReqVO;
        List<Map<String, Object>> rows = projectMapper.countStageCounts(query,
                SecurityUtils.getUserId(), DataScopes.SELF);
        long doing = 0L;
        long finished = 0L;
        long terminated = 0L;
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                long cnt = row.get("cnt") instanceof Number ? ((Number) row.get("cnt")).longValue() : 0L;
                String stage = row.get("stage") == null ? "" : String.valueOf(row.get("stage"));
                if ("finished".equals(stage)) {
                    finished += cnt;
                } else if ("terminated".equals(stage)) {
                    terminated += cnt;
                } else {
                    doing += cnt;
                }
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("all", doing + finished + terminated);
        result.put("doing", doing);
        result.put("finished", finished);
        result.put("terminated", terminated);
        return result;
    }

    /**
     * 批量统计每个项目的任务完成情况，返回 projectId -> [任务总数, 已完成数]。
     * <p>
     * 列表里逐条 count 会变成 N+1 查询，一次 in 查完更稳。
     * 没有任务的项目不会出现在结果里，调用方据此决定是否覆盖阶段进度。
     */
    private Map<String, long[]> loadTaskStat(List<String> projectIds) {
        List<String> ids = projectIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        if (ids.isEmpty()) {
            return Collections.emptyMap();
        }
        List<ProjectTask> tasks = projectTaskMapper.selectList(new LambdaQueryWrapper<ProjectTask>()
                .in(ProjectTask::getProjectId, ids)
                .eq(ProjectTask::getDeleted, 0)
                .select(ProjectTask::getProjectId, ProjectTask::getStatus));
        Map<String, long[]> stat = new HashMap<>();
        for (ProjectTask task : tasks) {
            long[] counter = stat.computeIfAbsent(task.getProjectId(), k -> new long[2]);
            counter[0]++;
            if (ProjectTaskStatusEnum.FINISHED.getStatus().equals(task.getStatus())) {
                counter[1]++;
            }
        }
        return stat;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void archived(String projectId) {
        // 归档不再依赖历史 publish 字段：本系统无发布入口，避免新项目永远无法归档
        Project project = projectMapper.selectById(projectId);
        if (project == null) {
            throw new ServiceException("项目不存在");
        }
        LambdaUpdateChainWrapper<Project> luw = lambdaUpdate().eq(Project::getId, projectId);
        luw.set(Project::getArchived, 1).set(Project::getArchivedTime, new Date()).set(Project::getStatus, ProjectStatusEnum.ARCHIVED.getStatus());
        luw.update();
        // 添加项目日志
        LogVO logVO = new LogVO();
        logVO.setLogType(LogTypeEnum.TRENDS.getStatus());
        logVO.setOperateType("archive");
        logVO.setType(ProjectStatusEnum.PROJECT.getStatusName());
        logVO.setPtId(projectId);
        logVO.setProjectId(projectId);
        logVO.setUserId(SecurityUtils.getUserId());
        logVO.setCreatedBy(SecurityUtils.getUsername());
        logVO.setCreatedTime(new Date());
        logVO.setUpdatedBy(SecurityUtils.getUsername());
        logVO.setUpdatedTime(new Date());
        projectLogService.run(logVO);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelArchived(String projectId) {
        LambdaUpdateChainWrapper<Project> luw = lambdaUpdate().eq(Project::getId, projectId);
        luw.set(Project::getArchived, 0).set(Project::getArchivedTime, null).set(Project::getStatus, ProjectStatusEnum.DOING.getStatus());
        luw.update();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void quit(String projectId) {
        Project project = projectMapper.selectById(projectId);
        if (SecurityUtils.getUsername().equals(project.getCreatedBy())) {
            throw new ServiceException("项目创建人不能退出");
        }
        LambdaQueryWrapper<ProjectMember> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(ProjectMember::getPtId, projectId).eq(ProjectMember::getType, ProjectStatusEnum.PROJECT.getStatusName())
                .eq(ProjectMember::getUserId, SecurityUtils.getUserId());
        projectMemberMapper.delete(queryWrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void editProject(Project project) {
        if (project == null || StringUtils.isBlank(project.getProjectId())) {
            throw new ServiceException("项目ID不能为空");
        }
        String projectId = project.getProjectId();
        Project exist = projectMapper.selectById(projectId);
        if (exist == null || Integer.valueOf(1).equals(exist.getDeleted())) {
            throw new ServiceException("项目不存在或已删除");
        }
        // 根据项目 id 和 stageCode 查询阶段；未传 stageCode 时保留项目原阶段，避免空指针
        String projectStageId = null;
        if (project.getStageCode() != null) {
            LambdaQueryWrapper<ProjectStage> qw = new LambdaQueryWrapper<>();
            qw.eq(ProjectStage::getProjectId, projectId)
                    .eq(ProjectStage::getStageCode, project.getStageCode());
            ProjectStage stage = projectStageMapper.selectOne(qw);
            if (stage != null) {
                projectStageId = stage.getId();
            }
        }
        // 执行阶段手动维护，只允许 进行中(1) / 已结项(3) / 已终止(9)；历史 2 仅存量数据展示为进行中
        Integer runStage = project.getRunStage();
        boolean runStageProvided = runStage != null;
        if (runStageProvided && !ProjectRunStageEnum.DOING.getCode().equals(runStage)
                && !ProjectRunStageEnum.FINISHED.getCode().equals(runStage)
                && !ProjectRunStageEnum.TERMINATED.getCode().equals(runStage)) {
            throw new ServiceException("执行阶段只能设置为进行中、已结项或已终止");
        }
        boolean archived = false;
        if (Objects.equals(project.getStatus(), ProjectStatusEnum.ARCHIVED.getStatus())) {
            archived = true;
        }
        Date now = new Date();
        // 显式字段更新：只写入本次提交的字段，避免 updateById 把前端带的空串（如 applyNo=""）写进唯一索引
        lambdaUpdate().eq(Project::getId, projectId)
                .set(project.getProjectName() != null, Project::getProjectName, project.getProjectName())
                .set(project.getDescription() != null, Project::getDescription, project.getDescription())
                .set(project.getUserId() != null, Project::getUserId, project.getUserId())
                .set(project.getCollegeId() != null, Project::getCollegeId, project.getCollegeId())
                .set(project.getCollegeName() != null, Project::getCollegeName, project.getCollegeName())
                .set(project.getLeaderName() != null, Project::getLeaderName, project.getLeaderName())
                .set(project.getCloseBeginTime() != null, Project::getCloseBeginTime, project.getCloseBeginTime())
                .set(project.getCloseEndTime() != null, Project::getCloseEndTime, project.getCloseEndTime())
                .set(project.getPlanFinishTime() != null, Project::getPlanFinishTime, project.getPlanFinishTime())
                .set(project.getStatus() != null, Project::getStatus, project.getStatus())
                .set(project.getPublished() != null, Project::getPublished, project.getPublished())
                .set(project.getAutoUpdateProcess() != null, Project::getAutoUpdateProcess, project.getAutoUpdateProcess())
                .set(project.getOpenPrefix() != null, Project::getOpenPrefix, project.getOpenPrefix())
                .set(project.getOpenTaskPrivate() != null, Project::getOpenTaskPrivate, project.getOpenTaskPrivate())
                .set(project.getMsgNotify() != null, Project::getMsgNotify, project.getMsgNotify())
                .set(project.getNotifyDay() != null, Project::getNotifyDay, project.getNotifyDay())
                .set(projectStageId != null, Project::getProjectStageId, projectStageId)
                .set(runStageProvided, Project::getRunStage, runStage)
                .set(runStageProvided, Project::getFinishTime, ProjectRunStageEnum.FINISHED.getCode().equals(runStage)
                        ? (project.getFinishTime() != null ? project.getFinishTime() : now) : null)
                .set(archived, Project::getArchived, 1)
                .set(archived, Project::getArchivedTime, now)
                .set(Project::getUpdatedTime, now)
                .update();
        // 添加项目日志
        LogVO logVO = new LogVO();
        logVO.setLogType(LogTypeEnum.TRENDS.getStatus());
        logVO.setOperateType("edit");
        logVO.setType(ProjectStatusEnum.PROJECT.getStatusName());
        logVO.setPtId(projectId);
        logVO.setProjectId(projectId);
        logVO.setUserId(SecurityUtils.getUserId());
        logVO.setCreatedBy(SecurityUtils.getUsername());
        logVO.setCreatedTime(now);
        logVO.setUpdatedBy(SecurityUtils.getUsername());
        logVO.setUpdatedTime(now);
        projectLogService.run(logVO);

    }

    @Override
    public List<ProjectVO> queryAllProject() {
        List<ProjectVO> list = new ArrayList<>(10);
        // 查询未删除的项目
        LambdaQueryWrapper<Project> qw = new LambdaQueryWrapper<>();
        qw.eq(Project::getDeleted, 0);
        List<Project> projects = projectMapper.selectList(qw);
        if (CollectionUtils.isNotEmpty(projects)) {
            projects.forEach(a -> {
                ProjectVO projectVO = new ProjectVO();
                projectVO.setProjectId(a.getId());
                projectVO.setProjectName(a.getProjectName());
                projectVO.setStatus(a.getStatus());
                projectVO.setStatusName(ProjectStatusEnum.getStatusNameByStatus(a.getStatus()));
                list.add(projectVO);
            });

        }
        return list;
    }

    @Override
    public Long countProjectNum() {
        LambdaQueryWrapper<Project> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(Project::getDeleted, 0);
        if (projectMapper.selectCount(queryWrapper) == null) {
            return 0L;
        }
        return  projectMapper.selectCount(queryWrapper);
    }

    @Override
    public Map<String, Long> countProjectDeadlineStats() {
        // 统计口径与“我的项目”列表一致，按 SELF 范围查询当前用户可见项目
        ProjectReqVO query = new ProjectReqVO();
        Map<String, Object> row = projectMapper.countProjectDeadlineStats(
                query, SecurityUtils.getUserId(), DataScopes.SELF);
        Map<String, Long> result = new HashMap<>();
        // 空结果兜底为 0，避免前端拿到 null
        result.put("overdueProjectNum", readLong(row, "overdueProjectNum"));
        result.put("dueSoonProjectNum", readLong(row, "dueSoonProjectNum"));
        return result;
    }

    /**
     * 从统计查询结果中读取计数值，兼容 MyBatis Map 返回的 null 与数字类型差异。
     */
    private Long readLong(Map<String, Object> row, String key) {
        if (row == null) {
            return 0L;
        }
        Object value = row.get(key);
        if (value == null) {
            // 部分数据库驱动会把别名大小写做转换，这里做一次小写兜底
            value = row.get(key.toLowerCase());
        }
        return value instanceof Number ? ((Number) value).longValue() : 0L;
    }

    /**
     * 项目是否已逾期：未结项、未终止且设置了结束时间，且结束时间早于当前时间。
     */
    private boolean isProjectOverdue(ProjectResVO project) {
        if (project == null) {
            return false;
        }
        return ProjectDeadlinePolicy.isOverdue(project.getCloseEndTime(), project.getRunStage(), new Date());
    }

}
