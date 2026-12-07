package com.cqu.gradecloud.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 操作级鉴权注解（三级鉴权的第三级：按钮/操作级，M2.1）。
 *
 * <p>标注在 Controller/Service 方法上，由 {@link PermissionAspect}（Spring AOP）
 * 在方法执行前校验 {@link UserContext} 中当前用户是否持有对应权限码，
 * 无权限发布鉴权失败审计事件并抛 403 业务异常。</p>
 *
 * <p>权限码格式为 {@code 模块:操作}（plan §5.1 权威表），如 {@code score:edit}；
 * 对位实验二自研 JDK 动态代理的鉴权切面，本工程改用 Spring AOP 织入。</p>
 *
 * @author 20240395严浩睿
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RequiresPermission {

    /**
     * 所需权限码（模块:操作 格式，须与 sys_permission.code 一致）。
     *
     * @return 权限码
     */
    String value();
}
