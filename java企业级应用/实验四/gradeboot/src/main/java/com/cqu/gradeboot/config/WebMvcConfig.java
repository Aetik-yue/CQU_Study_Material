package com.cqu.gradeboot.config;

import com.cqu.gradeboot.event.AuditPublisher;
import com.cqu.gradeboot.security.JwtAuthInterceptor;
import com.cqu.gradeboot.security.JwtTokenProvider;
import com.cqu.gradeboot.security.PermissionInterceptor;
import com.cqu.gradeboot.support.AuthorizationFacade;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

/**
 * Spring MVC 装配：拦截器链 + CORS（M2.1）。
 *
 * <p>拦截器链（责任链，对位实验三 Filter 链）：order 1 = {@link JwtAuthInterceptor}
 * （登录态），order 2 = {@link PermissionInterceptor}（URL 级权限）——顺序保证
 * "先认证后鉴权"。两者统一拦 {@code /api/**} 与 {@code /actuator/**}；
 * 白名单不在 excludePathPatterns 里排除（排除会让 /api/ping 之外的未知 /api 路径
 * 失去拦截器保护），而是构造传入两拦截器内部处理——未知 API 路径由
 * {@link ApiNotFoundController} catch-all 兜底，未登录先 401、越权 403、
 * 管理员最终拿到 404 JSON。</p>
 *
 * <p>CORS：{@code gradeboot.cors.enabled=false} 默认关闭（生产形态 A 单 jar
 * 同源无跨域）；dev profile（application-dev.yml）开启后允许 allowed-origin
 * 来源携带 Authorization/Content-Type 头访问，凭证不开启（JWT 走 header 不走 Cookie，
 * 无 CSRF 面）。</p>
 *
 * @author 20240395严浩睿
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    /** 匿名放行白名单（精确 URI）：登录/验证码/刷新 + 健康轮询 ping（smoke-backend 依赖） */
    public static final List<String> WHITELIST =
            List.of("/api/auth/login", "/api/auth/captcha", "/api/auth/refresh", "/api/ping");

    /** JWT 解析器 */
    private final JwtTokenProvider jwtTokenProvider;

    /** 权限聚合外观 */
    private final AuthorizationFacade authorizationFacade;

    /** Jackson 序列化器（拦截器写 JSON 响应） */
    private final ObjectMapper objectMapper;

    /** 审计事件发布器（越权留痕） */
    private final AuditPublisher auditPublisher;

    /** CORS 开关（gradeboot.cors.enabled，默认 false） */
    private final boolean corsEnabled;

    /** CORS 允许来源（gradeboot.cors.allowed-origin） */
    private final String corsAllowedOrigin;

    /**
     * 构造注入全部依赖与 CORS 配置。
     *
     * @param jwtTokenProvider       JWT 解析器
     * @param authorizationFacade    权限聚合外观
     * @param objectMapper           Jackson 序列化器
     * @param auditPublisher         审计事件发布器
     * @param corsEnabled            CORS 开关
     * @param corsAllowedOrigin      CORS 允许来源
     */
    public WebMvcConfig(JwtTokenProvider jwtTokenProvider,
                        AuthorizationFacade authorizationFacade,
                        ObjectMapper objectMapper,
                        AuditPublisher auditPublisher,
                        @Value("${gradeboot.cors.enabled:false}") boolean corsEnabled,
                        @Value("${gradeboot.cors.allowed-origin:http://localhost:5173}") String corsAllowedOrigin) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.authorizationFacade = authorizationFacade;
        this.objectMapper = objectMapper;
        this.auditPublisher = auditPublisher;
        this.corsEnabled = corsEnabled;
        this.corsAllowedOrigin = corsAllowedOrigin;
    }

    /**
     * JWT 认证拦截器（白名单构造传入）。
     *
     * @return JwtAuthInterceptor 实例
     */
    @Bean
    public JwtAuthInterceptor jwtAuthInterceptor() {
        return new JwtAuthInterceptor(jwtTokenProvider, authorizationFacade, objectMapper,
                auditPublisher, WHITELIST);
    }

    /**
     * URL 级权限拦截器（共享同一份白名单）。
     *
     * @return PermissionInterceptor 实例
     */
    @Bean
    public PermissionInterceptor permissionInterceptor() {
        return new PermissionInterceptor(objectMapper, auditPublisher, WHITELIST);
    }

    /**
     * 注册拦截器链：order 1 认证（Jwt）&rarr; order 2 鉴权（Permission）。
     *
     * <p>拦截范围 /api/** 与 /actuator/**（plan §5.1：actuator 仅 ADMIN）；
     * 追加 Swagger/OpenAPI 文档路径（评审整改 A4，plan §5.1：rbac:metrics 仅 ADMIN）
     * ——文档是接口攻击面的完整地图，生产必须与管理端同权限保护；
     * 白名单在拦截器内部处理而非 excludePathPatterns，保证未知 /api 路径
     * 仍经过整条拦截链后才落进 catch-all 兜底。</p>
     *
     * @param registry 拦截器注册器
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(jwtAuthInterceptor())
                .order(1)
                .addPathPatterns("/api/**", "/actuator/**",
                        "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html");
        registry.addInterceptor(permissionInterceptor())
                .order(2)
                .addPathPatterns("/api/**", "/actuator/**",
                        "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html");
    }

    /**
     * CORS 映射（仅当 gradeboot.cors.enabled=true 时注册）。
     *
     * <p>允许 Authorization/Content-Type 请求头与全部常用方法；凭证不开启
     * （JWT 经 Authorization 头传递，浏览器同源/代理部署无跨域需求时保持关闭）。</p>
     *
     * @param registry CORS 注册器
     */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        if (corsEnabled) {
            registry.addMapping("/**")
                    .allowedOrigins(corsAllowedOrigin)
                    .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                    .allowedHeaders("Authorization", "Content-Type")
                    .allowCredentials(false)
                    .maxAge(3600);
        }
    }
}
