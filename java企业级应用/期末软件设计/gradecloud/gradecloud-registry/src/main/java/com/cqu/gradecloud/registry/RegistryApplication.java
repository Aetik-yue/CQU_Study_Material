package com.cqu.gradecloud.registry;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.netflix.eureka.server.EnableEurekaServer;

/**
 * GradeCloud 微服务注册与发现中心启动类（Netflix Eureka Server）。
 *
 * <p>默认监听 {@code 8761} 端口，承担全集群微服务实例注册、心跳续约（5s）与
 * 失效实例剔除职责，并提供原生注册表监控面板与 REST 查询接口。</p>
 *
 * @author 20240395严浩睿
 */
@SpringBootApplication
@EnableEurekaServer
public class RegistryApplication {

    public static void main(String[] args) {
        SpringApplication.run(RegistryApplication.class, args);
    }
}
