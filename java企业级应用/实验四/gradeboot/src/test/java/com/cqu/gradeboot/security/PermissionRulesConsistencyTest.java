package com.cqu.gradeboot.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.stereotype.Controller;
import org.springframework.util.ClassUtils;
import org.springframework.web.bind.annotation.RestController;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 权限双登记一致性守卫（M8 收口，附录A 坑 30 的机制化断言）。
 *
 * <p><strong>用途（为什么有这个测试）</strong>：三级鉴权的第一级
 * （URL 级）规则表收口在 {@link PermissionInterceptor#RULES}，第三级
 * （操作级）注解是 {@link RequiresPermission}——两者是"双登记"纪律：
 * 新端点必须<strong>两处同步</strong>（URL 规则 + 方法注解同码）。此前的
 * 纪律只能靠人工 review 保证，漏登记 URL 规则的端点会静默降级为
 * "登录即可"（规则表无命中即放行），是<strong>静默的安全回退</strong>。
 * 本测试把该纪律机制化：</p>
 * <ol>
 *   <li>反射扫描 {@code com.cqu.gradeboot} 包下全部 {@link RestController}
 *       的方法，收集 {@link RequiresPermission} 的权限码集合
 *       （码 → 声明位置清单，失败时报出全部漏网位置）；</li>
 *   <li>逐个断言：该码<strong>必须</strong>出现在
 *       {@link PermissionInterceptor} 规则表的码集合中（经包可见读取口
 *       {@link PermissionInterceptor#ruleCodesForConsistencyGuard()}），
 *       或落在显式豁免名单内；</li>
 *   <li>豁免名单（{@link #EXEMPT_CODES}）只允许登记"契约钉死的登录即可码"，
 *       且必须附注释说明理由——防止豁免名单被当成垃圾桶。</li>
 * </ol>
 *
 * <p><strong>反向兜底</strong>：规则表码集合必须非空且含全部关键域码
 * （score/rbac/notify/warn/my/stats/dashboard/profile/task），防规则表被
 * 误清空或误删后守卫"空转通过"。</p>
 *
 * <p>选型说明：本测试只做<strong>静态结构断言</strong>（注解 vs 规则表），
 * 不起 Spring 容器、不连数据库——用 Spring 的类路径扫描器
 * （{@code ClassPathScanningCandidateComponentProvider}）在测试类路径上
 * 直接完成，毫秒级；与 MockMvc 集成测试（运行时鉴权链）形成互补：
 * 前者保"登记完整性"，后者保"行为正确性"。</p>
 *
 * @author 20240395严浩睿
 */
class PermissionRulesConsistencyTest {

    /**
     * 显式豁免名单：契约钉死的"登录即可"权限码。
     *
     * <p>口径：这些码允许不出现在 URL 规则表中——对应端点的设计意图就是
     * "登录即可访问"（细粒度由 Service 本人强制保证），URL 级不设规则。
     * <strong>新增豁免必须附注释说明业务理由</strong>，评审时可逐条追问；
     * 当前为空——全部在役 Controller 注解码均已在 URL 规则表双登记
     * （含 NotificationController 的 notify:view、ProfileController 的
     * profile:view 等"登录即可语义"端点也显式挂了规则，纪律从严）。</p>
     */
    private static final Set<String> EXEMPT_CODES = Set.of();

    /** 根包（组件扫描起点） */
    private static final String BASE_PACKAGE = "com.cqu.gradeboot";

    /**
     * 核心断言：全部 Controller 的 @RequiresPermission 码都能在 RULES 找到
     * 对应 URL 规则（或显式豁免）——漏登记 URL 规则的端点此例即红。
     */
    @Test
    @DisplayName("坑30 双登记纪律：全部 @RequiresPermission 码均在 URL 规则表登记（或豁免）")
    void everyAnnotationCodeIsRegisteredInUrlRules() {
        Map<String, List<String>> codeToLocations = scanControllerAnnotationCodes();
        Set<String> ruleCodes = PermissionInterceptor.ruleCodesForConsistencyGuard();

        // 扫描本身必须有效（防包名写错导致"空转通过"）
        assertFalse(codeToLocations.isEmpty(), "必须扫描到 @RequiresPermission 注解码");

        List<String> violations = new ArrayList<>();
        for (Map.Entry<String, List<String>> entry : codeToLocations.entrySet()) {
            String code = entry.getKey();
            if (EXEMPT_CODES.contains(code) || ruleCodes.contains(code)) {
                continue;
            }
            violations.add("权限码 " + code + " 未在 PermissionInterceptor.RULES 登记 URL 规则"
                    + "（双登记纪律，附录A 坑 30）；声明位置: " + entry.getValue());
        }
        assertTrue(violations.isEmpty(), "存在未双登记的权限码: " + violations);
    }

    /**
     * 反向兜底一：规则表码集合非空（防清空后守卫空转）。
     */
    @Test
    @DisplayName("规则表非空：RULES 码集合可读且覆盖关键域")
    void ruleTableIsNotEmptyAndCoversKeyDomains() {
        Set<String> ruleCodes = PermissionInterceptor.ruleCodesForConsistencyGuard();
        assertFalse(ruleCodes.isEmpty(), "RULES 码集合不能为空");

        // 关键域码必须全部在册（这些域删任何一本测试即红）
        List<String> required = List.of(
                "score:list", "score:edit", "score:generate", "score:publish", "score:import",
                "student:list", "teacher:list", "course:list", "class:list",
                "select:list", "select:select", "select:drop",
                "stats:view", "rank:view", "my:score",
                "warn:view", "warn:handle", "notify:view",
                "dashboard:view", "profile:view",
                "rbac:user", "rbac:role", "rbac:perm", "rbac:res", "rbac:audit",
                "rbac:task", "rbac:metrics");
        List<String> missing = new ArrayList<>();
        for (String code : required) {
            if (!ruleCodes.contains(code)) {
                missing.add(code);
            }
        }
        assertTrue(missing.isEmpty(), "RULES 缺失关键域权限码: " + missing);
    }

    /**
     * 反向兜底二：M7/M8 新增端点的双登记必须显式在册（防回归删规则）。
     *
     * <p>这些码是评审整改逐一登记过的"纪律证据"（坑 30 注释链），
     * 逐一点名断言，比只验集合非空更强。</p>
     */
    @Test
    @DisplayName("M7 新增端点双登记在册：notify/warn:handle/my:score/dashboard/profile/task")
    void m7EndpointsDoubleRegistered() {
        Map<String, List<String>> codeToLocations = scanControllerAnnotationCodes();
        // 这些码必须既有注解声明、又有 URL 规则（双侧都在）
        List<String> codes = List.of("notify:view", "warn:view", "warn:handle", "my:score",
                "dashboard:view", "profile:view", "rbac:task");
        List<String> problems = new ArrayList<>();
        for (String code : codes) {
            if (!codeToLocations.containsKey(code)) {
                problems.add(code + " 无任何 Controller 注解声明");
            }
            if (!PermissionInterceptor.ruleCodesForConsistencyGuard().contains(code)) {
                problems.add(code + " 无 URL 规则登记");
            }
        }
        assertTrue(problems.isEmpty(), "M7 新增端点双登记不完整: " + problems);
    }

    /**
     * 反射扫描全部 RestController 方法的 @RequiresPermission 注解码。
     *
     * <p>扫描范围：{@code com.cqu.gradeboot} 根包（含全部子包）；
     * 收集 {@code 权限码 -> 声明位置清单}（类名#方法名），失败时可读性优先。
     * 父类/接口方法不在扫描内（本工程注解一律直接声明在 Controller 方法上）。</p>
     *
     * @return 权限码 → 声明位置列表（保持插入序，失败信息稳定）
     */
    private Map<String, List<String>> scanControllerAnnotationCodes() {
        ClassPathScanningCandidateComponentProvider scanner =
                new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
        // @RestController 元注解含 @Controller，显式再加一道过滤防漏（双保险）
        scanner.addIncludeFilter(new AnnotationTypeFilter(Controller.class));

        Map<String, List<String>> codeToLocations = new LinkedHashMap<>();
        for (org.springframework.beans.factory.config.BeanDefinition definition :
                scanner.findCandidateComponents(BASE_PACKAGE)) {
            String className = definition.getBeanClassName();
            if (className == null) {
                continue;
            }
            Class<?> clazz = ClassUtils.resolveClassName(className, getClass().getClassLoader());
            for (Method method : clazz.getDeclaredMethods()) {
                RequiresPermission annotation = method.getAnnotation(RequiresPermission.class);
                if (annotation == null) {
                    continue;
                }
                String code = annotation.value();
                codeToLocations.computeIfAbsent(code, k -> new ArrayList<>())
                        .add(clazz.getSimpleName() + "#" + method.getName());
            }
        }
        return codeToLocations;
    }
}
