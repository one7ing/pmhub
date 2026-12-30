package com.laigeoffer.pmhub.monitor.alert.mapper;

import com.laigeoffer.pmhub.base.core.mapper.BaseMapperPlus;
import com.laigeoffer.pmhub.monitor.alert.domain.MonitorAlertNotifyRecord;
import org.apache.ibatis.annotations.Param;

import java.util.Date;
import java.util.List;

/**
 * 告警渠道发送记录 Mapper。
 *
 * @author pmhub
 */
public interface MonitorAlertNotifyRecordMapper extends BaseMapperPlus<MonitorAlertNotifyRecordMapper, MonitorAlertNotifyRecord, MonitorAlertNotifyRecord> {

    /**
     * 按告警 ID 与渠道编码查通知记录。
     *
     * @param alertId     告警 ID
     * @param channelCode 渠道编码
     * @return 通知记录；不存在返回 null
     */
    MonitorAlertNotifyRecord selectByAlertAndChannel(@Param("alertId") Long alertId,
                                                     @Param("channelCode") String channelCode);

    /**
     * 按告警 ID 查全部渠道通知记录。
     *
     * @param alertId 告警 ID
     * @return 通知记录列表
     */
    List<MonitorAlertNotifyRecord> selectByAlertId(@Param("alertId") Long alertId);

    /**
     * 按告警 ID 集合批量查询通知记录。
     *
     * @param alertIds 告警 ID 集合
     * @return 通知记录列表
     */
    List<MonitorAlertNotifyRecord> selectByAlertIds(@Param("alertIds") List<Long> alertIds);

    /**
     * 按告警 ID 集合删除通知记录。
     *
     * @param alertIds 告警 ID 集合
     * @return 删除条数
     */
    int deleteByAlertIds(@Param("alertIds") List<Long> alertIds);

    /**
     * 查询每个渠道最近一次尝试记录，用于看板顶部通道状态。
     *
     * @return 每个渠道最新一条通知记录
     */
    List<MonitorAlertNotifyRecord> selectLatestPerChannel();

    /**
     * 统计指定渠道在时间后的最近一次发送时间与状态（无记录返回 null）。
     *
     * @param channelCode 渠道编码
     * @param since       统计起点
     * @return 最近一条记录
     */
    MonitorAlertNotifyRecord selectLatestByChannelSince(@Param("channelCode") String channelCode,
                                                        @Param("since") Date since);
}