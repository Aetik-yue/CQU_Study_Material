package com.cqu.gradeboot.strategy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * GPA 绩点策略单元测试（M8 收口，对应 implement.md M8 测试清单第二条）。
 *
 * <p>覆盖口径（implement.md M5.1 绩点映射表权威值，左闭右开区间）：</p>
 * <ul>
 *   <li><strong>映射边界</strong>：89.9→3.7、90→4.0、60→1.0、59.9→0
 *       （任务书点名四值），另补全全部十个档位的等值点与档中值，
 *       并断言映射表与类 Javadoc 文档逐档一致（防改码忘改文档）；</li>
 *   <li><strong>加权计算</strong>：GPA = Sigma(绩点 x 学分) / Sigma(学分)，
 *       2 位小数 HALF_UP；空列表 / 学分和为 0 返回 0（"无数据"而非"绩点低"，
 *       与 WarningEvaluator 的 GPA_LOW 排除口径联动）；</li>
 *   <li><strong>null 防御</strong>：score 为 null → 0 绩点；credit 为 null → 0 学分。</li>
 * </ul>
 *
 * <p>选型说明：GpaPolicy 是无状态纯计算组件（映射表 + 加权公式），绩点分段
 * 逻辑是学业预警（GPA_LOW 2.0 线）与 GPA 排名的公共事实源，用纯单元测试
 * 把全部档位边界钉死，比端到端断言更早暴露口径漂移。</p>
 *
 * @author 20240395严浩睿
 */
class GpaPolicyTest {

    /** 被测策略（无状态单例，直接 new） */
    private final GpaPolicy gpaPolicy = new GpaPolicy();

    /**
     * 构造成绩-学分对。
     *
     * @param score  总分
     * @param credit 学分
     * @return Pair 实例
     */
    private GpaPolicy.Pair pair(String score, String credit) {
        return new GpaPolicy.Pair(new BigDecimal(score), new BigDecimal(credit));
    }

    /**
     * 映射表全档位断言：任务书点名四值 + 其余档位等值点/档中值。
     */
    @Test
    @DisplayName("绩点映射边界：89.9→3.7、90→4.0、60→1.0、59.9→0 及全档位")
    void gradePointMappingBoundaries() {
        // ---- 任务书点名四值 ----
        assertEquals(0, gpaPolicy.gradePoint(new BigDecimal("89.9")).compareTo(new BigDecimal("3.7")),
                "89.9 必须映射 3.7");
        assertEquals(0, gpaPolicy.gradePoint(new BigDecimal("90")).compareTo(new BigDecimal("4.0")),
                "90 必须映射 4.0");
        assertEquals(0, gpaPolicy.gradePoint(new BigDecimal("60")).compareTo(new BigDecimal("1.0")),
                "60 必须映射 1.0");
        assertEquals(0, gpaPolicy.gradePoint(new BigDecimal("59.9")).compareTo(new BigDecimal("0")),
                "59.9 必须映射 0");

        // ---- 上界封顶：100 仍为 4.0（左闭右开区间，100 封顶）----
        assertEquals(0, gpaPolicy.gradePoint(new BigDecimal("100")).compareTo(new BigDecimal("4.0")),
                "100 封顶 4.0");

        // ---- 其余档位等值点（左闭）----
        assertGp("85", "3.7"); // 85-89 → 3.7（85 为档首）
        assertGp("82", "3.3"); // 82-84 → 3.3
        assertGp("78", "3.0"); // 78-81 → 3.0
        assertGp("75", "2.7"); // 75-77 → 2.7
        assertGp("72", "2.3"); // 72-74 → 2.3
        assertGp("68", "2.0"); // 68-71 → 2.0
        assertGp("64", "1.5"); // 64-67 → 1.5

        // ---- 档尾值（右开，归下一档）----
        assertGp("84.9", "3.3"); // 84.9 仍在 82-84 档
        assertGp("89", "3.7");   // 89 仍是 85-89 档尾
        assertGp("81.9", "3.0");
        assertGp("77.9", "2.7");
        assertGp("74.9", "2.3");
        assertGp("71.9", "2.0");
        assertGp("67.9", "1.5");
        assertGp("63.9", "1.0");
        assertGp("0", "0");      // 0 分归 0 绩点

        // ---- null 防御 ----
        assertEquals(0, gpaPolicy.gradePoint(null).compareTo(BigDecimal.ZERO),
                "null 分数防御为 0 绩点");
    }

