package com.cqu.gradeboot.config;

import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Jackson 全局序列化配置（M1.3）。
 *
 * <p>三件事：</p>
 * <ul>
 *   <li>Long 全局转字符串序列化——前端 JS Number 只有 53 位安全整数，
 *       而主键 id 是 64 位 Long，超出精度会静默丢位导致"前端更新删不掉数据"
 *       类事故；统一序列化为字符串规避（Long.TYPE 覆盖 long 基本类型字段）。</li>
 *   <li>BigDecimal 保持数值输出（不做字符串化）——ECharts 统计渲染需要数值型；
 *       科学计数法问题由 application.yml 的
 *       {@code jackson.generator.write-bigdecimal-as-plain: true} 压平。</li>
 *   <li>LocalDateTime 统一 {@code yyyy-MM-dd HH:mm:ss}——application.yml 的
 *       spring.jackson.date-format 只对 java.util.Date 生效，java.time 系列
 *       必须显式注册 serializer/deserializer（全局约定第 7 条）。</li>
 * </ul>
 *
 * @author 20240395严浩睿
 */
@Configuration
public class JacksonConfig {

    /** 全局日期时间格式（与全局约定、前端展示一致） */
    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** Long 转字符串序列化器单例 */
    private static final ToStringSerializer LONG_TO_STRING = ToStringSerializer.instance;

    /**
     * Jackson ObjectMapper 构建定制器。
     *
     * <p>通过 builder 定制而非直接覆盖 ObjectMapper Bean，
     * 保留 Spring Boot 自动配置的其他默认行为（如 yml 中的 date-format）。</p>
     *
     * @return 定制器实例
     */
    @Bean
    public Jackson2ObjectMapperBuilderCustomizer jacksonLongAndTimeCustomizer() {
        return builder -> {
            // Long/long -> String：防 JS 精度丢失（64 位 id 超 2^53 安全整数范围）
            builder.serializerByType(Long.class, LONG_TO_STRING);
            builder.serializerByType(Long.TYPE, LONG_TO_STRING);
            // LocalDateTime <-> "yyyy-MM-dd HH:mm:ss"（yml date-format 不覆盖 java.time）
            builder.serializers(new LocalDateTimeSerializer(DATE_TIME_FORMATTER));
            builder.deserializers(new LocalDateTimeDeserializer(DATE_TIME_FORMATTER));
            // 注意：不对 BigDecimal 做字符串化，保持 JSON 数值（ECharts 需要）；
            // 输出格式由 yml 的 write-bigdecimal-as-plain 压平，避免科学计数法
        };
    }
}
