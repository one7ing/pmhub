package com.laigeoffer.pmhub.project.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.laigeoffer.pmhub.project.domain.ProjectTaskNotify;
import com.laigeoffer.pmhub.project.domain.vo.project.notify.NotifyItemVO;
import com.laigeoffer.pmhub.project.domain.vo.project.notify.NotifyQuery;
import com.laigeoffer.pmhub.project.domain.vo.project.notify.NotifyStatsVO;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;

/**
 * @author canghe
 * @date 2023-03-16 11:23
 */
public interface ProjectTaskNotifyMapper extends BaseMapper<ProjectTaskNotify> {

    /**
     * 预警台账分页。数据范围由 scopeType 决定，前端传不进来。
     *
     * @param query          筛选条件
     * @param scopeType      ALL / COLLEGE / SELF
     * @param scopeUserId    SELF 范围下的当前登录人
     * @param scopeDeptIds COLLEGE 范围下的生效部门集合
     */
    List<NotifyItemVO> selectNotifyPage(@Param("q") NotifyQuery query,
                                        @Param("scopeType") String scopeType,
                                        @Param("scopeUserId") Long scopeUserId,
                                        @Param("scopeDeptIds") Collection<Long> scopeDeptIds);

    /**
     * 三张统计卡。和列表用同一套筛选与范围，否则卡片和列表对不上。
     */
    NotifyStatsVO selectNotifyStats(@Param("q") NotifyQuery query,
                                    @Param("scopeType") String scopeType,
                                    @Param("scopeUserId") Long scopeUserId,
                                    @Param("scopeDeptIds") Collection<Long> scopeDeptIds);

    /**
     * 标记已读。范围条件写在 update 的 where 里，
     * 拿别人的 id 来调只会更新 0 行，不需要先查后判。
     */
    int updateRead(@Param("ids") List<String> ids,
                   @Param("scopeType") String scopeType,
                   @Param("scopeUserId") Long scopeUserId,
                   @Param("scopeDeptIds") Collection<Long> scopeDeptIds);

    /**
     * 标记已处理，顺带置为已读——处理过的记录还挂着"未读"没有意义。
     */
    int updateHandled(@Param("ids") List<String> ids,
                      @Param("handleBy") Long handleBy,
                      @Param("scopeType") String scopeType,
                      @Param("scopeUserId") Long scopeUserId,
                      @Param("scopeDeptIds") Collection<Long> scopeDeptIds);
}