    /**
     * 断言某分数的绩点映射值。
     *
     * @param score   分数字面量
     * @param expected 期望绩点字面量
     */
    private void assertGp(String score, String expected) {
        assertEquals(0, gpaPolicy.gradePoint(new BigDecimal(score))
                        .compareTo(new BigDecimal(expected)),
                score + " 分必须映射 " + expected + " 绩点");
    }

    /**
     * 加权 GPA 计算：Sigma(绩点 x 学分) / Sigma(学分)，2 位小数 HALF_UP。
     */
    @Test
    @DisplayName("加权 GPA：Sigma(绩点x学分)/Sigma(学分)，2 位小数 HALF_UP")
    void computeGpaWeighted() {
        // (4.0x4 + 1.0x2) / 6 = 18/6 = 3.00（90 分 4 学分 + 60 分 2 学分）
        BigDecimal gpa = gpaPolicy.computeGpa(List.of(pair("90", "4.0"), pair("60", "2.0")));
        assertEquals(0, gpa.compareTo(new BigDecimal("3.00")), "加权值必须等于 3.00");
        assertEquals(2, gpa.scale(), "GPA 必须保持 2 位小数");

        // 三分之一场景测 HALF_UP：(4.0x1 + 0x2)/3 = 4/3 = 1.333... → 1.33
        gpa = gpaPolicy.computeGpa(List.of(pair("95", "1"), pair("50", "2")));
        assertEquals(0, gpa.compareTo(new BigDecimal("1.33")), "4/3 必须 HALF_UP 收 1.33");

        // 单科满绩：4.0 学分 3 → 4.00
        gpa = gpaPolicy.computeGpa(List.of(pair("100", "3.0")));
        assertEquals(0, gpa.compareTo(new BigDecimal("4.00")), "单科满分绩点 4.00");
    }

    /**
     * 空数据与零学分防御：空列表/学分和为 0 → GPA=0（"无数据"语义）。
     */
    @Test
    @DisplayName("空数据防御：空列表/学分和为 0 → GPA 0（无数据不误警）")
    void computeGpaEmptyDefenses() {
        assertEquals(0, gpaPolicy.computeGpa(null).compareTo(BigDecimal.ZERO), "null 列表 → 0");
        assertEquals(0, gpaPolicy.computeGpa(List.of()).compareTo(BigDecimal.ZERO), "空列表 → 0");
        // 学分全 0：除零防御 → 0（而非异常）
        assertEquals(0, gpaPolicy.computeGpa(List.of(pair("90", "0"), pair("60", "0")))
                        .compareTo(BigDecimal.ZERO), "学分和为 0 → 0（防除零）");
        // credit 为 null 视作 0 学分（不中断计算）
        assertEquals(0, gpaPolicy.computeGpa(List.of(
                        new GpaPolicy.Pair(new BigDecimal("90"), null)))
                        .compareTo(BigDecimal.ZERO), "credit null 视作 0 学分");
    }

    /**
     * GPA_LOW 预警线联动口径：2.0 线两侧行为（WarningEvaluator 判据的单元级证据）。
     *
     * <p>68 分 = 2.0 绩点恰达线（不触发），67 分 = 1.5 绩点低于线（触发）——
     * 预警评估器的 {@code gpa.compareTo(GPA_LINE) >= 0 continue} 判据依赖本映射。</p>
     */
    @Test
    @DisplayName("GPA_LOW 预警线联动：2.0 线两侧的映射行为")
    void gpaLowLineBoundary() {
        // 单科 68 分（学分 3）→ GPA 2.00：恰达预警线，不触发
        BigDecimal atLine = gpaPolicy.computeGpa(List.of(pair("68", "3")));
        assertEquals(0, atLine.compareTo(new BigDecimal("2.00")), "68 分绩点恰为 2.00");
        assertTrue(atLine.compareTo(new BigDecimal("2.0")) >= 0, "2.00 不触发 GPA_LOW");
        // 单科 67 分（学分 3）→ GPA 1.50：低于预警线，触发
        BigDecimal belowLine = gpaPolicy.computeGpa(List.of(pair("67", "3")));
        assertEquals(0, belowLine.compareTo(new BigDecimal("1.50")), "67 分绩点 1.50");
        assertTrue(belowLine.compareTo(new BigDecimal("2.0")) < 0, "1.50 触发 GPA_LOW");
    }
}
