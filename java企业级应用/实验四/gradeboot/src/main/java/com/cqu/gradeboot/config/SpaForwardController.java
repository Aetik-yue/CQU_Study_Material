package com.cqu.gradeboot.config;

import com.cqu.gradeboot.common.ErrorCode;
import com.cqu.gradeboot.common.Result;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

/**
 * SPA fallback 转发控制器（生产形态 A：单 jar 同源服务 SPA + API，M2.1）。
 *
 * <p>前端 Vue Router 使用 history 模式：刷新 /login、/dashboard 等前端路由时，
 * 服务器并无该路径的真实资源，需 forward 到 /index.html 交给前端路由接管
 * ——否则 jar 同源下刷新即 404（附录A 坑 10 / 回归 R10）。</p>
 *
 * <p>三层防误伤：</p>
 * <ol>
 *   <li>路由正则 {@code [^.]*} 排除带点段：/assets/index-xxx.js、/swagger-ui/index.html
 *       等静态资源（文件名都带扩展名）不进 forward，仍由静态资源处理器托管；</li>
 *   <li>保留前缀（/api、/actuator、/v3、/swagger-ui）显式排除：这些路径即使
 *       与 SPA 模式发生 pattern 竞争（AntPathComparator 下多段变量模式可能胜出），
 *       也在方法内直接返回 404 Result JSON，保证未知 API 路径不走 index.html
 *       （HTML 响应会误导前端排障）；</li>
 *   <li>拦截器先于本控制器执行：/api、/actuator 下的未知路径未登录已 401、
 *       越权 403，管理员才会拿到这里的 404。</li>
 * </ol>
 *
 * @author 20240395严浩睿
 */
@Hidden
@Controller
public class SpaForwardController {

    /** 保留前缀：绝不 forward 到 SPA 的路径（API 与文档/监控域） */
    private static final List<String> RESERVED_PREFIXES =
            List.of("/api", "/actuator", "/v3", "/swagger-ui");

    /**
     * 1-3 段无点路径统一 forward 到 /index.html（SPA history 路由 fallback）。
     *
     * <p>三段封顶：前端动态路由最深三级（/stats/radar/{id} 类）；带点路径
     * （静态资源）不匹配本方法（正则 [^.]*），由静态资源处理器处理。</p>
     *
     * @param request 当前请求（保留前缀检查用）
     * @return 保留前缀命中时返回 404 JSON；否则 forward index.html
     */
    @GetMapping({"/{p1:[^.]*}",
            "/{p1:[^.]*}/{p2:[^.]*}",
            "/{p1:[^.]*}/{p2:[^.]*}/{p3:[^.]*}"})
    public Object forwardSpa(HttpServletRequest request) {
        String uri = request.getRequestURI();
        for (String prefix : RESERVED_PREFIXES) {
            if (uri.equals(prefix) || uri.startsWith(prefix + "/")) {
                // 理论上已被 ApiNotFoundController/actuator mapping 接管；
                // 防正则竞争兜底：保留域一律 JSON 404，绝不回 SPA 页面
                return ResponseEntity.status(ErrorCode.NOT_FOUND.getCode())
                        .body(Result.fail(ErrorCode.NOT_FOUND));
            }
        }
        return "forward:/index.html";
    }
}
