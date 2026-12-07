package com.cqu.webgrade.domain.entity;

import java.time.LocalDateTime;

/**
 * 异步任务实体（biz_task）：实验二 BizTask 思想迁移（CSV 成绩导入）。
 */
public class BizTask extends BaseEntity {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_RUNNING = "RUNNING";
    public static final String STATUS_SUCCESS = "SUCCESS";
    public static final String STATUS_FAILED = "FAILED";

    public static final String TYPE_SCORE_IMPORT = "SCORE_IMPORT";

    private String taskType;
    private String taskName;
    private String status;
    private Integer progress;
    private Integer totalRows;
    private Integer okRows;
    private Integer failRows;
    private String resultMsg;
    private String creator;
    private LocalDateTime finishTime;

    public String getTaskType() { return taskType; }
    public void setTaskType(String taskType) { this.taskType = taskType; }
    public String getTaskName() { return taskName; }
    public void setTaskName(String taskName) { this.taskName = taskName; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Integer getProgress() { return progress; }
    public void setProgress(Integer progress) { this.progress = progress; }
    public Integer getTotalRows() { return totalRows; }
    public void setTotalRows(Integer totalRows) { this.totalRows = totalRows; }
    public Integer getOkRows() { return okRows; }
    public void setOkRows(Integer okRows) { this.okRows = okRows; }
    public Integer getFailRows() { return failRows; }
    public void setFailRows(Integer failRows) { this.failRows = failRows; }
    public String getResultMsg() { return resultMsg; }
    public void setResultMsg(String resultMsg) { this.resultMsg = resultMsg; }
    public String getCreator() { return creator; }
    public void setCreator(String creator) { this.creator = creator; }
    public LocalDateTime getFinishTime() { return finishTime; }
    public void setFinishTime(LocalDateTime finishTime) { this.finishTime = finishTime; }
}
