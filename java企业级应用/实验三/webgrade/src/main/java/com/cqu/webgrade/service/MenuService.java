package com.cqu.webgrade.service;

import com.cqu.webgrade.config.AppContext;
import com.cqu.webgrade.dao.PermissionDao;
import com.cqu.webgrade.domain.dto.LoginUser;
import com.cqu.webgrade.domain.entity.Permission;

import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 动态菜单服务：MENU 权限即菜单（特色 #1）。
 * <p>
 * 全量 MENU 权限树缓存在应用级；按登录用户权限码集合过滤后返回。
 * 管理员修改权限后可调用 {@link #evict()} 使缓存失效（菜单实时生效）。
 */
public class MenuService {

    private final PermissionDao permissionDao;

    /** 缓存版本号：evict 时 +1，读时比对 */
    private final AtomicLong version = new AtomicLong();
    private volatile long cachedVersion = -1;
    private volatile List<Permission> cachedTree;

    public MenuService(PermissionDao permissionDao) {
        this.permissionDao = permissionDao;
    }

    /** 取当前用户可见的菜单树（已按权限过滤；返回缓存树的按需拷贝——禁止改动共享缓存） */
    public List<Permission> menuTreeFor(LoginUser user) {
        List<Permission> tree = loadTree();
        Set<String> codes = user.getPermissionCodes();
        // 过滤：保留用户拥有权限码的 MENU 节点（父组保留以便 children 渲染判断）。
        // 修复菜单缓存污染（评审实证：admin→t001→s001 依次登录后，学生侧栏只剩“统计分析”）：
        // 此前直接对应用级 cachedTree 的 children 执行 removeIf——先登录的低权限用户会把
        // MENU 节点从共享缓存中永久剥掉，后续登录用户的菜单逐级缩水。现改为逐组新建
        // Permission 副本 + 新 children 列表返回，共享缓存全程只读。
        List<Permission> result = new java.util.ArrayList<>(tree.size());
        for (Permission group : tree) {
            List<Permission> visible = new java.util.ArrayList<>();
            for (Permission child : group.getChildren()) {
                if (codes.contains(child.getPermissionCode())) {
                    visible.add(child);
                }
            }
            if (visible.isEmpty()) {
                continue;   // 整组不可见则不返回（header 仅渲染非空组）
            }
            Permission copy = copyOf(group);
            copy.setChildren(visible);
            result.add(copy);
        }
        return result;
    }

    /** 组节点副本（字段逐一复制，children 由调用方另行赋值） */
    private static Permission copyOf(Permission src) {
        Permission p = new Permission();
        p.setId(src.getId());
        p.setPermissionName(src.getPermissionName());
        p.setPermissionCode(src.getPermissionCode());
        p.setPermissionType(src.getPermissionType());
        p.setParentId(src.getParentId());
        p.setResourceId(src.getResourceId());
        p.setPath(src.getPath());
        p.setIcon(src.getIcon());
        p.setSortOrder(src.getSortOrder());
        p.setStatus(src.getStatus());
        return p;
    }

    /** 加载缓存树 */
    private List<Permission> loadTree() {
        long v = version.get();
        if (v != cachedVersion || cachedTree == null) {
            synchronized (this) {
                if (v != cachedVersion || cachedTree == null) {
                    cachedTree = PermissionDao.buildTree(permissionDao.findMenus());
                    cachedVersion = v;
                }
            }
        }
        return cachedTree;
    }

    /** 缓存失效（权限变更后调用，下次读取重建） */
    public void evict() {
        version.incrementAndGet();
    }

    /** 便捷获取（Servlet 用） */
    public static List<Permission> forCurrent(LoginUser user) {
        return MenuHolder.INSTANCE.menuTreeFor(user);
    }

    /** 缓存失效入口（MenuServiceAccessor 调用） */
    public static MenuService forMenuEvict() {
        return MenuHolder.INSTANCE;
    }

    private static final class MenuHolder {
        static final MenuService INSTANCE =
                new MenuService(AppContext.get().permissionDao());
    }
}
