package com.cqu.gradecloud.security;

import java.util.Collections;
import java.util.Set;

/**
 * 登录用户权限快照（不可变，M2.1）。
 *
 * <p>由 {@link com.cqu.gradecloud.support.AuthorizationFacade} 聚合
 * sys_user_role &rarr; sys_role（含 parent_id 角色继承链）&rarr; sys_role_permission
 * &rarr; sys_permission 生成，并整体存入 userPerms 缓存与 {@link UserContext}（ThreadLocal）。</p>
 *
 * <p>全字段 final：快照一经生成不再变化；角色/权限变更后由
 * AuthorizationFacade 的 @CacheEvict 让缓存失效、下一个请求重新聚合
 * （缓存失效收口在 support 层，附录A 坑 7）。</p>
 *
 * @author 20240395严浩睿
 */
public final class LoginUser {

    /** 用户 id（sys_user.id） */
    private final Long userId;

    /** 登录名 */
    private final String username;

    /** 角色码集合（含角色继承链上的启用角色，如 ADMIN/TEACHER/STUDENT） */
    private final Set<String> roles;

    /** 权限码集合（MENU 路由码 + OP 操作码的并集，如 student:list） */
    private final Set<String> permissions;

    /** 数据权限范围：ALL 全部 / SELF 仅本人相关 / NONE 仅登录（角色链上取最宽，评审整改 A8 枚举化） */
    private final DataScope dataScope;

    /**
     * 构造不可变快照。
     *
     * @param userId      用户 id
     * @param username    登录名
     * @param roles       角色码集合（null 视为空集）
     * @param permissions 权限码集合（null 视为空集）
     * @param dataScope   数据权限范围枚举 ALL/SELF/NONE（评审整改 A8，不再接受裸字符串）
     */
    public LoginUser(Long userId, String username, Set<String> roles, Set<String> permissions, DataScope dataScope) {
        this.userId = userId;
        this.username = username;
        this.roles = roles == null ? Set.of() : Collections.unmodifiableSet(roles);
        this.permissions = permissions == null ? Set.of() : Collections.unmodifiableSet(permissions);
        this.dataScope = dataScope;
    }

    /**
     * 判断当前用户是否持有指定权限码。
     *
     * @param code 权限码（如 score:edit）
     * @return true 表示持有
     */
    public boolean hasPermission(String code) {
        return code != null && permissions.contains(code);
    }

    /**
     * 获取用户 id。
     *
     * @return 用户 id
     */
    public Long getUserId() {
        return userId;
    }

    /**
     * 获取登录名。
     *
     * @return 登录名
     */
    public String getUsername() {
        return username;
    }

    /**
     * 获取角色码集合。
     *
     * @return 不可变角色码集合
     */
    public Set<String> getRoles() {
        return roles;
    }

    /**
     * 获取权限码集合。
     *
     * @return 不可变权限码集合
     */
    public Set<String> getPermissions() {
        return permissions;
    }

    /**
     * 获取数据权限范围。
     *
     * @return 枚举 ALL / SELF / NONE（Jackson 序列化为枚举名字符串，前端契约不变）
     */
    public DataScope getDataScope() {
        return dataScope;
    }
}
