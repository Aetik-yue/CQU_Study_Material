package com.cqu.gradecloud.common;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;

import java.io.IOException;

/**
 * 计数字段数值序列化器（附录A 坑 25 的落地实现，M3 修复）。
 *
 * <p>用途：全局 Jackson 配置（JacksonConfig）把 Long/long 一律序列化为字符串
 * （防 64 位 id 超 JS 2^53 精度丢失）；分页计数/人数/名次等<strong>数值语义字段</strong>
 * 需要豁免该策略、保持 JSON 数值输出（前端 el-pagination / ECharts 拿到字符串会
 * 渲染 NaN 或失效）。字段级标注
 * {@code @JsonSerialize(using = NumberRawSerializer.class)} 即可豁免。</p>
 *
 * <p><strong>为什么不用 jackson 自带的
 * {@code com.fasterxml.jackson.databind.ser.std.NumberSerializer}</strong>：
 * Spring 环境下 @JsonSerialize(using=X.class) 声明的序列化器由
 * {@code SpringHandlerInstantiator} 经容器 createBean 实例化，而 NumberSerializer
 * 的构造器要求注入 {@code Class&lt;Number&gt;} 参数——容器中不存在该类型 Bean，
 * 运行期序列化时直接抛 UnsatisfiedDependencyException（500）。本类提供
 * <strong>无参构造</strong>，容器可无依赖实例化，行为等价于 NumberSerializer
 * 对 Number 的 writeNumber 输出。</p>
 *
 * <p><strong>使用限制（M34 收尾清理）</strong>：仅用于整数字段（long/Long 计数），
 * 勿标注到 Double/BigDecimal——{@code longValue()} 会截断小数。</p>
 *
 * @author 20240395严浩睿
 */
public class NumberRawSerializer extends JsonSerializer<Object> {

    /** 单例（@JsonSerialize 走容器实例化，单例仅为直接调用方复用） */
    public static final NumberRawSerializer INSTANCE = new NumberRawSerializer();

    /**
     * 以 JSON 数值输出 Number 值（豁免全局 Long-&gt;String 策略）。
     *
     * @param value       字段值（Number 及其子类）
     * @param gen         JSON 生成器
     * @param serializers 序列化器提供者（未使用）
     * @throws IOException 写出失败
     */
    @Override
    public void serialize(Object value, JsonGenerator gen, SerializerProvider serializers)
            throws IOException {
        gen.writeNumber(((Number) value).longValue());
    }
}
