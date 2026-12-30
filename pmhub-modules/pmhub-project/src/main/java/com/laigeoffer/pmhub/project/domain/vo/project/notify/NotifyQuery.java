package com.laigeoffer.pmhub.project.domain.vo.project.notify;

import com.laigeoffer.pmhub.base.core.core.domain.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 预警台账查询条件。
 * <p>
 * 这里<b>没有</b>数据范围参数。范围由后端按角色算（见 ProjectScope），
 * 前端能传的只有筛选条件，否则改个请求就能看全校。
 *
 * @author pmhub
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class NotifyQuery extends PageQuery {

    private static final long serialVersionUID = 1L;

    /** 项目 id */
    private String projectId;

    /** 预警类型，见 NotifyTypeEnum */
    private String notifyType;

    /** 级别：1 提示 2 警告 3 严重 */
    private Integer notifyLevel;

    /** 0 未读 1 已读，null 为全部 */
    private Integer readStatus;

    /** 0 未处理 1 已处理，null 为全部 */
    private Integer handleStatus;

    /** 触发时间起，yyyy-MM-dd */
    private String beginTime;

    /** 触发时间止，yyyy-MM-dd */
    private String endTime;

    /** 关键字：项目名 / 任务名 / 接收人 */
    private String keyword;
}
