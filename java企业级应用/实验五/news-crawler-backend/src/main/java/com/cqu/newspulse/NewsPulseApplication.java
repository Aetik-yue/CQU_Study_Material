package com.cqu.newspulse;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * CQU NewsPulse 校园新闻爬虫与智能聚合平台启动类。
 * 开启 Spring Scheduling 以支持定时增量抓取校园新闻。
 */
@SpringBootApplication
@EnableScheduling
public class NewsPulseApplication {

    public static void main(String[] args) {
        SpringApplication.run(NewsPulseApplication.class, args);
    }
}
