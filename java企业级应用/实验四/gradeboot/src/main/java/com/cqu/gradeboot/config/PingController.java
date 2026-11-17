package com.cqu.gradeboot.config;

import com.cqu.gradeboot.common.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 骨架健康探测接口（M0 验收用）。
 *
 * <p>用于验证：mvn 打包、内嵌 Tomcat 启动、统一返回体契约、
 * bat 启动脚本与冒烟测试链路是否全部打通。</p>
 *
 * @author 20240395严浩睿
 */
@RestController
public class PingController {

    /**
     * 健康探测：GET /api/ping。
     *
     * @return code=0 且 data 为 "gradeboot ok" 的成功响应
     */
    @GetMapping("/api/ping")
    public Result<String> ping() {
        return Result.ok("gradeboot ok");
    }
}
