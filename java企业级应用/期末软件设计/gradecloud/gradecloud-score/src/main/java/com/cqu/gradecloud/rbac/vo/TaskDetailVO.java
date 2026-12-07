package com.cqu.gradecloud.rbac.vo;

/**
 * 异步任务详情视图对象（GET /api/tasks/{taskNo}，M6 契约钉死）。
 *
 * <p><strong>与 M3 只读 {@link TaskVO} 的兼容性决策（M6 评审说明）</strong>：
 * 契约字段 {@code {taskNo, taskType, status, progress, total, successCount,
 * failedCount, resultSummary, operatorName, createdAt, finishedAt}} 与
 * {@link TaskVO}（M3 列表/详情通用 VO）<strong>完全一致</strong>——
 * TaskVO 另带 id/operatorId 两个字段（前端任务页操作列/调试用），属超集。
 * 为避免"列表 VO 与详情 VO 两份字段定义互相漂移"（评审常发型缺陷），
 * <strong>本类继承 TaskVO 且不新增任何字段</strong>：字段事实源唯一
 * （TaskVO），契约端点签名用本类表达（M6 钉死详情返回类型），
 * Jackson 序列化父类全部字段，前端消费口径不变。</p>
 *
 * <p>数据权限：ADMIN 可看全部任务详情；其余角色仅本人发起
 * （Service 按 dataScope + operator_id 判定，越权 403）。
 * M6 导入进度轮询（1.5s 一轮）即消费本端点。</p>
 *
 * @author 20240395严浩睿
 */
public class TaskDetailVO extends TaskVO {

    /**
     * 无参构造（Jackson 反序列化/组装用）。
     *
     * <p>本类不承载自有状态——全部字段继承自 {@link TaskVO}（单一字段事实源，
     * 见类 Javadoc 兼容性决策）。</p>
     */
    public TaskDetailVO() {
        super();
    }
}
