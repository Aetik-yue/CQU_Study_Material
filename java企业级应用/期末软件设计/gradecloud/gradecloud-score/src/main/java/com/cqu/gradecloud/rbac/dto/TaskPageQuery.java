package com.cqu.gradecloud.rbac.dto;

import com.cqu.gradecloud.common.PageQuery;

/**
 * 异步任务分页查询参数（GET /api/tasks，M3）。
 *
 * <p>keyword 对 task_no / task_type 模糊匹配；status 可选精确过滤
 * （TaskStatus 枚举名，非法值 400——评审整改 B3 枚举化收口）。
 * 数据权限在 Service 内按 dataScope 判定：ADMIN 全部、其余仅本人发起。</p>
 *
 * @author 20240395严浩睿
 */
public class TaskPageQuery extends PageQuery {

    /** 任务状态过滤（null 不过滤） */
    private String status;

    /**
     * 获取任务状态过滤值。
     *
     * @return TaskStatus 枚举名或 null
     */
    public String getStatus() {
        return status;
    }

    /**
     * 设置任务状态过滤值。
     *
     * @param status 任务状态过滤值
     */
    public void setStatus(String status) {
        this.status = status;
    }
}
