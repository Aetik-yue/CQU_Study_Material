package com.cqu.gradeboot.config;

import com.cqu.gradeboot.common.ErrorCode;
import com.cqu.gradeboot.common.Result;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 未知 API 路径兜底控制器（catch-all，M2.1）。
 *
 * <p>语义：/api/** 下没有被任何真实控制器命中的路径落进本兜底，返回 404 Result JSON
 * ——保证"未知 API 路径"也先经过整条拦截链（JwtAuth 401 / Permission 403）后才
 * 对管理员暴露 404，前端请求层拿到的永远是统一返回体而非 HTML 错误页。</p>
 *
 * <p>原理：Spring MVC 最具体模式优先（pattern specificity）——真实控制器
 * （如 /api/ping、/api/auth/me）的映射比 /api/** 更具体，存在时不命中本兜底；
 * 对路径存在但方法不符的请求，Spring 的 partial-match 判定优先抛 405
 * （GlobalExceptionHandler 已有 handler）。若真实控制器尚未开发（M3-M7 渐进交付），
 * 该路径在 URL 级权限校验通过后由本兜底返回 404 JSON（冒烟脚本断言口径）。</p>
 *
 * @author 20240395严浩睿
 */
@Hidden
@RestController
public class ApiNotFoundController {

    /** 日志记录器 */
    private static final Logger log = LoggerFactory.getLogger(ApiNotFoundController.class);

    /**
     * /api/** 兜底：未命中任何真实控制器映射时返回 404 Result JSON。
     *
     * <p>log.debug 级别（访问不存在路径属常态，不打 error 刷屏）。</p>
     *
     * @param request 当前请求（用于日志定位路径与方法）
     * @return 404 响应体
     */
    @RequestMapping("/api/**")
    public ResponseEntity<Result<Void>> apiNotFound(HttpServletRequest request) {
        log.debug("unknown api path: {} {}", request.getMethod(), request.getRequestURI());
        return ResponseEntity.status(ErrorCode.NOT_FOUND.getCode())
                .body(Result.fail(ErrorCode.NOT_FOUND));
    }
}
