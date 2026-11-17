package com.cqu.gradeboot.security;

import com.cqu.gradeboot.common.BizException;
import com.cqu.gradeboot.common.ErrorCode;
import com.cqu.gradeboot.event.AuditPublisher;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

/**
 * 操作级鉴权切面（Spring AOP，三级鉴权第三级，M2.1）。
 *
 * <p>织入所有标注 {@link RequiresPermission} 的方法：从 {@link UserContext}
 * 取当前 {@link LoginUser}，不含所需权限码则发布鉴权失败审计事件
 * （module=authz、operation=权限码、result=0）并抛 403 业务异常；
 * 未登录由 {@code UserContext.getRequired()} 抛 401。</p>
 *
 * <p>对位实验二自研 JDK 动态代理的鉴权切面：声明式注解 + 统一织入，
 * 业务方法零侵入。注意同类内部自调用不走代理（AOP 通用约束），
 * 需要鉴权的方法必须由外部调用方进入。</p>
 *
 * @author 20240395严浩睿
 */
@Aspect
@Component
public class PermissionAspect {

    /** 审计事件发布器（鉴权失败留痕） */
    private final AuditPublisher auditPublisher;

    /**
     * 构造注入。
     *
     * @param auditPublisher 审计事件发布器
     */
    public PermissionAspect(AuditPublisher auditPublisher) {
        this.auditPublisher = auditPublisher;
    }

    /**
     * 环绕通知：校验 @RequiresPermission 声明的权限码。
     *
     * <p>参数按注解名绑定（{@code @annotation(requiresPermission)}），
     * 无需反射读取方法注解。</p>
     *
     * @param joinPoint          连接点（目标方法）
     * @param requiresPermission 方法上的鉴权注解
     * @return 目标方法返回值（有权限时放行）
     * @throws Throwable 目标方法原样抛出的异常
     * @throws BizException 未登录 401；无权限 403（并发审计事件后抛出）
     */
    @Around("@annotation(requiresPermission)")
    public Object checkPermission(ProceedingJoinPoint joinPoint, RequiresPermission requiresPermission)
            throws Throwable {
        long begin = System.nanoTime(); // 鉴权失败审计真实耗时起点（评审整改 A9）
        String code = requiresPermission.value();
        LoginUser user = UserContext.getRequired(); // 未登录 -> 401
        if (!user.hasPermission(code)) {
            // 鉴权失败留痕：module=authz、operation=权限码、result=0，耗时以实际计时替代 0L
            auditPublisher.publishFail("authz", code,
                    joinPoint.getSignature().toShortString(), "permission denied: " + code,
                    (System.nanoTime() - begin) / 1_000_000L);
            throw new BizException(ErrorCode.FORBIDDEN, "没有操作权限：" + code);
        }
        return joinPoint.proceed();
    }
}
