package com.cqu.gradeboot.security;

import com.cqu.gradeboot.common.BizException;
import com.cqu.gradeboot.common.ErrorCode;

/**
 * 当前登录用户上下文（ThreadLocal，M2.1）。
 *
 * <p>由 {@link JwtAuthInterceptor} 在 preHandle 中写入（uid 解析成功后
 * 加载 {@link LoginUser} 权限快照），业务代码（Controller/Service/切面/拦截器）
 * 通过 {@link #getRequired()} 取当前身份做鉴权与数据权限过滤。</p>
 *
 * <p><strong>附录A 坑 4（安全事故级）</strong>：Tomcat 工作线程池会复用线程，
 * {@code JwtAuthInterceptor.afterCompletion} 中必须调用 {@link #clear()} 移除
 * ThreadLocal，否则上一个用户的身份会"泄漏"给复用同一线程的下一个请求
 * ——例如匿名请求拿到上一个已登录用户的权限。清理动作已固定写在
 * JwtAuthInterceptor.afterCompletion，任何后续改造不得移除该调用。</p>
 *
 * <p><strong>SSE 异步路径的清理变体（坑 4 的长连接形态，M7）</strong>：
 * SSE 流是异步长连接，{@code afterCompletion} 会延迟到连接关闭才执行
 * （Spring 异步语义），等不起——故 {@code NotificationController.stream}
 * 在注册进 SsePushService 后<strong>立即显式</strong>调用 {@link #clear()}，
 * 防 ThreadLocal 在工作线程归还 Tomcat 池后长期滞留造成身份串用。该调用
 * 与 afterCompletion 的清理并存不冲突（clear 幂等，remove 未设置值也安全）。</p>
 *
 * @author 20240395严浩睿
 */
public final class UserContext {

    /** ThreadLocal 持有当前请求的登录用户快照（null 表示匿名） */
    private static final ThreadLocal<LoginUser> HOLDER = new ThreadLocal<>();

    /**
     * 工具类禁止实例化。
     */
    private UserContext() {
    }

    /**
     * 写入当前登录用户快照（仅由 JwtAuthInterceptor.preHandle 调用）。
     *
     * @param user 登录用户权限快照
     */
    public static void set(LoginUser user) {
        HOLDER.set(user);
    }

    /**
     * 读取当前登录用户快照（匿名时返回 null，供可选登录场景使用）。
     *
     * @return 登录用户快照；未登录为 null
     */
    public static LoginUser get() {
        return HOLDER.get();
    }

    /**
     * 读取当前登录用户快照，未登录直接抛 401 业务异常。
     *
     * <p>必须登录的接口（数据权限过滤、@RequiresPermission 切面等）一律用本方法，
     * 让"未登录"与"无权限"两种失败语义明确区分。</p>
     *
     * @return 登录用户快照（非 null）
     * @throws BizException 未登录时抛 UNAUTHORIZED(401)
     */
    public static LoginUser getRequired() {
        LoginUser user = HOLDER.get();
        if (user == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        return user;
    }

    /**
     * 清除 ThreadLocal（仅由 JwtAuthInterceptor.afterCompletion 调用）。
     *
     * <p>见类 Javadoc 坑 4 说明：线程池复用场景下不清理会造成身份泄漏。</p>
     */
    public static void clear() {
        HOLDER.remove();
    }
}
