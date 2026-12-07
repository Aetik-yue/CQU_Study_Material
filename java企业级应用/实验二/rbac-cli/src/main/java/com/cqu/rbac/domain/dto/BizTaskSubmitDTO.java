package com.cqu.rbac.domain.dto;

/**
 * 业务任务提交 DTO（报表生成任务）。
 */
public class BizTaskSubmitDTO {

    /** 任务名称 */
    private String taskName;
    /** 任务类型：MONTHLY / QUARTERLY / YEARLY */
    private String taskType;
    /** 报表期间，如 2026-10 / 2026-Q4 / 2026 */
    private String period;
    /** 明细行数（10-5000） */
    private Integer detailRows;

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

    /** 审计详情可读化（不含敏感信息） */
    @Override
    public String toString() {
        return "BizTaskSubmitDTO{taskName='" + taskName + "', taskType='" + taskType
                + "', period='" + period + "', detailRows=" + detailRows + "}";
    }
}
