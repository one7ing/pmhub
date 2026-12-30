package com.laigeoffer.pmhub.project.job;

import com.laigeoffer.pmhub.base.core.enums.NotifyTypeEnum;
import com.laigeoffer.pmhub.project.domain.ProjectTaskNotify;

import java.time.LocalDate;
import java.util.Date;

/**
 * 任务类预警记录的构造工具。
 * <p>
 * 四个扫描任务都要往 pmhub_project_task_notify 写记录，字段越来越多（类型、级别、去重日期、状态…），
 * 分散在各处手写迟早漏一个。这里统一构造，谁写都长一个样。
 * <p>
 * 只管"构造"，不管落库和投递：各 Job 自己去重、自己处理插入异常，
 * 因为它们的去重粒度并不一样（待逾期只发一次，已逾期按天算）。
 *
 * @author pmhub
 */
final class NotifyRecordSupport {

    private NotifyRecordSupport() {
    }

    /**
     * 构造一条任务预警。
     *
     * @param type      预警类型，决定 bizType / notifyType / 默认级别
     * @param projectId 项目 id
     * @param taskId    任务 id
     * @param taskName  任务名
     * @param closeTime 任务截止时间，列表上用来算"还剩几天"
     * @param userId    接收人
     * @param title     标题
     * @param content   正文
     * @param today     生成日期，参与同日去重
     */
    static ProjectTaskNotify taskAlert(NotifyTypeEnum type, String projectId, String taskId, String taskName,
                                       Date closeTime, Long userId, String title, String content, LocalDate today) {
        ProjectTaskNotify notify = new ProjectTaskNotify();
        notify.setProjectId(projectId);
        notify.setTaskId(taskId);
        notify.setTaskName(taskName);
        notify.setBizType(type.getBizType());
        notify.setBizId(taskId);
        notify.setNotifyType(type.getCode());
        notify.setNotifyLevel(type.getLevel());
        notify.setTitle(title);
        notify.setContent(content);
        notify.setUserId(userId.intValue());
        notify.setOverdue(NotifyTypeEnum.TASK_OVERDUE == type ? 1 : 0);
        notify.setCloseTime(closeTime);
        notify.setReadStatus(0);
        notify.setHandleStatus(0);
        notify.setNotifyDate(java.sql.Date.valueOf(today));
        notify.setCreatedTime(new Date());
        notify.setUpdatedTime(new Date());
        return notify;
    }
}
