package com.cqu.gradecloud.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 教务主数据微服务 OpenAPI 3 文档配置。
 *
 * @author 20240395严浩睿
 */
@Configuration
public class AcademicOpenApiConfig {

    @Bean
    public OpenAPI academicOpenAPI() {
        return new OpenAPI()
                .info(new Info().title("GradeCloud 教务基础数据服务 API").version("1.0.0"))
                .addSecurityItem(new SecurityRequirement().addList("BearerAuth"))
                .components(new Components().addSecuritySchemes("BearerAuth",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")));
    }
}
