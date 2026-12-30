package com.laigeoffer.pmhub.project.service.test;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.project.domain.ProjectTask;
import com.laigeoffer.pmhub.project.domain.TcWorkItemLink;
import com.laigeoffer.pmhub.project.mapper.ProjectTaskMapper;
import com.laigeoffer.pmhub.project.mapper.TcWorkItemLinkMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 测试用例 / 执行结果与项目工作项（需求、任务、缺陷）的关联读写。
 * <p>
 * 数据源是项目管理的 pmhub_project_task，这里只维护关联关系与摘要展示，
 * 不修改工作项本身（提缺陷除外，由执行 Service 负责创建）。
 *
 * @author pmhub
 */
@Service
@RequiredArgsConstructor
public class TestWorkItemLinkService {

    private final TcWorkItemLinkMapper linkMapper;
    private final ProjectTaskMapper projectTaskMapper;
    private final TestAccessGuard accessGuard;

    /**
     * 查询某个业务对象（用例 / 执行结果）关联的工作项摘要。
     */
    public List<Map<String, Object>> summaries(String bizType, String bizId) {
        List<TcWorkItemLink> links = listLinks(bizType, bizId);
        Map<String, Map<String, Object>> summaryMap = summaryMap(links);
        List<Map<String, Object>> list = new ArrayList<>();
        for (TcWorkItemLink link : links) {
            Map<String, Object> summary = new LinkedHashMap<>(summaryMap.get(link.getWorkItemId()));
            summary.put("linkId", link.getId());
            list.add(summary);
        }
        return list;
    }

    /**
     * 按关联记录批量取工作项摘要（已删除的工作项不在返回 map 中，聚合时自动过滤）。
     */
    public Map<String, Map<String, Object>> summaryMap(Collection<TcWorkItemLink> links) {
        if (links == null || links.isEmpty()) {
            return Collections.emptyMap();
        }
        Set<String> ids = new LinkedHashSet<>();
        for (TcWorkItemLink link : links) {
            ids.add(link.getWorkItemId());
        }
        List<ProjectTask> tasks = projectTaskMapper.selectBatchIds(ids);
        Map<String, Map<String, Object>> result = new LinkedHashMap<>();
        if (tasks == null) {
            return result;
        }
        for (ProjectTask task : tasks) {
            if (task.getDeleted() != null && task.getDeleted() == 1) {
                continue;
            }
            result.put(task.getId(), toSummary(task));
        }
        return result;
    }

