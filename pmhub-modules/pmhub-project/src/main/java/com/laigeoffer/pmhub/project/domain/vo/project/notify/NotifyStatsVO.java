package com.laigeoffer.pmhub.project.domain.vo.project.notify;

import lombok.Data;

/**
 * 预警台账顶部的三张统计卡。
 * <p>
 * 三个数都要跟当前筛选条件联动：切到某个项目后，"今日新增"应该是这个项目今天的量，
 * 而不是全校的量，否则卡片和列表对不上，看的人第一反应是数据错了。
 *
 * @author pmhub
 */
@Data
public class NotifyStatsVO {

    /** 今日新增 */
    private Long todayNew;

    /** 逾期未处理 */
    private Long overdueUnhandled;

    /** 本周已处理 */
    private Long weekHandled;
}
