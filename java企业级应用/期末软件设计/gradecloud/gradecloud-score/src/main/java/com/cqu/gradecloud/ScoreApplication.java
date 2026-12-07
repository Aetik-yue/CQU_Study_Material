package com.cqu.gradecloud;

import com.cqu.gradecloud.security.JwtProperties;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;

/**
 * 成绩计算、排名、统计、学业预警、Excel 异步导入导出与 AI 诊断微服务启动类
 * （{@code gradecloud-score}, :8083）。
 *
 * @author 20240395严浩睿
 */
@SpringBootApplication
@EnableDiscoveryClient
@EnableFeignClients(basePackages = "com.cqu.gradecloud.api.client")
@EnableConfigurationProperties(JwtProperties.class)
@MapperScan({"com.cqu.gradecloud.biz.mapper", "com.cqu.gradecloud.outbox"})
public class ScoreApplication {

    public static void main(String[] args) {
        SpringApplication.run(ScoreApplication.class, args);
    }
}
