package com.laigeoffer.pmhub.monitor.controller;

import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.base.security.annotation.RequiresPermissions;
import com.laigeoffer.pmhub.base.security.utils.SecurityUtils;
import com.laigeoffer.pmhub.monitor.alert.MonitorAlertQueryService;
import com.laigeoffer.pmhub.monitor.alert.dto.AlertDetailVO;
import com.laigeoffer.pmhub.monitor.alert.dto.AlertHistoryVO;
import com.laigeoffer.pmhub.monitor.alert.dto.AlertOverviewVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 监控告警看板接口。
 * <p>
 * 所有接口走主站 JWT 鉴权与 {@code monitor:view} 权限；处理人从登录态获取，
 * 不接收前端传入的用户名。非法筛选参数或业务状态冲突返回 {@code R.fail(msg)}。
 *
 * @author pmhub
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/monitor/alerts")
public class MonitorAlertController {

    private final MonitorAlertQueryService queryService;

    /** 告警看板总览：状态、统计与活动时间线一次性返回。 */
    @RequiresPermissions("monitor:view")
    @GetMapping("/overview")
    public R<AlertOverviewVO> overview() {
        return R.ok(queryService.overview());
    }

    /** 历史告警分页列表，支持时间范围、级别、服务与处理状态筛选。 */
    @RequiresPermissions("monitor:view")
    @GetMapping("/history")
    public R<AlertHistoryVO> history(@RequestParam(required = false) String range,
                                     @RequestParam(required = false) String startTime,
                                     @RequestParam(required = false) String endTime,
                                     @RequestParam(required = false) String level,
                                     @RequestParam(required = false) String serviceName,
                                     @RequestParam(required = false) String handleStatus,
                                     @RequestParam(required = false) Integer pageNum,
                                     @RequestParam(required = false) Integer pageSize) {
        try {
            return R.ok(queryService.history(range, startTime, endTime, level, serviceName,
                    handleStatus, pageNum, pageSize));
        } catch (IllegalArgumentException e) {
            return R.fail(e.getMessage());
        }
    }

    /** 告警详情，包含各通道最近通知记录。 */
    @RequiresPermissions("monitor:view")
    @GetMapping("/{id}")
    public R<AlertDetailVO> detail(@PathVariable Long id) {
        try {
            return R.ok(queryService.detail(id));
        } catch (IllegalArgumentException e) {
            return R.fail(e.getMessage());
        }
    }

    /** 认领处理一条未确认的活动告警，处理人取当前登录用户。 */
    @RequiresPermissions("monitor:view")
    @PostMapping("/{id}/handle")
    public R<AlertDetailVO> handle(@PathVariable Long id) {
        try {
            LoginUser loginUser = SecurityUtils.getLoginUser();
            String handlerName = StringUtils.isNotBlank(loginUser.getNickName())
                    ? loginUser.getNickName() : loginUser.getUsername();
            return R.ok(queryService.handle(id, loginUser.getUserId(), handlerName));
        } catch (IllegalArgumentException e) {
            return R.fail(e.getMessage());
        }
    }
}