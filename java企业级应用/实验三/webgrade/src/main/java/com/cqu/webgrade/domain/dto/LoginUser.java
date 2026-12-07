package com.cqu.webgrade.domain.dto;

import java.io.Serializable;
import java.util.Collections;
import java.util.Set;

/**
 * 登录用户会话快照（session 中仅保存此不可变对象）。
 * <p>
 * 登录（或记住我自动登录）时一次性装配：基本信息 + 角色码 + 权限码。
 * 权限变更后重新登录生效——口径统一，避免会话内权限漂移。
 */
public class LoginUser implements Serializable {

    private final Long id;
    private final String username;
    private final String realName;
    private final Set<String> roleCodes;
    private final Set<String> permissionCodes;

    /** 关联的业务身份（教师/学生实体 id，可空） */
    private final Long teacherId;
    private final Long studentId;

    public LoginUser(Long id, String username, String realName,
                     Set<String> roleCodes, Set<String> permissionCodes,
                     Long teacherId, Long studentId) {
        this.id = id;
        this.username = username;
        this.realName = realName;
        this.roleCodes = Collections.unmodifiableSet(roleCodes);
        this.permissionCodes = Collections.unmodifiableSet(permissionCodes);
        this.teacherId = teacherId;
        this.studentId = studentId;
    }

    public boolean hasRole(String roleCode) {
        return roleCodes.contains(roleCode);
    }

    public boolean hasPermission(String code) {
        return permissionCodes.contains(code);
    }

    /** 是否管理员 */
    public boolean isAdmin() { return hasRole("ROLE_ADMIN"); }
    /** 是否教师 */
    public boolean isTeacher() { return hasRole("ROLE_TEACHER"); }
    /** 是否学生 */
    public boolean isStudent() { return hasRole("ROLE_STUDENT"); }

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getRealName() { return realName; }
    public Set<String> getRoleCodes() { return roleCodes; }
    public Set<String> getPermissionCodes() { return permissionCodes; }
    public Long getTeacherId() { return teacherId; }
    public Long getStudentId() { return studentId; }
}
