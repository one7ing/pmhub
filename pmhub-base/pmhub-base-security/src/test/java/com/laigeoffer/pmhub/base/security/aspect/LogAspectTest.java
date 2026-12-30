package com.laigeoffer.pmhub.base.security.aspect;

import com.laigeoffer.pmhub.api.system.LogFeignService;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysOperLog;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 操作日志切面异步保存逻辑测试。
 */
class LogAspectTest {

    /**
     * 正常保存：通过内部来源标识调用日志服务。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSendOperLogThroughFeign() throws Exception {
        LogAspect aspect = new LogAspect();
        LogFeignService logFeignService = mock(LogFeignService.class);
        ObjectProvider<LogFeignService> feignProvider = mock(ObjectProvider.class);
        when(feignProvider.getIfAvailable()).thenReturn(logFeignService);
        when(logFeignService.saveLog(any(SysOperLog.class), eq(SecurityConstants.INNER))).thenReturn(R.ok(Boolean.TRUE));
        ReflectionTestUtils.setField(aspect, "logFeignServiceProvider", feignProvider);
        ReflectionTestUtils.setField(aspect, "threadPoolTaskExecutor", null);

        SysOperLog operLog = new SysOperLog();
        operLog.setTitle("参数管理");

        assertDoesNotThrow(() -> ReflectionTestUtils.invokeMethod(aspect, "persistOperLog", operLog));
        verify(logFeignService).saveLog(operLog, SecurityConstants.INNER);
    }

    /**
     * 日志服务异常：切面吞掉异常，不影响主业务返回。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldIgnoreFeignException() throws Exception {
        LogAspect aspect = new LogAspect();
        LogFeignService logFeignService = mock(LogFeignService.class);
        ObjectProvider<LogFeignService> feignProvider = mock(ObjectProvider.class);
        when(feignProvider.getIfAvailable()).thenReturn(logFeignService);
        when(logFeignService.saveLog(any(SysOperLog.class), eq(SecurityConstants.INNER))).thenThrow(new RuntimeException("系统服务不可用"));
        ReflectionTestUtils.setField(aspect, "logFeignServiceProvider", feignProvider);
        ReflectionTestUtils.setField(aspect, "threadPoolTaskExecutor", null);

        SysOperLog operLog = new SysOperLog();
        operLog.setTitle("参数管理");

        assertDoesNotThrow(() -> ReflectionTestUtils.invokeMethod(aspect, "persistOperLog", operLog));
    }
}