package com.cqu.gradeboot.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Contact;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import org.springdoc.core.models.GroupedOpenApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI 文档配置（M8 收口：springdoc 收口 + Bearer JWT 安全方案 + 分组）。
 *
 * <p>职责三件：</p>
 * <ol>
 *   <li><strong>文档元信息</strong>：标题"学生成绩管理系统 API"、版本 1.0.0、
 *       描述（技术栈一句话）+ 作者"20240395 严浩睿"——报告"接口设计"章节
 *       的 Swagger 截图素材；</li>
 *   <li><strong>Bearer JWT 安全方案</strong>（{@code @SecurityScheme} 注解 +
 *       全局 {@code SecurityRequirement}）：Swagger UI 右上角出现 Authorize
 *       按钮，粘贴登录接口返回的 accessToken 即可<strong>带 token 直接调
 *       受保护接口</strong>（不必先用 curl 登录再手工拼 header）——演示与
 *       联调效率的关键收口；</li>
 *   <li><strong>接口分组</strong>（{@link GroupedOpenApi}）：rbac / biz /
 *       score / stats / warn / notify / auth / dashboard / profile / task
 *       十组，与各 Controller 的 {@code @Tag} 同名对应，Swagger UI 顶部
 *       下拉按域过滤，避免 60+ 端点平铺。</li>
 * </ol>
 *
 * <p><strong>文档访问权限口径</strong>（评审整改 A4 + 坑 10）：文档路径
 * （/v3/api-docs*、/swagger-ui*）在 PermissionInterceptor.RULES 中登记为
 * {@code rbac:metrics}（仅 ADMIN）——文档是接口攻击面的完整地图，生产必须
 * 与管理端同权限保护；SpaForwardController 的 SPA fallback 已排除这些前缀。
 * 演示时先以 admin 登录，浏览器再访问 /swagger-ui.html 即可。</p>
 *
 * <p><strong>生产关闭口径</strong>（附录A 坑 17）：演示 jar 保持文档开启
 * （本类默认启用）；生产 profile 通过
 * {@code springdoc.api-docs.enabled=false} 关闭（见 application.yml 注释），
 * "文档即契约"的完整口径在生产形态转为外置契约文件。</p>
 *
 * @author 20240395严浩睿
 */
@Configuration
@OpenAPIDefinition(
        info = @Info(
                title = "学生成绩管理系统 API",
                version = "1.0.0",
                description = "基于 SpringBoot 3.5 + MyBatis-Plus + JWT 双 token + Vue3 SPA "
                        + "的前后端分离学生成绩管理系统。三级鉴权（JWT 认证 → URL 级权限 → "
                        + "方法级权限注解），统一响应信封 {code, message, data}；"
                        + "受保护接口请在右上角 Authorize 填入登录获取的 accessToken。",
                contact = @Contact(name = "20240395 严浩睿")
        )
)
@SecurityScheme(
        name = "bearerAuth",
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT",
        description = "JWT accessToken（POST /api/auth/login 返回的 accessToken 字段，"
                + "不含 Bearer 前缀，Swagger UI 会自动补全）"
)
public class OpenApiConfig {

    /**
     * OpenAPI 装配：文档元信息 + 全局 Bearer JWT 安全要求。
     *
     * <p>与类注解 {@code @OpenAPIDefinition}（元信息）与
     * {@code @SecurityScheme}（方案定义）分工：注解负责"声明"，
     * 本 Bean 负责把安全方案<strong>全局应用到全部操作</strong>
     * （{@code addSecurityItem}）——两步缺一不可，否则 UI 有 Authorize
     * 按钮但请求不带锁标识。</p>
     *
     * @return OpenAPI 实例
     */
    @Bean
    public OpenAPI gradebootOpenApi() {
        return new OpenAPI()
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }

    /**
     * 分组：RBAC 管理（用户/角色/权限/资源/审计）。
     *
     * @return 分组定义
     */
    @Bean
    public GroupedOpenApi rbacGroup() {
        return group("rbac", "/api/rbac/**");
    }

    /**
     * 分组：业务名册（学生/教师/课程/教学班/选课）。
     *
     * @return 分组定义
     */
    @Bean
    public GroupedOpenApi bizGroup() {
        return group("biz", "/api/students/**", "/api/teachers/**",
                "/api/courses/**", "/api/classes/**", "/api/selects/**");
    }

    /**
     * 分组：成绩中心（录入/生成/发布/导出/导入 + 教师端班级排名）。
     *
     * @return 分组定义
     */
    @Bean
    public GroupedOpenApi scoreGroup() {
        return group("score", "/api/scores/**", "/api/classes/*/scores",
                "/api/rank/class/**");
    }

    /**
     * 分组：成绩分析统计（班级统计/雷达/大屏）。
     *
     * @return 分组定义
     */
    @Bean
    public GroupedOpenApi statsGroup() {
        return group("stats", "/api/stats/**");
    }

    /**
     * 分组：学业预警（管理端列表/处理 + 学生本人预警）。
     *
     * @return 分组定义
     */
    @Bean
    public GroupedOpenApi warnGroup() {
        return group("warn", "/api/warnings/**", "/api/my/warnings");
    }

    /**
     * 分组：通知中心（列表/未读数/已读/SSE 流）。
     *
     * @return 分组定义
     */
    @Bean
    public GroupedOpenApi notifyGroup() {
        return group("notify", "/api/notifications/**");
    }

    /**
     * 分组：认证（登录/刷新/登出/me/验证码/SSE 短 token）。
     *
     * @return 分组定义
     */
    @Bean
    public GroupedOpenApi authGroup() {
        return group("auth", "/api/auth/**");
    }

    /**
     * 分组：仪表盘（按角色裁剪的统计卡片）。
     *
     * @return 分组定义
     */
    @Bean
    public GroupedOpenApi dashboardGroup() {
        return group("dashboard", "/api/dashboard/**");
    }

    /**
     * 分组：个人中心与学生端"我的"数据（资料/改密 + 我的成绩/GPA 名次/本人雷达）。
     *
     * @return 分组定义
     */
    @Bean
    public GroupedOpenApi profileGroup() {
        return group("profile", "/api/profile/**", "/api/my/**", "/api/rank/gpa");
    }

    /**
     * 分组：异步任务查询（任务列表/详情/取消）。
     *
     * @return 分组定义
     */
    @Bean
    public GroupedOpenApi taskGroup() {
        return group("task", "/api/tasks/**");
    }

    /**
     * 构造分组的便捷工厂（十组共用，路径模式数组）。
     *
     * @param name    组名（与 Controller @Tag 同名，UI 下拉标识）
     * @param paths   该组的路径匹配模式（Ant 风格）
     * @return 分组定义
     */
    private static GroupedOpenApi group(String name, String... paths) {
        return GroupedOpenApi.builder().group(name).pathsToMatch(paths).build();
    }
}
