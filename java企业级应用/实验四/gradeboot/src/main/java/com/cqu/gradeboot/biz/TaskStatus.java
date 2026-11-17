package com.cqu.gradeboot.biz;

/**
 * 异步任务状态枚举（biz_task.status 字典收口，评审整改 B3）。
 *
 * <p>读写边界定界（与 rbac/service/TaskService 类 Javadoc 同口径）：</p>
 * <ul>
 *   <li><strong>查询 API 留在 rbac</strong>（GET /api/tasks、GET /api/tasks/{no}，
 *       权限码 rbac:task，plan §5.1 权威表口径）；</li>
 *   <li><strong>M6 写侧状态机</strong>（Excel 导入任务 QUEUED→RUNNING→SUCCESS/FAILED
 *       的状态流转写库）放 task/ 包，复用本枚举——查询与写侧共用以
 *       biz_task.status 字面量为唯一事实源，两处不得各自发明状态字符串。</li>
 * </ul>
 *
 * @author 20240395严浩睿
 */
public enum TaskStatus {

    /** 排队中：任务行已建，待 @Async 线程池拾起 */
    QUEUED,

    /** 执行中：解析/写库进行中（progress 每 10 行更新） */
    RUNNING,

    /** 成功终态：全部行处理完成 */
    SUCCESS,

    /** 失败终态：异常捕获落 FAILED，result_summary 带失败明细 */
    FAILED,

    /** 已取消：预留终态（M6 未启用，枚举先行保证字典完整） */
    CANCELLED;

    /**
     * 按名称解析（大小写不敏感）。
     *
     * @param name 状态名
     * @return 匹配的枚举；不匹配返回 null（调用方自行决定忽略或报错）
     */
    public static TaskStatus fromName(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        try {
            return valueOf(name.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
