package com.cqu.gradecloud.api.support;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.cqu.gradecloud.api.client.AuthInternalClient;
import com.cqu.gradecloud.security.JwtProperties;
import com.cqu.gradecloud.security.JwtTokenProvider;
import com.cqu.gradecloud.security.PasswordEncoder;
import com.cqu.gradecloud.security.Pbkdf2PasswordEncoder;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import feign.RequestInterceptor;
import org.apache.ibatis.reflection.MetaObject;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 下游业务微服务通用自动装配配置（Jackson Long->String、MyBatis-Plus 分页与填充、AOP 鉴权、Feign 透传）。
 *
 * @author 20240395严浩睿
 */
@Configuration
public class CommonWebConfig implements WebMvcConfigurer {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final JwtProperties jwtProperties;
    private final ObjectProvider<ObjectMapper> objectMapperProvider;
    private final ObjectProvider<LocalUserAuthResolver> localResolverProvider;
    private final ObjectProvider<AuthInternalClient> authClientProvider;

    public CommonWebConfig(JwtProperties jwtProperties,
                           ObjectProvider<ObjectMapper> objectMapperProvider,
                           ObjectProvider<LocalUserAuthResolver> localResolverProvider,
                           ObjectProvider<AuthInternalClient> authClientProvider) {
        this.jwtProperties = jwtProperties;
        this.objectMapperProvider = objectMapperProvider;
        this.localResolverProvider = localResolverProvider;
        this.authClientProvider = authClientProvider;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new MicroserviceContextInterceptor(
                jwtProperties, objectMapperProvider.getIfAvailable(ObjectMapper::new),
                localResolverProvider.getIfAvailable(), authClientProvider))
                .addPathPatterns("/**")
                .excludePathPatterns("/error");
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new Pbkdf2PasswordEncoder();
    }

    @Bean
    public JwtTokenProvider jwtTokenProvider() {
        return new JwtTokenProvider(jwtProperties);
    }

    @Bean
    public MicroservicePermissionAspect microservicePermissionAspect() {
        return new MicroservicePermissionAspect();
    }

    @Bean
    public RequestInterceptor feignTraceAndSignInterceptor() {
        return new FeignTraceAndSignInterceptor(jwtProperties);
    }

    @Bean
    public RemoteAuditPublisher remoteAuditPublisher(
            ObjectProvider<RemoteAuditPublisher.LocalAuditSink> localSinkProvider) {
        return new RemoteAuditPublisher(localSinkProvider.getIfAvailable(), authClientProvider);
    }

    @Bean
    public CommonExceptionAdvice commonExceptionAdvice() {
        return new CommonExceptionAdvice();
    }

    @Bean
    public static Jackson2ObjectMapperBuilderCustomizer jacksonCustomizer() {
        return builder -> {
            builder.serializerByType(Long.class, ToStringSerializer.instance);
            builder.serializerByType(Long.TYPE, ToStringSerializer.instance);
            builder.serializers(new LocalDateTimeSerializer(FMT));
            builder.deserializers(new LocalDateTimeDeserializer(FMT));
        };
    }

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        PaginationInnerInterceptor page = new PaginationInnerInterceptor(DbType.MYSQL);
        page.setMaxLimit(500L);
        interceptor.addInnerInterceptor(page);
        return interceptor;
    }

    @Bean
    public MetaObjectHandler metaObjectHandler() {
        return new MetaObjectHandler() {
            @Override
            public void insertFill(MetaObject metaObject) {
                LocalDateTime now = LocalDateTime.now();
                strictInsertFill(metaObject, "createdAt", LocalDateTime.class, now);
                strictInsertFill(metaObject, "updatedAt", LocalDateTime.class, now);
            }

            @Override
            public void updateFill(MetaObject metaObject) {
                strictUpdateFill(metaObject, "updatedAt", LocalDateTime.class, LocalDateTime.now());
            }
        };
    }
}
