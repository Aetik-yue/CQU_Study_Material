package com.cqu.gradecloud.dashboard;

import java.util.List;

/**
 * 仪表盘视图对象（GET /api/dashboard/stats，M7.3 契约字段）。
 *
 * <p>契约：{@code {role, cards:[{key,label,value}], trend7d:[{date:"MM-dd", count}]}}——</p>
 * <ul>
 *   <li>{@code role}：当前登录用户的<strong>主角色</strong>（多角色时按
 *       ADMIN &gt; TEACHER &gt; STUDENT 优先级取最宽，前端据此切换布局）；</li>
 *   <li>{@code cards}：按角色裁剪的指标卡（ADMIN 全库脉动 / TEACHER 任教班教学进度 /
 *       STUDENT 个人学业概况），字段口径见 {@link DashboardCardVO}；</li>
 *   <li>{@code trend7d}：近 7 天审计流水按日计数（<strong>三角色同口径</strong>，
 *       见 {@code DashboardService} trend 口径 Javadoc），恒 7 点（空日补 0）。</li>
 * </ul>
 *
 * @author 20240395严浩睿
 */
public class DashboardVO {

    /** 当前用户主角色（ADMIN / TEACHER / STUDENT / NONE） */
    private String role;

    /** 角色裁剪后的指标卡列表 */
    private List<DashboardCardVO> cards;

    /** 近 7 天审计趋势（MM-dd + count，恒 7 点） */
    private List<DashboardTrendVO> trend7d;

    /**
     * 获取主角色。
     *
     * @return 角色码
     */
    public String getRole() {
        return role;
    }

    /**
     * 设置主角色。
     *
     * @param role 角色码
     */
    public void setRole(String role) {
        this.role = role;
    }

    /**
     * 获取指标卡列表。
     *
     * @return 卡片列表
     */
    public List<DashboardCardVO> getCards() {
        return cards;
    }

    /**
     * 设置指标卡列表。
     *
     * @param cards 卡片列表
     */
    public void setCards(List<DashboardCardVO> cards) {
        this.cards = cards;
    }

    /**
     * 获取近 7 天趋势。
     *
     * @return 趋势点列表（恒 7 点）
     */
    public List<DashboardTrendVO> getTrend7d() {
        return trend7d;
    }

    /**
     * 设置近 7 天趋势。
     *
     * @param trend7d 趋势点列表
     */
    public void setTrend7d(List<DashboardTrendVO> trend7d) {
        this.trend7d = trend7d;
    }
}
