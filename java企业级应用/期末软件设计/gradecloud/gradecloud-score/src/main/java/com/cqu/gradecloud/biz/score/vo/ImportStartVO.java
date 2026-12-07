package com.cqu.gradecloud.biz.score.vo;

/**
 * 导入任务启动响应 VO（POST /api/scores/import，M6 契约钉死）。
 *
 * <p>契约（前后端钉死）：提交后立即返回 {@code {taskNo, totalRows}}——
 * 前端凭 taskNo 跳转进度对话框并开始 1.5s 轮询
 * {@code GET /api/tasks/{taskNo}}；totalRows 为提交端 quickCount 得到的
 * 数据行数（0 = 空文件，任务会以 FAILED 终态收场）。</p>
 *
 * <p>序列化口径（附录A 坑 25）：totalRows 是 Integer 计数语义——保持 JSON
 * 数值（全局 Long→String 序列化只影响 Long/long，Integer 不受影响），
 * 前端进度条分母直接消费；taskNo 为字符串编号。</p>
 *
 * @author 20240395严浩睿
 */
public class ImportStartVO {

    /** 任务编号（biz_task.task_no，轮询凭据） */
    private String taskNo;

    /** 总行数（提交端计数的数据行数） */
    private Integer totalRows;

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
     * 获取总行数。
     *
     * @return 总行数（Integer 数值语义）
     */
    public Integer getTotalRows() {
        return totalRows;
    }

    /**
     * 设置总行数。
     *
     * @param totalRows 总行数
     */
    public void setTotalRows(Integer totalRows) {
        this.totalRows = totalRows;
    }
}
