package com.cqu.webgrade.jdbc;

import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * 慢 SQL 记录器（工程可观测特色：环形缓冲）。
 * <p>
 * JdbcTemplate 每次执行计时，超过阈值（默认 100ms）的 SQL 记入定容队列，
 * 队列满后淘汰最旧记录；监控页（/admin/metrics）读取展示。
 * 线程安全：synchronized 保护入队/快照。
 */
public class SlowSqlRecorder {

    /** 一条慢 SQL 记录 */
    public record Entry(LocalDateTime time, long costMs, String sql, int paramCount) {}

    private final Deque<Entry> buffer;
    private final int capacity;

    public SlowSqlRecorder(int capacity) {
        this.capacity = capacity;
        this.buffer = new ArrayDeque<>(capacity);
    }

    /** 记录一条慢 SQL（超出容量自动淘汰最旧） */
    public synchronized void record(long costMs, String sql, int paramCount) {
        if (buffer.size() >= capacity) {
            buffer.pollFirst();
        }
        String trimmed = sql.length() > 200 ? sql.substring(0, 200) + "..." : sql;
        buffer.addLast(new Entry(LocalDateTime.now(), costMs, trimmed.replaceAll("\\s+", " "), paramCount));
    }

    /** 取最近记录快照（新的在前） */
    public synchronized List<Entry> snapshot() {
        List<Entry> list = new ArrayList<>(buffer);
        java.util.Collections.reverse(list);
        return list;
    }

    /** 当前缓冲条数 */
    public synchronized int size() {
        return buffer.size();
    }
}
