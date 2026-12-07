package com.cqu.gradecloud.api.support;

import com.cqu.gradecloud.security.LoginUser;

/**
 * 本地用户权限快照解析接口（由 {@code gradecloud-auth} 实现，避免 auth 自调 Feign）。
 *
 * @author 20240395严浩睿
 */
public interface LocalUserAuthResolver {
    LoginUser loadLoginUser(Long userId);
}
