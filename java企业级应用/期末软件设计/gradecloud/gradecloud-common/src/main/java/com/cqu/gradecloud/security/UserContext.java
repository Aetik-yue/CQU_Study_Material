package com.cqu.gradecloud.security;

import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;

/**
 * 微服务请求级用户与全链路追踪上下文（基于 ThreadLocal）。
 *
 * <p>在拦截器 {@code afterCompletion} 中必须调用 {@link #clear()} 一并清理
 * 用户身份与 {@code traceId}，防止 Tomcat 工作线程池复用导致身份串用。</p>
 *
 * @author 20240395严浩睿
 */
public final class UserContext {

    private static final ThreadLocal<LoginUser> USER_HOLDER = new ThreadLocal<>();
    private static final ThreadLocal<String> TRACE_HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(LoginUser user) {
        USER_HOLDER.set(user);
    }

    public static LoginUser get() {
        return USER_HOLDER.get();
    }

    public static LoginUser getRequired() {
        LoginUser user = USER_HOLDER.get();
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        return user;
    }

    public static void setTraceId(String traceId) {
        TRACE_HOLDER.set(traceId);
    }

    public static String getTraceId() {
        return TRACE_HOLDER.get();
    }

    public static void clear() {
        USER_HOLDER.remove();
        TRACE_HOLDER.remove();
    }
}
