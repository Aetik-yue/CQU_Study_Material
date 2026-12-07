package com.cqu.gradecloud.biz.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 异步任务实体（对应表 biz_task）。
 *
 * <p>Excel 成绩导入等异步任务的状态机记录：QUEUED 排队 → RUNNING 执行中
 * → SUCCESS/FAILED/CANCELLED 终态（异常捕获落 FAILED，operator 主动取消落
 * CANCELLED，M6 协作式取消启用）；progress 为<strong>完成百分比 0-100</strong>，
 * 每 10 行刷新一次，协作式取消时冻结在取消点，完成后写 result_summary
 * （含失败明细前 5 条）。该表只有创建时间与完成时间，无 updated_at。</p>
 *
 * @author 20240395严浩睿
 */
@TableName("biz_task")
public class BizTask {

    /** 主键，数据库自增 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 任务编号，唯一，如 T20250110100000A1B2 */
    private String taskNo;

    /** 任务类型，如 SCORE_IMPORT 成绩导入 */
    private String taskType;

    /** 状态机：QUEUED 排队 / RUNNING 执行中 / SUCCESS 成功 / FAILED 失败 / CANCELLED 已取消（协作式取消终态，M6 启用） */
    private String status;

    /** 完成百分比 0-100（每 10 行刷新，协作式取消时冻结在取消点） */
    private Integer progress;

    /** 总行数 */
    private Integer total;

    /** 成功条数 */
    private Integer successCount;

    /** 失败条数 */
    private Integer failedCount;

    /** 结果摘要（含失败明细前 5 条） */
    private String resultSummary;

    /** 发起人用户 id，逻辑外键 sys_user.id */
    private Long operatorId;

    /** 创建时间（插入时自动填充） */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    /** 完成时间（业务层显式赋值，不自动填充） */
    private LocalDateTime finishedAt;

    /**
     * 获取主键。
     *
     * @return 主键 id
     */
    public Long getId() {
        return id;
    }

    /**
     * 设置主键。
     *
     * @param id 主键 id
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
     * @return QUEUED / RUNNING / SUCCESS / FAILED / CANCELLED
     */
    public String getStatus() {
        return status;
    }

    /**
     * 设置任务状态。
     *
     * @param status QUEUED / RUNNING / SUCCESS / FAILED / CANCELLED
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
     * 设置完成百分比。
     *
     * @param progress 完成百分比（0-100）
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
     * @return 发起人用户 id
     */
    public Long getOperatorId() {
        return operatorId;
    }

    /**
     * 设置发起人用户 id。
     *
     * @param operatorId 发起人用户 id
     */
    public void setOperatorId(Long operatorId) {
        this.operatorId = operatorId;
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
