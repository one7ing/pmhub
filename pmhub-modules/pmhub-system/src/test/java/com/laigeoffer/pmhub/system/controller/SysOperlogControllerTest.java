package com.laigeoffer.pmhub.system.controller;

import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysOperLog;
import com.laigeoffer.pmhub.system.async.SystemExportService;
import com.laigeoffer.pmhub.system.service.ISysOperLogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 操作日志内部入库接口测试。
 */
@ExtendWith(MockitoExtension.class)
class SysOperlogControllerTest {

    @Mock
    private ISysOperLogService operLogService;

    @Mock
    private SystemExportService exportService;

    @InjectMocks
    private SysOperlogController controller;

    /**
     * 正常日志：写入服务并返回成功。
     */
    @Test
    void shouldInsertOperLogAndReturnSuccess() {
        SysOperLog operLog = new SysOperLog();
        operLog.setTitle("参数管理");

        R<Boolean> result = controller.add(operLog);

        assertEquals(R.SUCCESS, result.getCode());
        assertEquals(Boolean.TRUE, result.getData());
        verify(operLogService).insertOperlog(operLog);
    }

    /**
     * 空日志：返回失败且不调用数据库写入。
     */
    @Test
    void shouldRejectNullOperLog() {
        R<Boolean> result = controller.add(null);

        assertEquals(R.FAIL, result.getCode());
        assertEquals("操作日志不能为空", result.getMsg());
        assertNull(result.getData());
        verifyNoInteractions(operLogService);
    }
}