    /**
     * 工作项摘要结构：编号、名称、类型、状态、优先级等。
     */
    public Map<String, Object> toSummary(ProjectTask task) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("workItemId", task.getId());
        item.put("identifier", task.getIdentifier());
        item.put("taskName", task.getTaskName());
        item.put("workItemType", task.getWorkItemType());
        item.put("workItemTypeName", TestConstants.workItemTypeName(task.getWorkItemType()));
        item.put("taskPriority", task.getTaskPriority());
        item.put("priorityName", TestConstants.workItemPriorityName(task.getTaskPriority()));
        item.put("status", task.getStatus());
        item.put("statusName", TestConstants.workItemStatusName(task.getStatus()));
        item.put("projectId", task.getProjectId());
        return item;
    }

    public List<TcWorkItemLink> listLinks(String bizType, String bizId) {
        if (bizType == null || bizId == null) {
            return Collections.emptyList();
        }
        List<TcWorkItemLink> list = linkMapper.selectList(new LambdaQueryWrapper<TcWorkItemLink>()
                .eq(TcWorkItemLink::getBizType, bizType)
                .eq(TcWorkItemLink::getBizId, bizId)
                .orderByAsc(TcWorkItemLink::getCreatedTime));
        return list == null ? Collections.emptyList() : list;
    }

    /**
     * 按 ID 查询关联记录。
     */
    public TcWorkItemLink findLink(String linkId) {
        if (linkId == null || linkId.isBlank()) {
            return null;
        }
        return linkMapper.selectById(linkId);
    }

    /**
     * 整组重写关联：先校验工作项存在、未删除且属于指定项目，再去重写入。
     */
    public void replaceLinks(String bizType, String bizId, List<String> workItemIds, String projectId) {
        List<ProjectTask> tasks = validateTasks(workItemIds, projectId);
        linkMapper.delete(new LambdaQueryWrapper<TcWorkItemLink>()
                .eq(TcWorkItemLink::getBizType, bizType)
                .eq(TcWorkItemLink::getBizId, bizId));
        for (ProjectTask task : tasks) {
            insertLink(bizType, bizId, task);
        }
    }

    /**
     * 追加关联（已存在的自动跳过），返回实际新增数量。
     */
    public int addLinks(String bizType, String bizId, List<String> workItemIds, String projectId) {
        List<ProjectTask> tasks = validateTasks(workItemIds, projectId);
        Set<String> existing = new LinkedHashSet<>();
        for (TcWorkItemLink link : listLinks(bizType, bizId)) {
            existing.add(link.getWorkItemId());
        }
        int added = 0;
        for (ProjectTask task : tasks) {
            if (existing.add(task.getId())) {
                insertLink(bizType, bizId, task);
                added++;
            }
        }
        return added;
    }

    /**
     * 写入一条关联记录（供提缺陷在同一事务内调用）。
     */
    public TcWorkItemLink linkTask(String bizType, String bizId, ProjectTask task) {
        return insertLink(bizType, bizId, task);
    }

    public void removeLink(String linkId, String bizType, String bizId) {
        TcWorkItemLink link = linkId == null ? null : linkMapper.selectById(linkId);
        if (link == null) {
            throw new ServiceException("关联关系不存在或已解除");
        }
        if (bizType != null && !bizType.equals(link.getBizType())) {
            throw new ServiceException("关联关系不属于当前业务对象");
        }
        if (bizId != null && !bizId.equals(link.getBizId())) {
            throw new ServiceException("关联关系不属于当前业务对象");
        }
        linkMapper.deleteById(linkId);
    }

    /**
     * 物理删除某个业务对象的全部关联（彻底删除用例时调用）。
     */
    public void removeAllLinks(String bizType, String bizId) {
        linkMapper.delete(new LambdaQueryWrapper<TcWorkItemLink>()
                .eq(TcWorkItemLink::getBizType, bizType)
                .eq(TcWorkItemLink::getBizId, bizId));
    }

    /**
     * 用例关联复制到新用例（复制/批量复制场景）。
     */
    public void copyLinks(String fromBizType, String fromBizId, String toBizType, String toBizId) {
        for (TcWorkItemLink link : listLinks(fromBizType, fromBizId)) {
            TcWorkItemLink copy = new TcWorkItemLink();
            copy.setBizType(toBizType);
            copy.setBizId(toBizId);
            copy.setWorkItemId(link.getWorkItemId());
            copy.setWorkItemType(link.getWorkItemType());
            copy.setCreatedBy(accessGuard.currentUsername());
            copy.setCreatedTime(new Date());
            linkMapper.insert(copy);
        }
    }

    /**
     * 是否为缺陷类型的工作项关联。
     */
    public boolean isBug(TcWorkItemLink link) {
        return TestConstants.WORK_ITEM_BUG.equals(link.getWorkItemType());
    }

    private TcWorkItemLink insertLink(String bizType, String bizId, ProjectTask task) {
        TcWorkItemLink link = new TcWorkItemLink();
        link.setBizType(bizType);
        link.setBizId(bizId);
        link.setWorkItemId(task.getId());
        link.setWorkItemType(task.getWorkItemType() == null ? TestConstants.WORK_ITEM_TASK : task.getWorkItemType());
        link.setCreatedBy(accessGuard.currentUsername());
        link.setCreatedTime(new Date());
        linkMapper.insert(link);
        return link;
    }

    /**
     * 校验工作项：必须存在、未删除；传了 projectId 时必须属于该项目。
     */
    public List<ProjectTask> validateTasks(List<String> workItemIds, String projectId) {
        if (workItemIds == null || workItemIds.isEmpty()) {
            return Collections.emptyList();
        }
        Set<String> ids = new LinkedHashSet<>();
        for (String id : workItemIds) {
            if (id != null && !id.isBlank()) {
                ids.add(id.trim());
            }
        }
        if (ids.size() > TestConstants.MAX_BATCH_SIZE) {
            throw new ServiceException("一次最多关联 " + TestConstants.MAX_BATCH_SIZE + " 个工作项");
        }
        List<ProjectTask> tasks = ids.isEmpty() ? Collections.emptyList() : projectTaskMapper.selectBatchIds(ids);
        Map<String, ProjectTask> taskMap = new LinkedHashMap<>();
        if (tasks != null) {
            for (ProjectTask task : tasks) {
                taskMap.put(task.getId(), task);
            }
        }
        List<ProjectTask> result = new ArrayList<>();
        for (String id : ids) {
            ProjectTask task = taskMap.get(id);
            if (task == null || task.getDeleted() != null && task.getDeleted() == 1) {
                throw new ServiceException("所选工作项不存在或已删除");
            }
            if (projectId != null && !projectId.isBlank() && !projectId.equals(task.getProjectId())) {
                throw new ServiceException("所选工作项不属于当前测试计划关联的项目");
            }
            result.add(task);
        }
        return result;
    }
}