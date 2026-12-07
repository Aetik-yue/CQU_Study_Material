package com.cqu.gradecloud.api.support;

import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.security.LoginUser;
import com.cqu.gradecloud.security.RequiresPermission;
import com.cqu.gradecloud.security.UserContext;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;

/**
 * 分布式微服务操作级注解鉴权切面（{@link RequiresPermission}）。
 *
 * @author 20240395严浩睿
 */
@Aspect
public class MicroservicePermissionAspect {

    @Around("@annotation(rp)")
    public Object checkMethod(ProceedingJoinPoint joinPoint, RequiresPermission rp) throws Throwable {
        return check(joinPoint, rp.value());
    }

    @Around("@within(rp) && !@annotation(com.cqu.gradecloud.security.RequiresPermission)")
    public Object checkClass(ProceedingJoinPoint joinPoint, RequiresPermission rp) throws Throwable {
        return check(joinPoint, rp.value());
    }

    private Object check(ProceedingJoinPoint joinPoint, String requiredCode) throws Throwable {
        LoginUser user = UserContext.getRequired();
        if (!user.hasPermission(requiredCode)) {
            throw new BizException(ErrorCode.FORBIDDEN, "缺少操作权限：" + requiredCode);
        }
        return joinPoint.proceed();
    }
}
