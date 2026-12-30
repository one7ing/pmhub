package com.laigeoffer.pmhub.project.async;

import com.laigeoffer.pmhub.base.core.async.AsyncTaskContext;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskEngine;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskExecutionResult;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskHandler;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskRecord;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskResultFileStore;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskStore;
import com.laigeoffer.pmhub.base.core.async.AsyncTaskSubmitRequest;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.context.SecurityContextHolder;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysUser;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.progress.ProgressReporter;
import com.laigeoffer.pmhub.base.security.utils.SecurityUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 公共异步任务内核测试：提交去重、唯一索引兜底、执行状态流转、失败处理与删除限制。
 */
@ExtendWith(MockitoExtension.class)
class AsyncTaskEngineTest {

    private static final String BIZ = "TASK_EXPORT_ALL";

    @Mock
    private AsyncTaskStore store;
    @Mock
    private AsyncTaskResultFileStore resultFileStore;
    @Mock
    private ProgressReporter progressReporter;
    @Mock
    private StringRedisTemplate redisTemplate;
    @Mock
    private ValueOperations<String, String> valueOperations;

    private AsyncTaskEngine engine;
    private final Executor directExecutor = Runnable::run;
    private AsyncTaskHandler handler;

    @BeforeEach
    void setUp() {
        handler = new AsyncTaskHandler() {
            @Override
            public String bizType() {
                return BIZ;
            }

            @Override
            public AsyncTaskExecutionResult execute(AsyncTaskContext context) {
                return AsyncTaskExecutionResult.exportSuccess("file-1", 5);
            }
        };
        engine = new AsyncTaskEngine("project", store, resultFileStore, directExecutor,
                List.of(handler), progressReporter, redisTemplate, 24);
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        lenient().when(valueOperations.setIfAbsent(anyString(), anyString(), anyLong(), any(TimeUnit.class))).thenReturn(true);
        lenient().when(store.markRunning(anyString(), any())).thenReturn(true);
    }

    @Test
    void shouldSubmitExecuteAndReleaseDedupKeyOnFinish() {
        AsyncTaskSubmitRequest request = request();

        AsyncTaskRecord record = engine.submit(request);

        assertFalse(record.getReused());
        assertEquals("PENDING", record.getStatus());
        verify(store).insert(any(AsyncTaskRecord.class));
        ArgumentCaptor<AsyncTaskRecord> captor = ArgumentCaptor.forClass(AsyncTaskRecord.class);
        verify(store).finish(eq(record.getId()), eq("SUCCESS"), eq(5), eq(5), eq(0),
                eq("file-1"), eq(null), eq(null), any(), any());
        verify(redisTemplate).delete(anyString());
        verify(progressReporter).setStage(record.getId(), "DONE");
    }

    @Test
    void shouldRejectDuplicateWhenRedisDedupKeyAlreadyExists() {
        when(valueOperations.setIfAbsent(anyString(), anyString(), anyLong(), any(TimeUnit.class))).thenReturn(false);

        ServiceException error = assertThrows(ServiceException.class, () -> engine.submit(request()));

        assertTrue(error.getMessage().contains("相同任务正在处理中"));
        verify(store, never()).findByDedupKey(anyString());
        verify(store, never()).insert(any());
    }

    @Test
    void shouldRejectDuplicateWhenDatabaseFindsRunningTaskAfterRedisAcquired() {
        AsyncTaskRecord running = new AsyncTaskRecord();
        running.setId("old-task");
        running.setUserId(1L);
        running.setStatus("RUNNING");
        running.setDeleted(0);
        when(store.findByDedupKey(anyString())).thenReturn(running);

        ServiceException error = assertThrows(ServiceException.class, () -> engine.submit(request()));

        assertTrue(error.getMessage().contains("相同任务正在处理中"));
        verify(redisTemplate).delete(anyString());
        verify(store, never()).insert(any());
    }

