package com.cqu.rbac.domain.entity;

import com.cqu.rbac.common.enums.BizTaskStatus;

import java.time.LocalDateTime;

/**
 * 业务任务实体（对应表 sys_biz_task）。
 * <p>虚拟业务系统：报表生成等长时任务由线程池异步执行，任务记录承担"进度 + 结果"的查询载体。</p>
 */
public class BizTask extends BaseEntity {

    /** 任务编号（业务唯一键，如 RPT20261027153000001） */
    private String taskNo;
    /** 任务名称 */
    private String taskName;
    /** 任务类型：MONTHLY / QUARTERLY / YEARLY */
    private String taskType;
    /** 报表期间，如 2026-10 */
    private String period;
    /** 明细行数（模拟数据量） */
    private Integer detailRows = 200;
    /** 提交人 id */
    private Long requesterId;
    /** 提交人用户名 */
    private String requesterName;
    /** 任务状态 */
    private BizTaskStatus status = BizTaskStatus.PENDING;
    /** 进度 0-100 */
    private Integer progress = 0;
    /** 结果文件路径 */
    private String resultPath;
    /** 结果摘要 */
    private String resultSummary;
    /** 失败原因 */
    private String errorMessage;
    /** 开始执行时间 */
    private LocalDateTime startedAt;
    /** 完成时间 */
    private LocalDateTime finishedAt;
    /** 耗时（毫秒） */
    private Long durationMs;

    public BizTask() {
    }

    /** 是否已进入终态 */
    public boolean isTerminal() {
        return status != null && status.isTerminal();
    }

    /** 任务类型展示文案 */
    public String getTypeText() {
        if (taskType == null) {
            return "-";
        }
        switch (taskType) {
            case "MONTHLY":
                return "月度";
            case "QUARTERLY":
                return "季度";
            case "YEARLY":
                return "年度";
            default:
                return taskType;
        }
    }

    /** 状态展示文案 */
    public String getStatusText() {
        return status == null ? "-" : status.getDescription();
    }

    /** 深拷贝（文件存储返回副本，避免 UI 与工作线程共享可变对象） */
    public BizTask copy() {
        BizTask copy = new BizTask();
        copy.id = id;
        copy.createTime = createTime;
        copy.updateTime = updateTime;
        copy.taskNo = taskNo;
        copy.taskName = taskName;
        copy.taskType = taskType;
        copy.period = period;
        copy.detailRows = detailRows;
        copy.requesterId = requesterId;
        copy.requesterName = requesterName;
        copy.status = status;
        copy.progress = progress;
        copy.resultPath = resultPath;
        copy.resultSummary = resultSummary;
        copy.errorMessage = errorMessage;
        copy.startedAt = startedAt;
        copy.finishedAt = finishedAt;
        copy.durationMs = durationMs;
        return copy;
    }

    // ---------------- getter / setter ----------------

    public String getTaskNo() {
        return taskNo;
    }

    public void setTaskNo(String taskNo) {
        this.taskNo = taskNo;
    }

    public String getTaskName() {
        return taskName;
    }

    public void setTaskName(String taskName) {
        this.taskName = taskName;
    }

    public String getTaskType() {
        return taskType;
    }

    public void setTaskType(String taskType) {
        this.taskType = taskType;
    }

    public String getPeriod() {
        return period;
    }

    public void setPeriod(String period) {
        this.period = period;
    }

    public Integer getDetailRows() {
        return detailRows;
    }

    public void setDetailRows(Integer detailRows) {
        this.detailRows = detailRows;
    }

    public Long getRequesterId() {
        return requesterId;
    }

    public void setRequesterId(Long requesterId) {
        this.requesterId = requesterId;
    }

    public String getRequesterName() {
        return requesterName;
    }

    public void setRequesterName(String requesterName) {
        this.requesterName = requesterName;
    }

    public BizTaskStatus getStatus() {
        return status;
    }

    public void setStatus(BizTaskStatus status) {
        this.status = status == null ? BizTaskStatus.PENDING : status;
    }

    public Integer getProgress() {
        return progress;
    }

    public void setProgress(Integer progress) {
        this.progress = progress;
    }

    public String getResultPath() {
        return resultPath;
    }

    public void setResultPath(String resultPath) {
        this.resultPath = resultPath;
    }

    public String getResultSummary() {
        return resultSummary;
    }

    public void setResultSummary(String resultSummary) {
        this.resultSummary = resultSummary;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public LocalDateTime getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(LocalDateTime startedAt) {
        this.startedAt = startedAt;
    }

    public LocalDateTime getFinishedAt() {
        return finishedAt;
    }

    public void setFinishedAt(LocalDateTime finishedAt) {
        this.finishedAt = finishedAt;
    }

    public Long getDurationMs() {
        return durationMs;
    }

    public void setDurationMs(Long durationMs) {
        this.durationMs = durationMs;
    }

    @Override
    public String toString() {
        return "BizTask{taskNo='" + taskNo + "', name='" + taskName + "', status=" + status
                + ", progress=" + progress + "}";
    }
}
