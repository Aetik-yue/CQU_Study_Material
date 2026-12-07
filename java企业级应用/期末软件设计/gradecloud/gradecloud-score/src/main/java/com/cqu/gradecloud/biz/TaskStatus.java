package com.cqu.gradecloud.biz;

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
 * <p><strong>状态机全貌</strong>（条件更新 CAS，终态不可逆）：</p>
 * <pre>
 *   create()        -&gt; QUEUED
 *   start()         -&gt; QUEUED  --CAS--&gt; RUNNING
 *   progress()      -&gt; RUNNING 行刷新进度（progress = 完成百分比 0-100）
 *   succeed()       -&gt; RUNNING --CAS--&gt; SUCCESS
 *   fail()          -&gt; QUEUED|RUNNING --CAS--&gt; FAILED
 *   cancel()        -&gt; QUEUED|RUNNING --CAS--&gt; CANCELLED（协作式取消，M6 启用）
 *   finishCancelled()-&gt; CANCELLED 行补写计数/摘要（不翻状态）
 * </pre>
 * <p>SUCCESS / FAILED / <strong>CANCELLED</strong> 均为终态：不可再流转，
 * cancel 对终态行 CAS 影响 0 行（调用方转 400）。</p>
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

    /** 协作式取消终态（M6 启用）：operator 主动取消，runner 观察即停、剩余行跳过 */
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