    @Test
    void shouldRejectDuplicateWhenUniqueIndexConflicts() {
        when(store.findByDedupKey(anyString())).thenReturn(null);
        doThrow(new DuplicateKeyException("duplicate")).when(store).insert(any());

        ServiceException error = assertThrows(ServiceException.class, () -> engine.submit(request()));

        assertTrue(error.getMessage().contains("相同任务正在处理中"));
        verify(redisTemplate).delete(anyString());
    }

    @Test
    void shouldDegradeToDatabaseWhenRedisUnavailable() {
        when(valueOperations.setIfAbsent(anyString(), anyString(), anyLong(), any(TimeUnit.class)))
                .thenThrow(new RuntimeException("redis down"));

        AsyncTaskRecord record = engine.submit(request());

        assertEquals("PENDING", record.getStatus());
        verify(store).findByDedupKey(anyString());
        verify(store).insert(any(AsyncTaskRecord.class));
    }

    @Test
    void shouldReleaseRedisDedupWhenInsertFails() {
        when(store.findByDedupKey(anyString())).thenReturn(null);
        doThrow(new RuntimeException("db down")).when(store).insert(any());

        assertThrows(ServiceException.class, () -> engine.submit(request()));

        verify(redisTemplate).delete(anyString());
    }

    @Test
    void shouldMarkFailedWhenHandlerThrows() {
        handler = new AsyncTaskHandler() {
            @Override
            public String bizType() {
                return BIZ;
            }

            @Override
            public AsyncTaskExecutionResult execute(AsyncTaskContext context) {
                throw new ServiceException("导出失败");
            }
        };
        engine = new AsyncTaskEngine("project", store, resultFileStore, directExecutor,
                List.of(handler), progressReporter, redisTemplate, 24);

        AsyncTaskRecord record = engine.submit(request());

        verify(store).finish(eq(record.getId()), eq("FAILED"), eq(0), eq(0), eq(0),
                eq(null), eq(null), eq("导出失败"), eq(null), any());
        verify(progressReporter).setStage(record.getId(), "FAILED");
    }

    @Test
    void shouldRejectDeletingRunningTask() {
        AsyncTaskRecord running = new AsyncTaskRecord();
        running.setId("t1");
        running.setUserId(1L);
        running.setStatus("RUNNING");
        when(store.findById("t1")).thenReturn(running);

        assertThrows(ServiceException.class, () -> engine.deleteTask("t1", 1L));
        verify(store, never()).logicalDelete(anyString(), anyLong(), any());
    }

    @Test
    void shouldDeleteTerminalTaskAndDestroyResult() {
        AsyncTaskRecord done = new AsyncTaskRecord();
        done.setId("t2");
        done.setUserId(1L);
        done.setStatus("SUCCESS");
        done.setResultFileId("file-1");
        when(store.findById("t2")).thenReturn(done);
        when(store.logicalDelete(eq("t2"), eq(1L), any())).thenReturn(true);

        assertTrue(engine.deleteTask("t2", 1L));

        verify(resultFileStore).delete("file-1");
        verify(store).markDestroyed(eq("t2"), any());
        verify(progressReporter).clear("t2");
    }

    @Test
    void shouldBuildStableDedupKeyIgnoringPageAndBlankValues() {
        String key1 = engine.buildDedupKey(1L, BIZ, Map.of("a", "1", "pageNum", 1));
        java.util.Map<String, Object> second = new java.util.HashMap<>();
        second.put("a", "1");
        second.put("pageSize", 20);
        second.put("blank", " ");
        second.put("nullValue", null);
        String key2 = engine.buildDedupKey(1L, BIZ, second);

        assertEquals(key1, key2);
        assertEquals(64, key1.length());
    }

