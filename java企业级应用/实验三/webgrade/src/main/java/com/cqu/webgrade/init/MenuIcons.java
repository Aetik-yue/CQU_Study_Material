package com.cqu.webgrade.init;

import java.util.Map;

/**
 * 菜单图标映射（Tabler Icons 3.x webfont 类名）。
 * <p>
 * 两处使用：种子数据写入；AppContextListener 启动时幂等同步（老库生效）。
 */
public final class MenuIcons {

    private MenuIcons() {}

    private static final Map<String, String> MAP = Map.ofEntries(
            Map.entry("dashboard:view", "ti-dashboard"),
            Map.entry("student:list", "ti-users-group"),
            Map.entry("teacher:list", "ti-user-star"),
            Map.entry("course:list", "ti-book"),
            Map.entry("class:list", "ti-school"),
            Map.entry("score:list", "ti-edit"),
            Map.entry("stats:view", "ti-chart-pie"),
            Map.entry("warn:view", "ti-alert-triangle"),
            Map.entry("my:score", "ti-certificate"),
            Map.entry("my:select", "ti-list-check"),
            Map.entry("rbac:user", "ti-id-badge"),
            Map.entry("rbac:role", "ti-shield"),
            Map.entry("rbac:perm", "ti-key"),
            Map.entry("rbac:res", "ti-server"),
            Map.entry("rbac:audit", "ti-history"),
            Map.entry("rbac:task", "ti-loader-quarter"),
            Map.entry("rbac:metrics", "ti-activity")
    );

    /** 取图标类名，未登记返回默认 */
    public static String of(String permissionCode) {
        return MAP.getOrDefault(permissionCode, "ti-point");
    }

    public static Map<String, String> all() {
        return MAP;
    }
}
