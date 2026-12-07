package com.cqu.gradecloud.config;

import com.cqu.gradecloud.api.support.LocalUserAuthResolver;
import com.cqu.gradecloud.api.support.RemoteAuditPublisher;
import com.cqu.gradecloud.rbac.entity.SysAuditLog;
import com.cqu.gradecloud.rbac.mapper.SysAuditLogMapper;
import com.cqu.gradecloud.support.AuthorizationFacade;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * auth 服务本地配置：Caffeine 缓存、本地权限解析、集中审计落库器与 OpenAPI。
 *
 * @author 20240395严浩睿
 */
@Configuration
public class AuthLocalConfig {

    @Bean
    public CacheManager cacheManager() {
        CaffeineCacheManager cm = new CaffeineCacheManager("userPerms");
        cm.setCaffeine(Caffeine.newBuilder().expireAfterWrite(Duration.ofMinutes(5)).maximumSize(2000));
        return cm;
    }

    @Bean
    public LocalUserAuthResolver localUserAuthResolver(AuthorizationFacade facade) {
        return facade::loadLoginUser;
    }

    @Bean
    public RemoteAuditPublisher.LocalAuditSink localAuditSink(SysAuditLogMapper auditLogMapper) {
        return req -> {
            SysAuditLog row = new SysAuditLog();
            row.setUserId(req.getUserId());
            row.setUsername(req.getUsername());
            row.setModule(req.getModule());
            row.setOperation(req.getOperation());
            row.setTarget(req.getTarget());
            row.setResult(req.getResult());
            row.setErrorMsg(req.getErrorMsg());
            row.setIp(req.getIp());
            row.setDurationMs(req.getDurationMs());
            row.setCreatedAt(LocalDateTime.now());
            auditLogMapper.insert(row);
        };
    }

    @Bean
    public OpenAPI authOpenAPI() {
        return new OpenAPI()
                .info(new Info().title("GradeCloud 认证权限与通知审计服务 API").version("1.0.0"))
                .addSecurityItem(new SecurityRequirement().addList("BearerAuth"))
                .components(new Components().addSecuritySchemes("BearerAuth",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")));
    }
}
