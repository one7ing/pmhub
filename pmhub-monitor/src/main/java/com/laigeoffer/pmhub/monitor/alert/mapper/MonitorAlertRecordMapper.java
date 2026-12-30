package com.laigeoffer.pmhub.monitor.alert.mapper;

import com.laigeoffer.pmhub.base.core.mapper.BaseMapperPlus;
import com.laigeoffer.pmhub.monitor.alert.domain.MonitorAlertRecord;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * 监控告警记录 Mapper。
 *
 * @author pmhub
 */
public interface MonitorAlertRecordMapper extends BaseMapperPlus<MonitorAlertRecordMapper, MonitorAlertRecord, MonitorAlertRecord> {

    /**
     * 按活动态去重键查当前活动告警。
     *
     * @param activeKey 活动态去重键
     * @return 活动告警；不存在返回 null
     */
    MonitorAlertRecord selectByActiveKey(@Param("activeKey") String activeKey);

    /**
     * 查询全部活动告警，按级别与触发时间倒序。
     *
     * @return 活动告警列表
     */
    List<MonitorAlertRecord> selectActiveList();

    /**
     * 查询活动告警状态计数。
     *
     * @return 含 total、urgent、attention、unacknowledged、processing 的统计行
     */
    Map<String, Object> selectActiveSummary();

    /**
     * 统计 24 小时窗口内按 2 小时桶与首次触发级别分组的告警数。
     *
     * @param startTime 窗口开始时间
     * @param endTime   窗口结束时间
     * @return 每行含 bucketIndex、triggerLevel、total
     */
    List<Map<String, Object>> selectTrendBuckets(@Param("startTime") Date startTime,
                                                 @Param("endTime") Date endTime);

    /**
     * 统计 24 小时窗口内按服务与首次触发级别分组的告警数。
     *
     * @param startTime 窗口开始时间
     * @param endTime   窗口结束时间
     * @return 每行含 serviceName、serviceLabel、triggerLevel、total
     */
    List<Map<String, Object>> selectServiceDistribution(@Param("startTime") Date startTime,
                                                        @Param("endTime") Date endTime);

    /**
     * 统计 24 小时窗口内按服务与 2 小时桶分组的告警数。
     *
     * @param startTime 窗口开始时间
     * @param endTime   窗口结束时间
     * @return 每行含 serviceName、serviceLabel、bucketIndex、total
     */
    List<Map<String, Object>> selectServiceHeatmap(@Param("startTime") Date startTime,
                                                   @Param("endTime") Date endTime);

    /**
     * 统计指定时间后已恢复告警按自然日分组的恢复条数与平均持续秒数。
     *
     * @param startTime 统计开始时间
     * @return 每行含 recoverDate、recoveredCount、avgDurationSeconds
     */
    List<Map<String, Object>> selectRecoveryByDay(@Param("startTime") Date startTime);

    /**
     * 查询已恢复且超过保留期的告警 ID。
     *
     * @param before 截止时间
     * @param limit  单批条数
     * @return 告警 ID 列表
     */
    List<Long> selectRecoveredIdsBefore(@Param("before") Date before, @Param("limit") int limit);

    /**
     * 历史告警总数查询，按时间、级别、服务与处理状态过滤。
     *
     * @param startTime    触发时间下界
     * @param endTime      触发时间上界
     * @param level        级别，可为空
     * @param serviceName  服务名，可为空
     * @param handleStatus 处理状态，可为空
     * @return 符合条件的总数
     */
    long countHistory(@Param("startTime") Date startTime,
                      @Param("endTime") Date endTime,
                      @Param("level") String level,
                      @Param("serviceName") String serviceName,
                      @Param("handleStatus") String handleStatus);

    /**
     * 历史告警分页查询，按触发时间倒序。
     *
     * @param startTime    触发时间下界
     * @param endTime      触发时间上界
     * @param level        级别，可为空
     * @param serviceName  服务名，可为空
     * @param handleStatus 处理状态，可为空
     * @param offset       偏移量
     * @param limit        每页条数
     * @return 当前页告警列表
     */
    List<MonitorAlertRecord> selectHistoryPage(@Param("startTime") Date startTime,
                                               @Param("endTime") Date endTime,
                                               @Param("level") String level,
                                               @Param("serviceName") String serviceName,
                                               @Param("handleStatus") String handleStatus,
                                               @Param("offset") int offset,
                                               @Param("limit") int limit);

    /**
     * 认领处理一条活动且未确认的告警：仅当条件满足时更新为处理中。
     *
     * @param id          告警 ID
     * @param handlerId   处理人用户 ID
     * @param handlerName 处理人姓名
     * @param handledAt   处理时间
     * @return 影响行数，1 表示认领成功
     */
    int markProcessing(@Param("id") Long id,
                       @Param("handlerId") Long handlerId,
                       @Param("handlerName") String handlerName,
                       @Param("handledAt") Date handledAt);

    /**
     * 自动恢复一条活动告警：显式将 active_key 置空，避免 MyBatis-Plus 默认忽略 null 字段。
     *
     * @param id              告警 ID
     * @param recoveredAt     恢复时间
     * @param durationSeconds 持续秒数
     * @param updatedAt       更新时间
     * @return 影响行数，1 表示恢复成功
     */
    int markRecovered(@Param("id") Long id,
                      @Param("recoveredAt") Date recoveredAt,
                      @Param("durationSeconds") long durationSeconds,
                      @Param("updatedAt") Date updatedAt);
}