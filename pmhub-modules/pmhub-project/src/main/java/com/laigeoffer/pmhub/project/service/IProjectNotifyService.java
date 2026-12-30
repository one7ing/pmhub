package com.laigeoffer.pmhub.project.service;

import com.github.pagehelper.PageInfo;
import com.laigeoffer.pmhub.project.domain.ProjectTaskNotify;
import com.laigeoffer.pmhub.project.domain.vo.project.notify.NotifyItemVO;
import com.laigeoffer.pmhub.project.domain.vo.project.notify.NotifyQuery;
import com.laigeoffer.pmhub.project.domain.vo.project.notify.NotifyStatsVO;

import java.util.List;

/**
 * 预警台账。
 * <p>
 * 读和写都带数据范围：查询按角色圈定可见范围，标记已读/已处理同样要校验归属，
 * 不能只靠前端不显示按钮（NFR-04）。
 *
 * @author pmhub
 */
public interface IProjectNotifyService {

    /**
     * 预警台账分页。
     */
    PageInfo<NotifyItemVO> page(NotifyQuery query);

    /**
     * 顶部三张统计卡，与列表共用同一套筛选与范围。
     */
    NotifyStatsVO stats(NotifyQuery query);

    /**
     * 标记已读。
     *
     * @return 实际更新条数（范围外的记录会被静默跳过）
     */
    int markRead(List<String> ids);

    /**
     * 标记已处理，同时置为已读。
     */
    int markHandled(List<String> ids);

    /**
     * 我的提醒，给旧的「我的提醒」入口用。
     */
    List<ProjectTaskNotify> myNotify();
}
