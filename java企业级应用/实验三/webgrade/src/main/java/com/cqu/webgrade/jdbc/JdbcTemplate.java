package com.cqu.webgrade.jdbc;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 自研轻量 JdbcTemplate（由实验二迁移，工程可观测增强）。
 * <p>
 * 封装 JDBC 样板代码（连接/语句/参数/结果集的获取与释放），
 * 所有执行方法内置计时埋点：超过慢 SQL 阈值即告警并记入 {@link SlowSqlRecorder}。
 * 另提供基于单连接的简易事务 {@link #tx(Consumer)}。
 */
public class JdbcTemplate {

    private static final Logger log = LoggerFactory.getLogger(JdbcTemplate.class);

    private final DataSource dataSource;
    private final SlowSqlRecorder slowRecorder;
    private final long slowMs;

    public JdbcTemplate(DataSource dataSource, SlowSqlRecorder slowRecorder, long slowMs) {
        this.dataSource = dataSource;
        this.slowRecorder = slowRecorder;
        this.slowMs = slowMs;
    }

    /** 查询列表 */
    public <T> List<T> query(String sql, RowMapper<T> mapper, Object... args) {
        return execute(sql, args, (ps, out) -> {
            try (ResultSet rs = ps.executeQuery()) {
                List<T> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(mapper.mapRow(rs));
                }
                out.result = list;
            }
        });
    }

    /** 查询单行（无结果返回 null） */
    public <T> T queryOne(String sql, RowMapper<T> mapper, Object... args) {
        List<T> list = query(sql, mapper, args);
        return list.isEmpty() ? null : list.get(0);
    }

    /** 查询整数标量（无结果返回 null，如 COUNT） */
    public Long queryLong(String sql, Object... args) {
        return queryOne(sql, rs -> rs.getLong(1), args);
    }

    /** 插入并返回自增主键 */
    public long insert(String sql, Object... args) {
        Long key = execute(sql, args, (ps, out) -> {
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                out.result = keys.next() ? keys.getLong(1) : -1L;
            }
        }, Statement.RETURN_GENERATED_KEYS);
        return key == null ? -1L : key;
    }

    /** 更新（insert/update/delete），返回受影响行数 */
    public int update(String sql, Object... args) {
        Integer n = execute(sql, args, (ps, out) -> out.result = ps.executeUpdate());
        return n == null ? 0 : n;
    }

    /**
     * 简易事务：同一连接内执行多步操作，异常自动回滚。
     *
     * @param work 事务体，参数为绑定该连接的临时 JdbcTemplate
     */
    public void tx(Consumer<JdbcTemplate> work) {
        try (Connection conn = dataSource.getConnection()) {
            boolean old = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                work.accept(new JdbcTemplate(new SingleConnDataSource(conn), slowRecorder, slowMs));
                conn.commit();
            } catch (Exception e) {
                conn.rollback();
                throw new RuntimeException("事务执行失败已回滚: " + e.getMessage(), e);
            } finally {
                conn.setAutoCommit(old);
            }
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException(e.getMessage(), e);
        }
    }

    // ===== 内部：统一执行模板（计时 + 异常转换 + 慢SQL记录） =====

    private interface SqlAction {
        void run(PreparedStatement ps, Out out) throws Exception;
    }

    private static final class Out {
        Object result;
    }

    @SuppressWarnings("unchecked")
    private <R> R execute(String sql, Object[] args, SqlAction action) {
        return (R) execute(sql, args, action, Statement.NO_GENERATED_KEYS);
    }

    private <R> R execute(String sql, Object[] args, SqlAction action, int keyMode) {
        long start = System.currentTimeMillis();
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, keyMode)) {
            bind(ps, args);
            Out out = new Out();
            action.run(ps, out);
            long cost = System.currentTimeMillis() - start;
            if (cost > slowMs) {
                log.warn("SLOW SQL {}ms: {}", cost, sql);
                slowRecorder.record(cost, sql, args == null ? 0 : args.length);
            }
            return (R) out.result;
        } catch (Exception e) {
            log.error("SQL 执行失败: {} | args={}", sql, java.util.Arrays.toString(args), e);
            throw new RuntimeException("数据库操作失败: " + e.getMessage(), e);
        }
    }

    /** 绑定参数（null 一律按 VARCHAR 写入，业务数值以字符串形式可被 MySQL 隐式转换） */
    private void bind(PreparedStatement ps, Object... args) throws Exception {
        if (args == null) {
            return;
        }
        for (int i = 0; i < args.length; i++) {
            ps.setObject(i + 1, args[i]);
        }
    }

    /** 事务内使用的单连接数据源适配器（返回忽略 close 的连接代理，防止内层关闭共享连接） */
    private record SingleConnDataSource(Connection conn) implements DataSource {
        @Override public Connection getConnection() { return noClose(conn); }
        @Override public Connection getConnection(String u, String p) { return noClose(conn); }
        @Override public <T> T unwrap(Class<T> iface) { return null; }
        @Override public boolean isWrapperFor(Class<?> iface) { return false; }
        @Override public java.io.PrintWriter getLogWriter() { return null; }
        @Override public void setLogWriter(java.io.PrintWriter out) {}
        @Override public void setLoginTimeout(int s) {}
        @Override public int getLoginTimeout() { return 0; }
        @Override public java.util.logging.Logger getParentLogger() { return null; }

        /** 连接代理：close() 置空，其余方法透传 */
        private static Connection noClose(Connection real) {
            return (Connection) java.lang.reflect.Proxy.newProxyInstance(
                    Connection.class.getClassLoader(),
                    new Class<?>[]{Connection.class},
                    (proxy, method, args) -> {
                        if ("close".equals(method.getName())) {
                            return null;
                        }
                        try {
                            return method.invoke(real, args);
                        } catch (java.lang.reflect.InvocationTargetException e) {
                            throw e.getCause();
                        }
                    });
        }
    }
}
