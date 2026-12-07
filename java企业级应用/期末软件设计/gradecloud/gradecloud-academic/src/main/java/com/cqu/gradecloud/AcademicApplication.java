package com.cqu.gradecloud;

import com.cqu.gradecloud.security.JwtProperties;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;

/**
 * 教务基础数据微服务启动类（{@code gradecloud-academic}, :8082）。
 *
 * @author 20240395严浩睿
 */
@SpringBootApplication
@EnableDiscoveryClient
@EnableFeignClients(basePackages = "com.cqu.gradecloud.api.client")
@EnableConfigurationProperties(JwtProperties.class)
@MapperScan("com.cqu.gradecloud.biz.mapper")
public class AcademicApplication {

    public static void main(String[] args) {
        SpringApplication.run(AcademicApplication.class, args);
    }
}
