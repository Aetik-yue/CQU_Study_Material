package com.cqu.gradecloud.common;

/**
 * 角色码常量（单一事实源，M7 评审整改：角色字面量收口）。
 *
 * <p>取值与 {@code sys_role.code} 种子（data.sql：ADMIN/TEACHER/STUDENT）、
 * JWT claims 的 roles 快照、{@code LoginUser.roles}（{@code Set<String>}）
 * 严格同源——三处任何一处的码值变更都必须先改本类，禁止业务代码再出现
 * 裸字符串字面量（拼错无编译期保护，且多一处副本就多一处漂移风险）。</p>
 *
 * <p><strong>使用口径（语义注意）</strong>：{@code UserContext} 的 roles 是
 * {@code Set<String>}（码集合），判定一律 {@code roles.contains(RoleCode.ADMIN)}
 * 或 {@code RoleCode.ADMIN.equals(x)}——<strong>常量在前</strong>的 equals
 * 语义，入参为 null 时返回 false 不抛 NPE；不得写成
 * {@code x.equals("ADMIN")}（既漂移又可能 NPE）。</p>
 *
 * @author 20240395严浩睿
 */
public final class RoleCode {

    /** 超级管理员（data_scope=ALL，全量数据可见） */
    public static final String ADMIN = "ADMIN";

    /** 教师（data_scope=SELF，限本人任教班） */
    public static final String TEACHER = "TEACHER";

    /** 学生（data_scope=SELF，限本人档案） */
    public static final String STUDENT = "STUDENT";

    /**
     * 工具类禁止实例化。
     */
    private RoleCode() {
    }
}
