package com.cqu.webgrade.dao;

import com.cqu.webgrade.domain.entity.AuditLog;
import com.cqu.webgrade.jdbc.JdbcTemplate;

import java.sql.ResultSet;
import java.util.List;

/**
 * 审计日志 DAO（sys_audit_log）：只增不改。
 */
public class AuditLogDao {

    private final JdbcTemplate jdbc;

    public AuditLogDao(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static AuditLog map(ResultSet rs) throws Exception {
        AuditLog a = new AuditLog();
        a.setId(rs.getLong("id"));
        a.setUserId(rs.getObject("user_id") == null ? null : rs.getLong("user_id"));
        a.setUsername(rs.getString("username"));
        a.setModule(rs.getString("module"));
        a.setOperation(rs.getString("operation"));
        a.setTargetObject(rs.getString("target_object"));
        a.setDetail(rs.getString("detail"));
        a.setResult(rs.getString("result"));
        a.setDurationMs(rs.getLong("duration_ms"));
        a.setErrorMessage(rs.getString("error_message"));
        a.setClient(rs.getString("client"));
        a.setCreateTime(rs.getTimestamp("create_time").toLocalDateTime());
        return a;
    }

    public long insert(AuditLog a) {
        return jdbc.insert("""
                INSERT INTO sys_audit_log(user_id,username,module,operation,target_object,detail,result,duration_ms,error_message,client)
                VALUES(?,?,?,?,?,?,?,?,?,?)
                """, a.getUserId(), a.getUsername(), a.getModule(), a.getOperation(), a.getTargetObject(),
                a.getDetail(), a.getResult() == null ? "SUCCESS" : a.getResult(),
                a.getDurationMs() == null ? 0L : a.getDurationMs(), a.getErrorMessage(),
                a.getClient() == null ? "WEB" : a.getClient());
    }

    /** 分页 + 多条件筛选（默认隐藏前端轮询产生的访问记录，评审：apiUnread 心跳刷屏） */
    public List<AuditLog> page(String username, String module, String result, boolean hidePolling, int offset, int size) {
        return jdbc.query("SELECT id,user_id,username,module,operation,target_object,detail,result,"
                + "duration_ms,error_message,client,create_time "
                + buildWhere(username, module, result, hidePolling) + " ORDER BY id DESC LIMIT ? OFFSET ?",
                AuditLogDao::map, buildArgs(username, module, result, size, offset));
    }

    /** 兼容旧签名：系统动态等处默认隐藏轮询记录 */
    public List<AuditLog> page(String username, String module, String result, int offset, int size) {
        return page(username, module, result, true, offset, size);
    }

    public long count(String username, String module, String result, boolean hidePolling) {
        return jdbc.queryLong("SELECT COUNT(*) " + buildWhere(username, module, result, hidePolling),
                buildArgs(username, module, result, null, null));
    }

    private String buildWhere(String username, String module, String result, boolean hidePolling) {
        StringBuilder sb = new StringBuilder("FROM sys_audit_log WHERE 1=1");
        if (notBlank(username)) sb.append(" AND username LIKE ?");
        if (notBlank(module)) sb.append(" AND module=?");
        if (notBlank(result)) sb.append(" AND result=?");
        if (hidePolling) sb.append(" AND NOT (module='访问' AND target_object LIKE '%act=apiUnread%')");
        return sb.toString();
    }

    private Object[] buildArgs(String username, String module, String result, Integer size, Integer offset) {
        java.util.List<Object> args = new java.util.ArrayList<>();
        if (notBlank(username)) args.add("%" + username.trim() + "%");
        if (notBlank(module)) args.add(module.trim());
        if (notBlank(result)) args.add(result.trim());
        if (size != null) args.add(size);
        if (offset != null) args.add(offset);
        return args.toArray();
    }

    private boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
