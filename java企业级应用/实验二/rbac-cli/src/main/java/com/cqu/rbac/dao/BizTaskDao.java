package com.cqu.rbac.dao;

import com.cqu.rbac.common.enums.BizTaskStatus;
import com.cqu.rbac.domain.entity.BizTask;

import java.util.List;

/**
 * 业务任务 DAO：单表 CRUD + 按提交人/状态查询（数据权限过滤在 Service 层完成）。
 */
public interface BizTaskDao extends BaseDao<BizTask, Long> {

    /** 按任务编号查询（业务唯一键） */
    BizTask findByTaskNo(String taskNo);

    /**
     * 分页查询任务（按 id 倒序）。
     *
     * @param requesterId 提交人 id；all=true 时忽略
     * @param all         是否查询全部用户的任务
     */
    List<BizTask> findPage(Long requesterId, boolean all, int offset, int limit);

    /** 统计指定状态任务数（all=true 时忽略 requesterId） */
    long countByStatus(Long requesterId, boolean all, BizTaskStatus status);

    /** 统计今日成功完成的任务数 */
    long countCompletedToday(Long requesterId, boolean all);

    /** 启动恢复：把上次异常退出遗留的 PENDING/RUNNING 任务标记为 CANCELLED，返回影响行数 */
    int markInterrupted();
}
