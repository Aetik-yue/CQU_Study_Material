package com.cqu.gradecloud.gateway.config;

import com.cqu.gradecloud.security.JwtProperties;
import com.cqu.gradecloud.security.JwtTokenProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.server.RouterFunction;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerResponse;

import static org.springframework.web.reactive.function.server.RequestPredicates.GET;

/**
 * 网关基础 Bean 与 SPA History 路由兜底配置。
 *
 * @author 20240395严浩睿
 */
@Configuration
public class GatewayConfig {

    @Bean
    public JwtTokenProvider jwtTokenProvider(JwtProperties properties) {
        return new JwtTokenProvider(properties);
    }

    @Bean
    public WebClient webClient(WebClient.Builder builder) {
        return builder.build();
    }

    /**
     * SPA 前端单页应用 History 路由回退（仅拦截非 /api、/actuator、/v3、/swagger-ui、/assets 路径）。
     */
    @Bean
    public RouterFunction<ServerResponse> spaFallbackRouter() {
        ClassPathResource indexHtml = new ClassPathResource("static/index.html");
        String exclude = "api|actuator|v3|swagger-ui|webjars|assets|auth-docs|academic-docs|score-docs";
        return RouterFunctions.route(
                GET("/")
                        .or(GET("/{path:^(?!" + exclude + "|favicon\\.ico)[^.]+$}"))
                        .or(GET("/{p1:^(?!" + exclude + ").*$}/{p2:[^.]+}")),
                req -> indexHtml.exists()
                        ? ServerResponse.ok().contentType(MediaType.TEXT_HTML).bodyValue(indexHtml)
                        : ServerResponse.notFound().build());
    }
}
