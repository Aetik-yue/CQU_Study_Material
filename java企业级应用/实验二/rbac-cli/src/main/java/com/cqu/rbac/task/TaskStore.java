package com.cqu.rbac.task;

import com.cqu.rbac.common.enums.BizTaskStatus;
import com.cqu.rbac.domain.entity.BizTask;

import java.util.List;

/**
 * 业务任务存储抽象（策略模式）：同一套业务逻辑可切换 JDBC 表存储 / 文件存储。
 * <p>对应实验要求“可以文件持久化和 JDBC 持久化之间切换”。</p>
 */
public interface TaskStore {

    /** 新增任务，返回带主键的任务 */
    BizTask save(BizTask task);

    /** 全量更新任务 */
    void update(BizTask task);

    /** 按主键查询 */
    BizTask findById(Long id);

    /** 按任务编号查询 */
    BizTask findByTaskNo(String taskNo);

    /** 查询任务列表（id 倒序，最多 limit 条） */
    List<BizTask> list(Long requesterId, boolean all, int limit);

    /** 统计指定状态任务数 */
    long countByStatus(Long requesterId, boolean all, BizTaskStatus status);

    /** 统计进行中任务数（PENDING + RUNNING） */
    default long countActive(Long requesterId, boolean all) {
        return countByStatus(requesterId, all, BizTaskStatus.PENDING)
                + countByStatus(requesterId, all, BizTaskStatus.RUNNING);
    }

    /** 统计今日成功完成的任务数 */
    long countCompletedToday(Long requesterId, boolean all);

    /** 启动恢复：把上次异常退出遗留的 PENDING/RUNNING 任务标记为 CANCELLED，返回影响条数 */
    int markInterrupted();

    /** 存储模式：jdbc / file */
    String mode();
}
