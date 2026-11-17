package com.cqu.gradeboot.security;

import java.util.Set;

/**
 * accessToken 解析载荷（不可变，M2.1）。
 *
 * <p>{@link JwtTokenProvider#parse(String)} 校验签名与有效期成功后，
 * 从 claims 中提取 uid / uname / roles 组装为本对象；
 * 解析失败（篡改/过期/格式非法）直接抛 {@link com.cqu.gradeboot.common.BizException}，
 * 不会返回半初始化的载荷。</p>
 *
 * <p>评审整改 A9：当前调用方（JwtAuthInterceptor.parseUid）仅消费 userId，
 * getUsername/getRoles 两个未被消费的 getter 已删除（避免无消费的 API 面）；
 * username/roles 字段保留——载荷完整语义由 parse 填充，供后续调试断点与
 * M7 SSE 扩展使用，不构成死代码（parse 仍填充）。</p>
 *
 * @author 20240395严浩睿
 */
public final class TokenPayload {

    /** 用户 id（claim uid） */
    private final long userId;

    /** 登录名（claim uname，与 subject 一致） */
    private final String username;

    /** 角色码集合（claim roles，快照自签发时刻） */
    private final Set<String> roles;

    /**
     * 构造不可变载荷。
     *
     * @param userId   用户 id
     * @param username 登录名
     * @param roles    角色码集合（调用方保证非 null，建议为不可变集合）
     */
    public TokenPayload(long userId, String username, Set<String> roles) {
        this.userId = userId;
        this.username = username;
        this.roles = roles;
    }

    /**
     * 获取用户 id。
     *
     * @return 用户 id
     */
    public long getUserId() {
        return userId;
    }
}