    @Test
    void shouldIsolateSecurityAndMdcAcrossReusedPoolThreadAndCleanAfterFinish() throws Exception {
        ExecutorService pool = Executors.newSingleThreadExecutor(r -> new Thread(r, "pmhub-engine-test-pool"));
        List<String> observedUsers = new ArrayList<>();
        List<String> observedTraces = new ArrayList<>();
        List<String> observedThreads = new ArrayList<>();
        AtomicInteger calls = new AtomicInteger();
        CountDownLatch firstDone = new CountDownLatch(1);
        CountDownLatch secondDone = new CountDownLatch(1);
        try {
            AsyncTaskHandler contextAwareHandler = new AsyncTaskHandler() {
                @Override
                public String bizType() {
                    return BIZ;
                }

                @Override
                public AsyncTaskExecutionResult execute(AsyncTaskContext context) {
                    observedUsers.add(SecurityUtils.getUsername());
                    observedTraces.add(MDC.get("traceId"));
                    observedThreads.add(Thread.currentThread().getName());
                    if (calls.incrementAndGet() == 1) {
                        firstDone.countDown();
                    } else {
                        secondDone.countDown();
                    }
                    return AsyncTaskExecutionResult.exportSuccess("file-1", 2);
                }
            };
            AsyncTaskEngine pooledEngine = new AsyncTaskEngine("project", store, resultFileStore, pool,
                    List.of(contextAwareHandler), progressReporter, redisTemplate, 24);

            // 提交线程 1：写入用户 A 与链路 trace-A，任务应在线程池中看到 A 的信息
            login(1L, "userA");
            MDC.put("traceId", "trace-A");
            AsyncTaskSubmitRequest requestA = request();
            requestA.setUserId(1L);
            requestA.setUsername("userA");
            pooledEngine.submit(requestA);
            assertTrue(firstDone.await(5, TimeUnit.SECONDS));

            // 等待单线程池真正执行完本轮任务（含 finally 清理），确保复用同一个池线程
            pool.submit(() -> { }).get(5, TimeUnit.SECONDS);

            // 提交线程 2：切换为用户 B 与 trace-B，验证不会沿用上一个任务的上下文
            login(2L, "userB");
            MDC.put("traceId", "trace-B");
            AsyncTaskSubmitRequest requestB = request();
            requestB.setUserId(2L);
            requestB.setUsername("userB");
            pooledEngine.submit(requestB);
            assertTrue(secondDone.await(5, TimeUnit.SECONDS));
            pool.submit(() -> { }).get(5, TimeUnit.SECONDS);

            assertEquals(List.of("userA", "userB"), observedUsers);
            assertEquals(List.of("trace-A", "trace-B"), observedTraces);
            assertEquals(observedThreads.get(0), observedThreads.get(1));
            assertEquals("pmhub-engine-test-pool", observedThreads.get(0));

            // 池线程任务结束后必须清理登录态与 MDC，不能残留给下一次任务
            String[] leftovers = pool.submit(() -> {
                LoginUser loginUser = SecurityContextHolder.get(SecurityConstants.LOGIN_USER, LoginUser.class);
                return new String[]{loginUser == null ? null : loginUser.getUsername(), MDC.get("traceId")};
            }).get(5, TimeUnit.SECONDS);
            assertNull(leftovers[0]);
            assertNull(leftovers[1]);
        } finally {
            pool.shutdownNow();
            SecurityContextHolder.remove();
            MDC.clear();
        }
    }

    private void login(Long userId, String username) {
        SysUser user = new SysUser();
        user.setUserId(userId);
        user.setUserName(username);
        LoginUser loginUser = new LoginUser();
        loginUser.setUserId(userId);
        loginUser.setUsername(username);
        loginUser.setUser(user);
        SecurityContextHolder.set(SecurityConstants.LOGIN_USER, loginUser);
    }

    private AsyncTaskSubmitRequest request() {
        AsyncTaskSubmitRequest request = new AsyncTaskSubmitRequest();
        request.setUserId(1L);
        request.setUsername("admin");
        request.setBizType(BIZ);
        request.setTaskName("全部任务导出");
        request.setParams(Map.of("scope", "all"));
        return request;
    }
}