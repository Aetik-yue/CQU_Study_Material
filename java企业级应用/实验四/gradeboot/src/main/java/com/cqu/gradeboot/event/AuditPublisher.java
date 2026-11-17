package com.cqu.gradeboot.event;

import com.cqu.gradeboot.security.LoginUser;
import com.cqu.gradeboot.security.UserContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 审计事件发布器（对 ApplicationEventPublisher 的薄封装，M2.1）。
 *
 * <p>收口点：业务代码统一经本类发布 {@link AuditEvent}，不直接持有
 * ApplicationEventPublisher，便于统一埋点口径与后续切换发布策略（如加队列缓冲）。</p>
 *
 * <p><strong>附录A 坑 27：publish 必须 try-catch 兜底</strong>——发布动作本身
 * 出现任何异常（事件多播器拒绝/监听器同步提交失败等）只 log.warn 不外抛，
 * 审计永不拖垮业务主流程；线程池侧的 CallerRunsPolicy（AsyncConfig）负责
 * 洪峰降级，本方法兜"发布即失败"的最后一道。</p>
 *
 * <p>便捷口径：{@link #publishSuccess(String, String, String, long)} /
 * {@link #publishFail(String, String, String, String, long)} 自动填充
 * {@link UserContext} 当前身份（未登录容错为 null）与 {@link #currentIp()}，
 * 供拦截器/切面/Service 简化埋点；需要自定义身份（如登录失败 username 为 null、
 * userId 未知的场景）仍走 {@link #publish(AuditEvent)} 全参数工厂。</p>
 *
 * @author 20240395严浩睿
 */
@Component
public class AuditPublisher {

    /** 日志记录器（发布失败仅告警，审计永不拖垮业务） */
    private static final Logger log = LoggerFactory.getLogger(AuditPublisher.class);

    /** Spring 事件发布器 */
    private final ApplicationEventPublisher publisher;

    /**
     * 是否信任 {@code X-Forwarded-For} 头（gradeboot.audit.trust-xff，默认 false）。
     *
     * <p>false（默认）：审计 IP 直接取 {@code getRemoteAddr()}，忽略 XFF——XFF 是
     * 请求头，直连形态下客户端可任意伪造，采信会把伪造值写进审计 IP 污染追溯；</p>
     *
     * <p>true：取 XFF 第一个非空段（代理链记录的最初客户端 IP）。
     * <strong>仅在部署于可信反向代理之后才可置 true</strong>——此时 XFF 由可信代理
     * 追加/清洗，首段才可信；生产形态 A（单 jar 同源直连）必须保持 false。</p>
     */
    @Value("${gradeboot.audit.trust-xff:false}")
    private boolean trustXff;

    /**
     * 构造注入。
     *
     * @param publisher Spring 事件发布器
     */
    public AuditPublisher(ApplicationEventPublisher publisher) {
        this.publisher = publisher;
    }

    /**
     * 发布审计事件（监听端 @Async 异步落库，本方法立即返回，不阻塞业务）。
     *
     * <p>任何发布异常仅 log.warn 后吞掉——审计是旁路，业务主流程优先
     * （附录A 坑 27：审计洪峰/发布失败绝不允许打穿业务）。</p>
     *
     * @param event 审计事件
     */
    public void publish(AuditEvent event) {
        try {
            publisher.publishEvent(event);
        } catch (Exception e) {
            // 审计永不拖垮业务：发布失败只告警留排查线索，不向业务调用方外抛
            log.warn("[audit] publish event failed (module={} operation={}): {}",
                    event == null ? "?" : event.getModule(),
                    event == null ? "?" : event.getOperation(), e.getMessage());
        }
    }

    /**
     * 计时起点工具（评审整改 B5：审计计时样板收口）。
     *
     * <p>调用方写法统一为两行样板：</p>
     * <pre>{@code
     *   long begin = AuditPublisher.nowNanos();
     *   // ... 业务逻辑 ...
     *   auditPublisher.publishSuccess(module, op, target, begin);
     * }</pre>
     *
     * @return 当前 {@link System#nanoTime()} 计时值
     */
    public static long nowNanos() {
        return System.nanoTime();
    }

    /**
     * 成功事件便捷发布：自动填充当前 UserContext 身份（未登录容错为 null）与
     * {@link #currentIp()}，适用于已登录用户的业务成功埋点。
     *
     * <p>第 4 参数口径（评审整改 B5）：传 {@link #nowNanos()} 取到的<strong>计时起点
     * beginNanos</strong>，毫秒耗时由本方法内部计算——调用方不再各自维护
     * elapsedMs 私有方法与手算样板。</p>
     *
     * @param module     业务模块（auth / authz / score / rbac / biz ...）
     * @param operation  操作名
     * @param target     操作对象标识
     * @param beginNanos 计时起点（{@link #nowNanos()} 的返回值）
     */
    public void publishSuccess(String module, String operation, String target, long beginNanos) {
        long durationMs = (System.nanoTime() - beginNanos) / 1_000_000L;
        LoginUser user = UserContext.get(); // 未登录容错：匿名成功事件 userId/username 为 null
        publish(AuditEvent.success(user == null ? null : user.getUserId(),
                user == null ? null : user.getUsername(),
                module, operation, target, currentIp(), durationMs));
    }

    /**
     * 失败事件便捷发布：自动填充当前 UserContext 身份（未登录容错为 null）与
     * {@link #currentIp()}，适用于鉴权失败等已进入请求链路的失败埋点。
     *
     * @param module     业务模块
     * @param operation  操作名
     * @param target     操作对象标识
     * @param errorMsg   失败原因摘要（失败事件必须带原因，便于审计检索）
     * @param durationMs 操作耗时毫秒（无统计场景传 0）
     */
    public void publishFail(String module, String operation, String target,
                            String errorMsg, long durationMs) {
        LoginUser user = UserContext.get(); // 未登录容错：匿名失败事件 userId/username 为 null
        publish(AuditEvent.fail(user == null ? null : user.getUserId(),
                user == null ? null : user.getUsername(),
                module, operation, target, errorMsg, currentIp(), durationMs));
    }

    /**
     * 解析当前请求的客户端 IP（无请求上下文时返回空串）。
     *
     * <p>取值口径（防伪造，评审整改第 2 轮 #1，与 {@link #trustXff} 配置严格一致）：</p>
     * <ul>
     *   <li>{@code gradeboot.audit.trust-xff=false}（默认）：<strong>忽略</strong>
     *       {@code X-Forwarded-For} 头，直接取 {@code getRemoteAddr()}——TCP 层真实
     *       对端地址，客户端无法伪造。XFF 是普通请求头，直连形态下可被客户端任意
     *       伪造，默认采信会让伪造值污染审计 IP 追溯；</li>
     *   <li>{@code gradeboot.audit.trust-xff=true}：取 XFF 的<strong>第一个非空段</strong>
     *       （形如 "client, proxy1, proxy2"，首段是代理链上记录的最初客户端 IP），
     *       XFF 缺失/全空白时回退 {@code getRemoteAddr()}。<strong>仅在可信反向代理
     *       之后部署时才可置 true</strong>（可信代理会追加/清洗该头，首段才可信）。</li>
     * </ul>
     *
     * <p>供拦截器/切面/Service 在组装审计事件时统一取 IP（调用方经容器注入本类
     * 实例后调用）；在非 Web 线程（@Async 等）调用时静默返回 ""，不抛异常。</p>
     *
     * @return 客户端 IP；无法解析时为空串
     */
    public String currentIp() {
        try {
            ServletRequestAttributes attrs =
                    (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
            if (!trustXff) {
                // 默认不信任 XFF：请求头可被客户端伪造，审计 IP 只认 TCP 层真实对端地址
                return attrs.getRequest().getRemoteAddr();
            }
            String forwarded = attrs.getRequest().getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                // XFF 形如 "client, proxy1, proxy2"：取第一个非空段并裁剪空白
                for (String segment : forwarded.split(",")) {
                    if (!segment.isBlank()) {
                        return segment.trim();
                    }
                }
            }
            // 可信代理未注入该头（XFF 缺失/全空白）时回退 getRemoteAddr
            return attrs.getRequest().getRemoteAddr();
        } catch (IllegalStateException e) {
            // 无请求上下文（如异步线程内发布事件）
            return "";
        }
    }
}
