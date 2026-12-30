package com.laigeoffer.pmhub.auth.service;

import com.laigeoffer.pmhub.api.system.LogFeignService;
import com.laigeoffer.pmhub.base.core.constant.Constants;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysLogininfor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * 登录日志客户端信息采集测试
 */
class SysRecordLogServiceTest {

    private LogFeignService logFeignService;

    private SysRecordLogService recordLogService;

    @BeforeEach
    void setUp() {
        logFeignService = mock(LogFeignService.class);
        recordLogService = new SysRecordLogService(logFeignService);
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void shouldFillBrowserOsAndInternalIpLocation() {
        // 模拟浏览器登录请求
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        recordLogService.recordLogininfor("admin", Constants.LOGIN_SUCCESS, "登录成功");

        // 断言写入的日志字段均有真实值
        ArgumentCaptor<SysLogininfor> captor = ArgumentCaptor.forClass(SysLogininfor.class);
        verify(logFeignService).saveLogininfor(captor.capture(), eq(SecurityConstants.INNER));
        SysLogininfor log = captor.getValue();
        assertEquals("admin", log.getUserName());
        assertEquals("127.0.0.1", log.getIpaddr());
        assertEquals("内网IP", log.getLoginLocation());
        assertEquals(Constants.LOGIN_SUCCESS_STATUS, log.getStatus());
        assertEquals("Chrome", log.getBrowser());
        assertEquals("Windows 10/11", log.getOs());
    }

    @Test
    void shouldUseUnknownFallbackWhenUserAgentMissing() {
        // 模拟没有 User-Agent 的请求，仍要保证字段不是空字符串
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        recordLogService.recordLogininfor("ghost", Constants.LOGIN_FAIL, "用户不存在");

        ArgumentCaptor<SysLogininfor> captor = ArgumentCaptor.forClass(SysLogininfor.class);
        verify(logFeignService).saveLogininfor(captor.capture(), eq(SecurityConstants.INNER));
        SysLogininfor log = captor.getValue();
        assertEquals(Constants.LOGIN_FAIL_STATUS, log.getStatus());
        assertEquals("未知", log.getBrowser());
        assertEquals("未知", log.getOs());
        assertEquals("内网IP", log.getLoginLocation());
    }

    @Test
    void shouldUseUnknownFallbackWhenUserAgentCannotBeParsed() {
        // 模拟无法识别的客户端 UA
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("User-Agent", "curl/8.0.1");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        recordLogService.recordLogininfor("admin", Constants.LOGOUT, "退出成功");

        ArgumentCaptor<SysLogininfor> captor = ArgumentCaptor.forClass(SysLogininfor.class);
        verify(logFeignService).saveLogininfor(captor.capture(), eq(SecurityConstants.INNER));
        SysLogininfor log = captor.getValue();
        assertEquals(Constants.LOGIN_SUCCESS_STATUS, log.getStatus());
        assertEquals("未知", log.getBrowser());
        assertEquals("未知", log.getOs());
    }

    @Test
    void shouldResolveEdgeAndMacOs() {
        // 模拟 Edge + macOS 客户端
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("127.0.0.1");
        request.addHeader("User-Agent", "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36 Edg/120.0.0.0");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

        recordLogService.recordLogininfor("admin", Constants.LOGIN_SUCCESS, "登录成功");

        ArgumentCaptor<SysLogininfor> captor = ArgumentCaptor.forClass(SysLogininfor.class);
        verify(logFeignService).saveLogininfor(captor.capture(), eq(SecurityConstants.INNER));
        SysLogininfor log = captor.getValue();
        assertEquals("Edge", log.getBrowser());
        assertEquals("macOS", log.getOs());
    }
}