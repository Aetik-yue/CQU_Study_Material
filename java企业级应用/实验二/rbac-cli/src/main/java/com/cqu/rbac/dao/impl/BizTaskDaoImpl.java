package com.cqu.rbac.dao.impl;

import com.cqu.rbac.common.enums.BizTaskStatus;
import com.cqu.rbac.dao.BizTaskDao;
import com.cqu.rbac.domain.entity.BizTask;
import com.cqu.rbac.jdbc.JdbcTemplate;
import com.cqu.rbac.jdbc.RowMapper;

import java.util.ArrayList;
import java.util.List;

/**
 * 业务任务 DAO 实现（JDBC 存储）。
 */
public class BizTaskDaoImpl extends AbstractJdbcDao<BizTask, Long> implements BizTaskDao {

    public BizTaskDaoImpl(JdbcTemplate jdbcTemplate) {
        super(jdbcTemplate);
    }

    @Override
    protected String getTableName() {
        return "sys_biz_task";
    }

    @Override
    protected RowMapper<BizTask> getRowMapper() {
        return BizTaskDaoImpl::mapTask;
    }

    @Override
    protected String getInsertSql() {
        return "INSERT INTO sys_biz_task (task_no, task_name, task_type, period, detail_rows, "
                + "requester_id, requester_name, status, progress, result_path, result_summary, "
                + "error_message, started_at, finished_at, duration_ms) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
    }

    @Override
    protected String getUpdateSql() {
        return "UPDATE sys_biz_task SET task_no = ?, task_name = ?, task_type = ?, period = ?, "
                + "detail_rows = ?, requester_id = ?, requester_name = ?, status = ?, progress = ?, "
                + "result_path = ?, result_summary = ?, error_message = ?, started_at = ?, "
                + "finished_at = ?, duration_ms = ? WHERE id = ?";
    }

    @Override
    protected Object[] getInsertParams(BizTask t) {
        return new Object[]{
                t.getTaskNo(), t.getTaskName(), t.getTaskType(), t.getPeriod(),
                t.getDetailRows() == null ? 200 : t.getDetailRows(),
                t.getRequesterId(), t.getRequesterName(),
                (t.getStatus() == null ? BizTaskStatus.PENDING : t.getStatus()).name(),
                t.getProgress() == null ? 0 : t.getProgress(),
                t.getResultPath(), t.getResultSummary(), t.getErrorMessage(),
                t.getStartedAt(), t.getFinishedAt(), t.getDurationMs()
        };
    }

    @Override
    protected Object[] getUpdateParams(BizTask t) {
        Object[] insert = getInsertParams(t);
        Object[] params = new Object[insert.length + 1];
        System.arraycopy(insert, 0, params, 0, insert.length);
        params[insert.length] = t.getId();
        return params;
    }

    @Override
    protected void assignGeneratedId(BizTask entity, Number id) {
        entity.setId(id == null ? null : id.longValue());
    }

    /** 结果集行 → BizTask */
    static BizTask mapTask(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        BizTask task = new BizTask();
        task.setId(rs.getLong("id"));
        task.setTaskNo(rs.getString("task_no"));
        task.setTaskName(rs.getString("task_name"));
        task.setTaskType(rs.getString("task_type"));
        task.setPeriod(rs.getString("period"));
        task.setDetailRows(rs.getInt("detail_rows"));
        task.setRequesterId(rs.getLong("requester_id"));
        task.setRequesterName(rs.getString("requester_name"));
        task.setStatus(BizTaskStatus.of(rs.getString("status")));
        task.setProgress(rs.getInt("progress"));
        task.setResultPath(rs.getString("result_path"));
        task.setResultSummary(rs.getString("result_summary"));
        task.setErrorMessage(rs.getString("error_message"));
        task.setStartedAt(UserDaoImpl.toLocalDateTime(rs.getTimestamp("started_at")));
        task.setFinishedAt(UserDaoImpl.toLocalDateTime(rs.getTimestamp("finished_at")));
        long duration = rs.getLong("duration_ms");
        task.setDurationMs(rs.wasNull() ? null : duration);
        task.setCreateTime(UserDaoImpl.toLocalDateTime(rs.getTimestamp("create_time")));
        task.setUpdateTime(UserDaoImpl.toLocalDateTime(rs.getTimestamp("update_time")));
        return task;
    }

    @Override
    public BizTask findByTaskNo(String taskNo) {
        return jdbcTemplate.queryForObjectOrNull(
                "SELECT * FROM sys_biz_task WHERE task_no = ?", getRowMapper(), taskNo);
    }

    @Override
    public List<BizTask> findPage(Long requesterId, boolean all, int offset, int limit) {
        if (all) {
            return jdbcTemplate.query(
                    "SELECT * FROM sys_biz_task ORDER BY id DESC LIMIT ? OFFSET ?",
                    getRowMapper(), limit, offset);
        }
        return jdbcTemplate.query(
                "SELECT * FROM sys_biz_task WHERE requester_id = ? ORDER BY id DESC LIMIT ? OFFSET ?",
                getRowMapper(), requesterId, limit, offset);
    }

    @Override
    public long countByStatus(Long requesterId, boolean all, BizTaskStatus status) {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM sys_biz_task WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (!all) {
            sql.append(" AND requester_id = ?");
            args.add(requesterId);
        }
        if (status != null) {
            sql.append(" AND status = ?");
            args.add(status.name());
        }
        return jdbcTemplate.count(sql.toString(), args.toArray());
    }

    @Override
    public long countCompletedToday(Long requesterId, boolean all) {
        StringBuilder sql = new StringBuilder(
                "SELECT COUNT(*) FROM sys_biz_task WHERE status = 'SUCCESS' AND finished_at >= CURDATE()");
        List<Object> args = new ArrayList<>();
        if (!all) {
            sql.append(" AND requester_id = ?");
            args.add(requesterId);
        }
        return jdbcTemplate.count(sql.toString(), args.toArray());
    }

    @Override
    public int markInterrupted() {
        return jdbcTemplate.update(
                "UPDATE sys_biz_task SET status = 'CANCELLED', error_message = '程序重启，任务中断', "
                        + "finished_at = NOW() WHERE status IN ('PENDING', 'RUNNING')");
    }
}
