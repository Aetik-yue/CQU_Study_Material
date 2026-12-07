package com.cqu.webgrade.service;

/**
 * MenuService 缓存失效的公开入口（供管理页调用，避免暴露内部实现）。
 */
public final class MenuServiceAccessor {

    private MenuServiceAccessor() {}

    public static void evict() {
        com.cqu.webgrade.service.MenuService.forMenuEvict().evict();
    }
}
