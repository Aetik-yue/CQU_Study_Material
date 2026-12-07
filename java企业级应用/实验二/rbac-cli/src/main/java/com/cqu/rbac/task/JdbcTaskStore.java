package com.cqu.rbac.task;

import com.cqu.rbac.common.enums.BizTaskStatus;
import com.cqu.rbac.dao.BizTaskDao;
import com.cqu.rbac.domain.entity.BizTask;

import java.util.List;

/**
 * JDBC 任务存储：委托 {@link BizTaskDao} 写入 sys_biz_task 表。
 */
public class JdbcTaskStore implements TaskStore {

    private final BizTaskDao taskDao;

    public JdbcTaskStore(BizTaskDao taskDao) {
        this.taskDao = taskDao;
    }

    @Override
    public BizTask save(BizTask task) {
        taskDao.insert(task);
        return task;
    }

    @Override
    public void update(BizTask task) {
        taskDao.update(task);
    }

    @Override
    public BizTask findById(Long id) {
        return taskDao.findById(id);
    }

    @Override
    public BizTask findByTaskNo(String taskNo) {
        return taskDao.findByTaskNo(taskNo);
    }

    @Override
    public List<BizTask> list(Long requesterId, boolean all, int limit) {
        return taskDao.findPage(requesterId, all, 0, limit);
    }

    @Override
    public long countByStatus(Long requesterId, boolean all, BizTaskStatus status) {
        return taskDao.countByStatus(requesterId, all, status);
    }

    @Override
    public long countCompletedToday(Long requesterId, boolean all) {
        return taskDao.countCompletedToday(requesterId, all);
    }

    @Override
    public int markInterrupted() {
        return taskDao.markInterrupted();
    }

    @Override
    public String mode() {
        return "jdbc";
    }
}
