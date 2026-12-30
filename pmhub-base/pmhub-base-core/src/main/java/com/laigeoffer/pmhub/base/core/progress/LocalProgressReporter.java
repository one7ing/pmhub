package com.laigeoffer.pmhub.base.core.progress;

import java.util.BitSet;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 本地内存进度实现：无 Redis 的开发/单元测试环境降级使用，多实例之间不一致。
 *
 * @author pmhub
 */
public class LocalProgressReporter implements ProgressReporter {

    private final Map<String, State> states = new ConcurrentHashMap<>();

    @Override
    public void init(String taskId, long totalUnits) {
        State state = new State();
        state.total = Math.max(totalUnits, 0);
        state.stage = ProgressStage.QUEUED;
        states.put(taskId, state);
    }

    @Override
    public void setTotal(String taskId, long totalUnits) {
        State state = states.computeIfAbsent(taskId, key -> new State());
        synchronized (state) {
            state.total = Math.max(totalUnits, 0);
        }
    }

    @Override
    public void mark(String taskId, long index) {
        if (index < 0) {
            return;
        }
        State state = states.computeIfAbsent(taskId, key -> new State());
        synchronized (state) {
            state.bits.set((int) Math.min(index, Integer.MAX_VALUE - 1));
        }
    }

    @Override
    public void markRange(String taskId, long start, long count) {
        for (long i = 0; i < count; i++) {
            mark(taskId, start + i);
        }
    }

    @Override
    public void setStage(String taskId, String stage) {
        State state = states.computeIfAbsent(taskId, key -> new State());
        synchronized (state) {
            state.stage = stage;
        }
    }

    @Override
    public ProgressSnapshot snapshot(String taskId) {
        State state = states.get(taskId);
        if (state == null) {
            return new ProgressSnapshot(0, 0, 0, ProgressStage.QUEUED, ProgressStage.stageName(ProgressStage.QUEUED));
        }
        long processed;
        long total;
        String stage;
        synchronized (state) {
            processed = state.bits.cardinality();
            total = state.total;
            stage = state.stage;
        }
        return buildSnapshot(processed, total, stage);
    }

    @Override
    public void clear(String taskId) {
        states.remove(taskId);
    }

    static ProgressSnapshot buildSnapshot(long processed, long total, String stage) {
        int percent;
        if (ProgressStage.DONE.equals(stage)) {
            percent = 100;
        } else if (total > 0) {
            percent = (int) Math.min(100, processed * 100 / total);
        } else {
            percent = 0;
        }
        if (stage == null || stage.isEmpty()) {
            stage = ProgressStage.QUEUED;
        }
        return new ProgressSnapshot(processed, total, percent, stage, ProgressStage.stageName(stage));
    }

    private static final class State {
        private final BitSet bits = new BitSet();
        private long total;
        private String stage = ProgressStage.QUEUED;
    }
}