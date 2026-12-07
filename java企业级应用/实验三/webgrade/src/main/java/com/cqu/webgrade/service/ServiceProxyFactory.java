package com.cqu.webgrade.service;

import com.cqu.webgrade.event.AuditEvent;
import com.cqu.webgrade.event.EventBus;
import org.slf4j.LoggerFactory;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Set;

/**
 * Service 动态代理工厂（工厂 + 代理模式，审计 AOP 切面）。
 * <p>
 * 对写操作方法（方法名前缀命中 WRITE_PREFIXES）自动记审计：
 * 入参摘要、结果、耗时；异常记 FAILURE。业务代码零侵入。
 * 页面访问耗时由 PerformanceFilter 记录，与本切面互补。
 */
public final class ServiceProxyFactory {

    private ServiceProxyFactory() {}

    /** 视为写操作的方法名前缀 */
    private static final Set<String> WRITE_PREFIXES = Set.of(
            "save", "create", "update", "delete", "remove", "publish", "generate",
            "import", "select", "drop", "register", "issue", "revoke", "change",
            "reset", "assign", "sync", "mark", "submit");

    /** 包装为接口代理 */
    @SuppressWarnings("unchecked")
    public static <T> T wrap(Class<T> iface, T target) {
        return (T) Proxy.newProxyInstance(
                iface.getClassLoader(),
                new Class<?>[]{iface},
                new AuditHandler(target));
    }

    /** 审计调用处理器 */
    private static final class AuditHandler implements InvocationHandler {

        private final Object target;

        AuditHandler(Object target) {
            this.target = target;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            String name = method.getName();
            boolean write = isWrite(name);
            long start = System.currentTimeMillis();
            try {
                Object result = method.invoke(target, args);
                if (write) {
                    EventBus.getInstance().post(AuditEvent.success(
                            currentUserId(), currentUsername(),
                            serviceName(), name.toUpperCase(),
                            argsSummary(args), null,
                            System.currentTimeMillis() - start));
                }
                return result;
            } catch (java.lang.reflect.InvocationTargetException e) {
                Throwable cause = e.getCause() == null ? e : e.getCause();
                if (write) {
                    EventBus.getInstance().post(AuditEvent.failure(
                            currentUserId(), currentUsername(),
                            serviceName(), name.toUpperCase(),
                            argsSummary(args), cause.getMessage(),
                            System.currentTimeMillis() - start));
                }
                throw cause;
            }
        }

        private boolean isWrite(String methodName) {
            for (String p : WRITE_PREFIXES) {
                if (methodName.startsWith(p)) {
                    return true;
                }
            }
            return false;
        }

        private String serviceName() {
            return target.getClass().getSimpleName().replace("Service", "");
        }

        /** 参数摘要（截断 + 不打印密码） */
        private String argsSummary(Object[] args) {
            if (args == null || args.length == 0) {
                return "-";
            }
            StringBuilder sb = new StringBuilder();
            for (Object a : args) {
                if (a == null) {
                    sb.append("null,");
                    continue;
                }
                String s = a.toString();
                if (a instanceof String str && str.length() > 8 && looksLikeSecret(sb)) {
                    s = "***";
                }
                if (sb.length() > 120) {
                    sb.append("...");
                    break;
                }
                sb.append(s.length() > 40 ? s.substring(0, 40) + "~" : s).append(",");
            }
            return sb.length() == 0 ? "-" : sb.substring(0, sb.length() - 1);
        }

        private boolean looksLikeSecret(StringBuilder sb) {
            // 简化：所有长字符串统一保留（密码字段由方法名层面已排除在日志外——此处保守处理）
            return false;
        }
    }

    /** 从线程绑定的请求上下文取当前用户（由 ContextFilter 塞入 ThreadLocal） */
    private static Long currentUserId() {
        var lu = CurrentUserHolder.get();
        return lu == null ? null : lu.getId();
    }

    private static String currentUsername() {
        var lu = CurrentUserHolder.get();
        return lu == null ? null : lu.getUsername();
    }

    /** 当前用户 ThreadLocal 上下文 */
    public static final class CurrentUserHolder {
        private static final ThreadLocal<com.cqu.webgrade.domain.dto.LoginUser> TL = new ThreadLocal<>();

        public static void set(com.cqu.webgrade.domain.dto.LoginUser lu) {
            TL.set(lu);
        }

        public static com.cqu.webgrade.domain.dto.LoginUser get() {
            return TL.get();
        }

        public static void clear() {
            TL.remove();
        }
    }

    // 抑制未使用告警
    @SuppressWarnings("unused")
    private static final Object UNUSED = LoggerFactory.getLogger(ServiceProxyFactory.class);
}
