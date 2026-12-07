package com.cqu.gradecloud.rbac.vo;

import java.time.LocalDateTime;

/**
 * 异步任务视图对象（GET /api/tasks 列表与 /{taskNo} 详情，M3）。
 *
 * <p>任务行由 M6（Excel 导入）写入，M3 先保证接口可用；
 * 数据权限：ADMIN 全部，其余角色仅本人发起的任务（Service 按 dataScope 判定）。</p>
 *
 * @author 20240395严浩睿
 */
public class TaskVO {

    /** 任务 id（Long 全局序列化为字符串） */
    private Long id;

    /** 任务编号（唯一，前端轮询凭据） */
    private String taskNo;

    /** 任务类型（如 SCORE_IMPORT） */
    private String taskType;

    /** 状态机：QUEUED / RUNNING / SUCCESS / FAILED / CANCELLED（协作式取消终态，M6 启用） */
    private String status;

    /** 完成百分比（0-100，task/TaskService#progress 口径；协作式取消时冻结在取消点） */
    private Integer progress;

    /** 总行数 */
    private Integer total;

    /** 成功条数 */
    private Integer successCount;

    /** 失败条数 */
    private Integer failedCount;

    /** 结果摘要（含失败明细前 5 条） */
    private String resultSummary;

    /** 发起人用户 id */
    private Long operatorId;

    /** 发起人姓名（Service 批量组装：sys_user.realName 兜底 username，M34 收尾清理） */
    private String operatorName;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /** 完成时间（终态才有值） */
    private LocalDateTime finishedAt;

    /**
     * 获取任务 id。
     *
     * @return 任务 id
     */
    public Long getId() {
        return id;
    }

    /**
     * 设置任务 id。
     *
     * @param id 任务 id
     */
    public void setId(Long id) {
        this.id = id;
    }

    /**
     * 获取任务编号。
     *
     * @return 任务编号
     */
    public String getTaskNo() {
        return taskNo;
    }

    /**
     * 设置任务编号。
     *
     * @param taskNo 任务编号
     */
    public void setTaskNo(String taskNo) {
        this.taskNo = taskNo;
    }

    /**
     * 获取任务类型。
     *
     * @return 任务类型
     */
    public String getTaskType() {
        return taskType;
    }

    /**
     * 设置任务类型。
     *
     * @param taskType 任务类型
     */
    public void setTaskType(String taskType) {
        this.taskType = taskType;
    }

    /**
     * 获取任务状态。
     *
     * @return QUEUED/RUNNING/SUCCESS/FAILED/CANCELLED
     */
    public String getStatus() {
        return status;
    }

    /**
     * 设置任务状态。
     *
     * @param status 任务状态
     */
    public void setStatus(String status) {
        this.status = status;
    }

    /**
     * 获取完成百分比。
     *
     * @return 完成百分比（0-100）
     */
    public Integer getProgress() {
        return progress;
    }

    /**
     * 设置已处理行数。
     *
     * @param progress 已处理行数
     */
    public void setProgress(Integer progress) {
        this.progress = progress;
    }

    /**
     * 获取总行数。
     *
     * @return 总行数
     */
    public Integer getTotal() {
        return total;
    }

    /**
     * 设置总行数。
     *
     * @param total 总行数
     */
    public void setTotal(Integer total) {
        this.total = total;
    }

    /**
     * 获取成功条数。
     *
     * @return 成功条数
     */
    public Integer getSuccessCount() {
        return successCount;
    }

    /**
     * 设置成功条数。
     *
     * @param successCount 成功条数
     */
    public void setSuccessCount(Integer successCount) {
        this.successCount = successCount;
    }

    /**
     * 获取失败条数。
     *
     * @return 失败条数
     */
    public Integer getFailedCount() {
        return failedCount;
    }

    /**
     * 设置失败条数。
     *
     * @param failedCount 失败条数
     */
    public void setFailedCount(Integer failedCount) {
        this.failedCount = failedCount;
    }

    /**
     * 获取结果摘要。
     *
     * @return 结果摘要
     */
    public String getResultSummary() {
        return resultSummary;
    }

    /**
     * 设置结果摘要。
     *
     * @param resultSummary 结果摘要
     */
    public void setResultSummary(String resultSummary) {
        this.resultSummary = resultSummary;
    }

    /**
     * 获取发起人用户 id。
     *
     * @return 用户 id
     */
    public Long getOperatorId() {
        return operatorId;
    }

    /**
     * 设置发起人用户 id。
     *
     * @param operatorId 用户 id
     */
    public void setOperatorId(Long operatorId) {
        this.operatorId = operatorId;
    }

    /**
     * 获取发起人姓名。
     *
     * @return 发起人姓名（realName 兜底 username）
     */
    public String getOperatorName() {
        return operatorName;
    }

    /**
     * 设置发起人姓名。
     *
     * @param operatorName 发起人姓名
     */
    public void setOperatorName(String operatorName) {
        this.operatorName = operatorName;
    }

    /**
     * 获取创建时间。
     *
     * @return 创建时间
     */
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    /**
     * 设置创建时间。
     *
     * @param createdAt 创建时间
     */
    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    /**
     * 获取完成时间。
     *
     * @return 完成时间
     */
    public LocalDateTime getFinishedAt() {
        return finishedAt;
    }

    /**
     * 设置完成时间。
     *
     * @param finishedAt 完成时间
     */
    public void setFinishedAt(LocalDateTime finishedAt) {
        this.finishedAt = finishedAt;
    }
}
