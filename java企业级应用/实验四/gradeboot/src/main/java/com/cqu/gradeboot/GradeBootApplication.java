package com.cqu.gradeboot;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 学生成绩管理系统后端启动类（实验四 gradeboot 工程）。
 *
 * <p>采用前后端分离架构：本服务只提供 RESTful JSON API（统一前缀 /api），
 * 不渲染任何页面；页面由独立的 Vue 3 前端工程（gradeboot-ui）承载。</p>
 *
 * <p>{@code @MapperScan} 扫描所有业务模块下的 mapper 包，
 * 后续阶段新增的 MyBatis-Plus Mapper 接口无需再次登记。</p>
 *
 * @author 20240395严浩睿
 */
@SpringBootApplication
@MapperScan("com.cqu.gradeboot.**.mapper")
public class GradeBootApplication {

    /**
     * 应用入口：初始化 Spring 容器并启动内嵌 Tomcat（默认 8080 端口）。
     *
     * @param args 命令行启动参数
     */
    public static void main(String[] args) {
        SpringApplication.run(GradeBootApplication.class, args);
    }
}
