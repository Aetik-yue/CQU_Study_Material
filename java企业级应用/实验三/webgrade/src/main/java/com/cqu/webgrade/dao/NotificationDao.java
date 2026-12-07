package com.cqu.webgrade.dao;

import com.cqu.webgrade.jdbc.JdbcTemplate;

import java.sql.ResultSet;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 站内通知 DAO（sys_notification）。
 */
public class NotificationDao {

    private final JdbcTemplate jdbc;

    public NotificationDao(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 通知行（轻量 record，避免单建实体文件） */
    public record Notification(long id, long userId, String title, String content,
                               String notifyType, String bizType, Long bizId,
                               boolean read, LocalDateTime createTime) {}

    private static Notification map(ResultSet rs) throws Exception {
        return new Notification(rs.getLong("id"), rs.getLong("user_id"), rs.getString("title"),
                rs.getString("content"), rs.getString("notify_type"), rs.getString("biz_type"),
                rs.getObject("biz_id") == null ? null : rs.getLong("biz_id"),
                rs.getInt("is_read") == 1, rs.getTimestamp("create_time").toLocalDateTime());
    }

    /** 单条插入 */
    public long insert(long userId, String title, String content, String notifyType, String bizType, Long bizId) {
        return jdbc.insert("""
                INSERT INTO sys_notification(user_id,title,content,notify_type,biz_type,biz_id)
                VALUES(?,?,?,?,?,?)
                """, userId, title, content, notifyType, bizType, bizId);
    }

    /** 批量插入（成绩发布给全班发通知） */
    public void batchInsert(List<Object[]> rows) {
        jdbc.tx(tmp -> {
            for (Object[] r : rows) {
                tmp.insert("INSERT INTO sys_notification(user_id,title,content,notify_type,biz_type,biz_id) VALUES(?,?,?,?,?,?)", r);
            }
        });
    }

    /** 某用户通知分页（新的在前） */
    public List<Notification> pageByUser(long userId, int offset, int size) {
        return jdbc.query("SELECT * FROM sys_notification WHERE user_id=? ORDER BY id DESC LIMIT ? OFFSET ?",
                NotificationDao::map, userId, size, offset);
    }

    public long countByUser(long userId) {
        return jdbc.queryLong("SELECT COUNT(*) FROM sys_notification WHERE user_id=?", userId);
    }

    /** 未读数（顶栏红点） */
    public long countUnread(long userId) {
        return jdbc.queryLong("SELECT COUNT(*) FROM sys_notification WHERE user_id=? AND is_read=0", userId);
    }

    /** 标记已读（仅限本人） */
    public int markRead(long id, long userId) {
        return jdbc.update("UPDATE sys_notification SET is_read=1 WHERE id=? AND user_id=?", id, userId);
    }

    /** 全部标记已读 */
    public int markAllRead(long userId) {
        return jdbc.update("UPDATE sys_notification SET is_read=1 WHERE user_id=?", userId);
    }

    /** 防重发：某用户对某业务对象在近 7 天内是否已有同类型通知 */
    public boolean existsRecent(long userId, String bizType, long bizId) {
        Long n = jdbc.queryLong("""
                SELECT COUNT(*) FROM sys_notification
                WHERE user_id=? AND biz_type=? AND biz_id=? AND create_time > DATE_SUB(NOW(), INTERVAL 7 DAY)
                """, userId, bizType, bizId);
        return n != null && n > 0;
    }
}
