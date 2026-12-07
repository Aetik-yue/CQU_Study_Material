package com.cqu.gradecloud.biz.score.dto;

/**
 * 成绩发布领域结果（M5 架构评审整改：Result 泄漏进 Service 层）。
 *
 * <p><strong>整改动机</strong>：原 {@code ScoreService.publish} 直接返回
 * {@code common.Result<Integer>}——Service 层感知 HTTP 响应包装体，
 * 违反分层职责（Result 是表现层契约，M6/M7 若照抄会把耦合扩散到
 * 导入/SSE 推送等新链路）。现在 Service 只返回<strong>领域结果</strong>，
 * 由 {@code ScoreController.publish} 负责映射到 {@code Result}，
 * "成功/无变更"的 message 口径保持前端消费不变。</p>
 *
 * <p>字段语义：
 * <ul>
 *   <li>{@code publishedRows}：本次实际由草稿（status=0）转为已发布
 *       （status=1）的成绩行数（已发布行的重算不计入）；</li>
 *   <li>{@code changed}：是否有行发生 0→1 状态过渡。{@code false} 表示
 *       全班早已全部发布的幂等短路（不重算、不发事件、不写通知）。</li>
 * </ul></p>
 *
 * @author 20240395严浩睿
 */
public record PublishResult(int publishedRows, boolean changed) {

    /**
     * 幂等短路结果：全班已全部发布，无任何变更。
     *
     * @return changed=false、publishedRows=0 的领域结果
     */
    public static PublishResult noChange() {
        return new PublishResult(0, false);
    }

    /**
     * 实际发布结果：有草稿行完成 0→1 过渡。
     *
     * @param publishedRows 实际发布行数（不含已发布行的重算）
     * @return changed=true 的领域结果
     */
    public static PublishResult published(int publishedRows) {
        return new PublishResult(publishedRows, true);
    }
}
