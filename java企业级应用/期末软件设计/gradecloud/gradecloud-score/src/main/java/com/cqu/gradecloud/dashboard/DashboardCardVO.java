package com.cqu.gradecloud.dashboard;

/**
 * 仪表盘卡片 VO（GET /api/dashboard/stats 的 cards 数组元素，M7.3 契约字段）。
 *
 * <p>契约：{@code {key, label, value}}——key 为前端可依赖的稳定标识
 * （如 studentCount / unreadNotifications），label 为中文展示名，
 * value 为卡片数值。</p>
 *
 * <p><strong>value 类型口径（坑 25：数值语义字段保持 JSON 数值）</strong>：
 * value 声明为 {@code Object}，运行期只放两种类型——<strong>Integer</strong>
 * （计数类：学生总数/未读通知等）与 <strong>BigDecimal</strong>（GPA，2 位小数）。
 * 选型理由：全局 Jackson 策略只把 Long/long 序列化为字符串（坑 25 的精度防护），
 * Integer 与 BigDecimal <strong>不在其列</strong>，天然输出 JSON 数值，前端
 * 展示/运算均无需转换；若用 Long 装计数会被字符串化，前端 el-statistic/ECharts
 * 拿到字符串渲染 NaN。两个类型上屏前均在 Service 层定型，禁止塞入其他类型。</p>
 *
 * @author 20240395严浩睿
 */
public class DashboardCardVO {

    /** 卡片稳定标识（前端契约键，如 studentCount / gpa / unreadNotifications） */
    private String key;

    /** 卡片中文标签（如 "学生总数" / "未读通知"） */
    private String label;

    /** 卡片数值（Integer 计数 / BigDecimal GPA；见类 Javadoc 类型口径） */
    private Object value;

    /**
     * 无参构造（仅响应序列化兼容保留）。
     *
     * <p>本 VO <strong>只出现在响应体</strong>（GET /api/dashboard/stats 的
     * cards 数组），产出路径一律走 {@link #DashboardCardVO(String, String, Object)}
     * 全参构造；无参构造不承担反序列化职责（没有请求体把 JSON 读成卡片 VO 的
     * 场景），保留它是 Jackson/框架对 POJO 的惯例要求，勿在新代码中用它造对象。</p>
     */
    public DashboardCardVO() {
    }

    /**
     * 便捷构造。
     *
     * @param key   卡片标识
     * @param label 卡片标签
     * @param value 卡片数值（Integer / BigDecimal）
     */
    public DashboardCardVO(String key, String label, Object value) {
        this.key = key;
        this.label = label;
        this.value = value;
    }

    /**
     * 获取卡片标识。
     *
     * @return key
     */
    public String getKey() {
        return key;
    }

    /**
     * 设置卡片标识。
     *
     * @param key 卡片标识
     */
    public void setKey(String key) {
        this.key = key;
    }

    /**
     * 获取卡片标签。
     *
     * @return label
     */
    public String getLabel() {
        return label;
    }

    /**
     * 设置卡片标签。
     *
     * @param label 卡片标签
     */
    public void setLabel(String label) {
        this.label = label;
    }

    /**
     * 获取卡片数值。
     *
     * @return Integer / BigDecimal
     */
    public Object getValue() {
        return value;
    }

    /**
     * 设置卡片数值。
     *
     * @param value Integer / BigDecimal（类型口径见类 Javadoc）
     */
    public void setValue(Object value) {
        this.value = value;
    }
}
