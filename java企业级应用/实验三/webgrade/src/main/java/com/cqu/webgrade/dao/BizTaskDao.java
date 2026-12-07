package com.cqu.webgrade.dao;

import com.cqu.webgrade.domain.entity.BizTask;
import com.cqu.webgrade.jdbc.JdbcTemplate;

import java.sql.ResultSet;
import java.sql.Timestamp;
import java.util.List;

/**
 * 异步任务 DAO（biz_task）。
 */
public class BizTaskDao {

    private final JdbcTemplate jdbc;

    public BizTaskDao(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static BizTask map(ResultSet rs) throws Exception {
        BizTask t = new BizTask();
        t.setId(rs.getLong("id"));
        t.setTaskType(rs.getString("task_type"));
        t.setTaskName(rs.getString("task_name"));
        t.setStatus(rs.getString("status"));
        t.setProgress(rs.getInt("progress"));
        t.setTotalRows(rs.getInt("total_rows"));
        t.setOkRows(rs.getInt("ok_rows"));
        t.setFailRows(rs.getInt("fail_rows"));
        t.setResultMsg(rs.getString("result_msg"));
        t.setCreator(rs.getString("creator"));
        t.setCreateTime(rs.getTimestamp("create_time").toLocalDateTime());
        Timestamp f = rs.getTimestamp("finish_time");
        t.setFinishTime(f == null ? null : f.toLocalDateTime());
        return t;
    }

    public long insert(BizTask t) {
        return jdbc.insert("""
                INSERT INTO biz_task(task_type,task_name,status,total_rows,creator)
                VALUES(?,?,?,?,?)
                """, t.getTaskType(), t.getTaskName(),
                t.getStatus() == null ? BizTask.STATUS_PENDING : t.getStatus(),
                t.getTotalRows() == null ? 0 : t.getTotalRows(), t.getCreator());
    }

    /** 任务启动 */
    public void markRunning(long id) {
        jdbc.update("UPDATE biz_task SET status='RUNNING' WHERE id=?", id);
    }

    /** 进度心跳（每 N 行一次） */
    public void progress(long id, int progress, int okRows, int failRows) {
        jdbc.update("UPDATE biz_task SET progress=?, ok_rows=?, fail_rows=? WHERE id=?",
                progress, okRows, failRows, id);
    }

    /** 任务终态 */
    public void finish(long id, String status, String resultMsg) {
        jdbc.update("UPDATE biz_task SET status=?, result_msg=?, progress=100, finish_time=NOW() WHERE id=?",
                status, resultMsg, id);
    }

    public BizTask findById(long id) {
        return jdbc.queryOne("SELECT * FROM biz_task WHERE id=?", BizTaskDao::map, id);
    }

    /** 全部任务（管理页） */
    public List<BizTask> findAll(int limit) {
        return jdbc.query("SELECT * FROM biz_task ORDER BY id DESC LIMIT ?", BizTaskDao::map, limit);
    }

    /** 某用户发起的任务 */
    public List<BizTask> findByCreator(String creator, int limit) {
        return jdbc.query("SELECT * FROM biz_task WHERE creator=? ORDER BY id DESC LIMIT ?",
                BizTaskDao::map, creator, limit);
    }
}
