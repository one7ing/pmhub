package com.laigeoffer.pmhub.monitor.controller;

import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.security.annotation.RequiresPermissions;
import com.laigeoffer.pmhub.monitor.dashboard.DashboardService;
import com.laigeoffer.pmhub.monitor.dashboard.dto.DashboardVO;
import com.laigeoffer.pmhub.monitor.dashboard.dto.ServiceMonitorVO;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 监控中心总览与服务详情聚合接口。
 * <p>
 * 只读接口，走主站 JWT 鉴权与 {@code monitor:view} 权限；
 * 服务名必须在监控白名单内，否则返回 400。
 *
 * @author pmhub
 */
@RestController
@RequestMapping("/monitor")
public class MonitorDashboardController {

    private final DashboardService dashboardService;

    public MonitorDashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    /** 总览页聚合数据 */
    @RequiresPermissions("monitor:view")
    @GetMapping("/dashboard")
    public R<DashboardVO> dashboard() {
        return R.ok(dashboardService.dashboard());
    }

    /** 单个服务详情 */
    @RequiresPermissions("monitor:view")
    @GetMapping("/services/{serviceName}")
    public ResponseEntity<R<ServiceMonitorVO>> serviceDetail(@PathVariable String serviceName) {
        try {
            return ResponseEntity.ok(R.ok(dashboardService.serviceDetail(serviceName)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(R.fail(e.getMessage()));
        }
    }
}