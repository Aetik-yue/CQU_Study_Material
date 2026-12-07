package com.cqu.webgrade.config;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * URL → 权限码 权威映射表（编译期常量，PermissionFilter 的判定依据）。
 * <p>
 * 三级控制的第二级：URL 级鉴权。规则：最长前缀优先；未命中的路径
 * （如 /dashboard、/profile、/notifications）仅需登录即可访问。
 * 动态菜单（第一级）与按钮渲染（第三级）分别由 MENU 权限与 JSP hasPermission 完成。
 */
public final class UrlPermissionMap {

    /** 前缀 → 满足任一权限码即放行（数组支持"或"语义） */
    private static final Map<String, String[]> RULES = new LinkedHashMap<>();

    static {
        // 业务管理（ADMIN）
        RULES.put("/students", new String[]{"student:list"});
        RULES.put("/teachers", new String[]{"teacher:list"});
        RULES.put("/courses", new String[]{"course:list"});
        RULES.put("/classes", new String[]{"class:list", "select:list"});
        // 成绩中心（TEACHER）
        RULES.put("/scores/import", new String[]{"score:import"});
        RULES.put("/scores", new String[]{"score:list"});
        RULES.put("/stats", new String[]{"stats:view"});
        RULES.put("/warnings", new String[]{"warn:view"});
        // 我的事务（STUDENT）
        RULES.put("/my/scores", new String[]{"my:score"});
        RULES.put("/selects", new String[]{"select:list", "my:select"});
        // 系统管理（ADMIN）
        RULES.put("/admin/users", new String[]{"rbac:user"});
        RULES.put("/admin/roles", new String[]{"rbac:role"});
        RULES.put("/admin/permissions", new String[]{"rbac:perm"});
        RULES.put("/admin/resources", new String[]{"rbac:res"});
        RULES.put("/admin/audit", new String[]{"rbac:audit"});
        RULES.put("/admin/tasks", new String[]{"rbac:task"});
        RULES.put("/admin/metrics", new String[]{"rbac:metrics"});
    }

    private UrlPermissionMap() {}

    /**
     * 解析请求路径（已去上下文）所需权限码。
     *
     * @return 满足任一即可的权限码数组；null 表示仅需登录
     */
    public static String[] resolve(String path) {
        if (path == null) {
            return null;
        }
        String p = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
        // 最长前缀优先（/scores/import 先于 /scores）
        String best = null;
        for (String prefix : RULES.keySet()) {
            if (p.equals(prefix) || p.startsWith(prefix + "/")
                    || (prefix.equals("/selects") && p.equals("/selects"))) {
                if (best == null || prefix.length() > best.length()) {
                    best = prefix;
                }
            }
        }
        return best == null ? null : RULES.get(best);
    }
}
