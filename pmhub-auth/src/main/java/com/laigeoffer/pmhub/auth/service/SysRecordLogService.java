package com.laigeoffer.pmhub.auth.service;

import com.laigeoffer.pmhub.api.system.LogFeignService;
import com.laigeoffer.pmhub.base.core.constant.Constants;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysLogininfor;
import com.laigeoffer.pmhub.base.core.utils.ServletUtils;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.base.core.utils.ip.AddressUtils;
import com.laigeoffer.pmhub.base.core.utils.ip.IpUtils;
import org.springframework.stereotype.Component;

import javax.servlet.http.HttpServletRequest;
import java.util.Locale;

/**
 * 记录日志方法
 *
 * @author canghe
 */
@Component
public class SysRecordLogService {

    /**
     * 无法解析客户端信息时的兜底展示值，避免登录日志出现空列
     */
    private static final String UNKNOWN_CLIENT = "未知";

    /**
     * 浏览器 User-Agent 请求头名称
     */
    private static final String USER_AGENT_HEADER = "User-Agent";

    private final LogFeignService remoteLogService;

    public SysRecordLogService(LogFeignService remoteLogService) {
        this.remoteLogService = remoteLogService;
    }

    /**
     * 记录登录信息
     *
     * @param username 用户名
     * @param status   状态
     * @param message  消息内容
     * @return
     */
    public void recordLogininfor(String username, String status, String message) {
        // 组装登录日志基础信息（账号、提示、状态）
        SysLogininfor logininfor = new SysLogininfor();
        logininfor.setUserName(username);
        logininfor.setMsg(message);
        // 日志状态
        if (StringUtils.equalsAny(status, Constants.LOGIN_SUCCESS, Constants.LOGOUT, Constants.REGISTER)) {
            logininfor.setStatus(Constants.LOGIN_SUCCESS_STATUS);
        } else if (Constants.LOGIN_FAIL.equals(status)) {
            logininfor.setStatus(Constants.LOGIN_FAIL_STATUS);
        }
        // 从当前请求读取客户端 IP，并解析登录地点
        HttpServletRequest request = ServletUtils.getRequest();
        String ip = IpUtils.getIpAddr(request);
        logininfor.setIpaddr(ip);
        logininfor.setLoginLocation(resolveLoginLocation(ip));
        // 从 User-Agent 解析浏览器和操作系统，保证页面字段有真实数据
        fillClientInfo(logininfor, request);
        // 远程写入登录日志
        remoteLogService.saveLogininfor(logininfor, SecurityConstants.INNER);
    }

    /**
     * 解析登录地点；内网 IP 返回“内网IP”，地址查询失败或返回未知时兜底为“未知”
     *
     * @param ip 客户端 IP
     * @return 登录地点
     */
    private String resolveLoginLocation(String ip) {
        String location = AddressUtils.getRealAddressByIP(ip);
        // 地址服务未启用或查询失败时统一展示“未知”，避免出现“XX XX”
        if (StringUtils.isEmpty(location) || StringUtils.equals(AddressUtils.UNKNOWN, location)) {
            return UNKNOWN_CLIENT;
        }
        return location;
    }

    /**
     * 填充客户端浏览器和操作系统信息
     *
     * @param logininfor 登录日志
     * @param request    当前请求
     */
    private void fillClientInfo(SysLogininfor logininfor, HttpServletRequest request) {
        String userAgent = request.getHeader(USER_AGENT_HEADER);
        // User-Agent 缺失时两个字段都写入兜底值
        if (StringUtils.isEmpty(userAgent)) {
            logininfor.setBrowser(UNKNOWN_CLIENT);
            logininfor.setOs(UNKNOWN_CLIENT);
            return;
        }
        logininfor.setBrowser(resolveBrowser(userAgent));
        logininfor.setOs(resolveOs(userAgent));
    }

    /**
     * 解析浏览器名称；仅保留用户可识别的浏览器名称，不展示日志里杂乱的版本号
     *
     * @param userAgent 原始 User-Agent
     * @return 浏览器名称
     */
    private String resolveBrowser(String userAgent) {
        String upper = userAgent.toUpperCase(Locale.ROOT);
        // 先判断常见内置浏览器，避免被其 Chrome 内核误判
        if (upper.contains("MICROMESSENGER")) {
            return "微信";
        }
        if (upper.contains("DINGTALK")) {
            return "钉钉";
        }
        if (upper.contains("EDG/") || upper.contains("EDGE/") || upper.contains("EDGA/") || upper.contains("EDGIOS/")) {
            return "Edge";
        }
        if (upper.contains("OPR/") || upper.contains("OPERA")) {
            return "Opera";
        }
        if (upper.contains("FIREFOX/")) {
            return "Firefox";
        }
        if (upper.contains("CHROME/") || upper.contains("CRIOS/")) {
            return "Chrome";
        }
        if (upper.contains("SAFARI/")) {
            return "Safari";
        }
        return UNKNOWN_CLIENT;
    }

    /**
     * 解析操作系统名称
     *
     * @param userAgent 原始 User-Agent
     * @return 操作系统名称
     */
    private String resolveOs(String userAgent) {
        String upper = userAgent.toUpperCase(Locale.ROOT);
        if (upper.contains("WINDOWS NT 10.0")) {
            return "Windows 10/11";
        }
        if (upper.contains("WINDOWS NT 6.3")) {
            return "Windows 8.1";
        }
        if (upper.contains("WINDOWS NT 6.2")) {
            return "Windows 8";
        }
        if (upper.contains("WINDOWS NT 6.1")) {
            return "Windows 7";
        }
        if (upper.contains("WINDOWS")) {
            return "Windows";
        }
        if (upper.contains("ANDROID")) {
            return "Android";
        }
        if (upper.contains("IPHONE") || upper.contains("IPAD") || upper.contains("IPOD")) {
            return "iOS";
        }
        if (upper.contains("MAC OS X") || upper.contains("MACINTOSH")) {
            return "macOS";
        }
        if (upper.contains("CROS")) {
            return "ChromeOS";
        }
        if (upper.contains("LINUX")) {
            return "Linux";
        }
        return UNKNOWN_CLIENT;
    }
}