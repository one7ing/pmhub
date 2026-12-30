package com.laigeoffer.pmhub.project.mapper;

import java.util.Date;

/**
 * 项目业务指标的统计查询。
 * <p>
 * 指标只做 count，不需要实体映射，所以单独开一个 Mapper 而不是塞进 ProjectTaskMapper：
 * 指标的口径和业务列表不一样（比如逾期是"过了截止时间且没完成"），
 * 混在一起以后改业务查询很容易顺手把指标也算错。
 * <p>
 * SQL 全部写在 mapper/metrics/ProjectMetricsMapper.xml，和项目里其他查询保持一致，
 * 不在 Java 里拼字符串。
 *
 * @author pmhub
 */
public interface ProjectMetricsMapper {

    /** 未删除的任务总数 */
    Long countTasks();

    /** 今日新增的未删除任务数 */
    Long countTasksCreatedToday();

    /** 已结束时间已过且未结项、未终止的项目数 */
    Long countOverdueProjects();

    /** 最老一个逾期项目的结束时间，没有逾期项目时返回 null */
    Date minOverdueProjectEndTime();
}
