package com.cqu.webgrade.domain.entity;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

/**
 * 用户实体（sys_user）：登录账号 + 安全状态。
 * <p>
 * 登录成功后额外装配角色集合与权限码集合（快照，重新登录生效）。
 */
public class User extends BaseEntity {

    private String username;
    private String password;
    private String salt;
    private String realName;
    private String email;
    private String phone;
    private Integer status;
    private Integer loginFailCount;
    private LocalDateTime lockUntil;

    /** 所属角色（登录时装配，非本表字段） */
    private Set<Role> roles = new HashSet<>();
    /** 权限码集合（登录时装配，非本表字段） */
    private Set<String> permissionCodes = new HashSet<>();

    public boolean isEnabled() { return status != null && status == 1; }

    /** 是否处于锁定中 */
    public boolean isLocked() {
        return lockUntil != null && lockUntil.isAfter(LocalDateTime.now());
    }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public String getSalt() { return salt; }
    public void setSalt(String salt) { this.salt = salt; }
    public String getRealName() { return realName; }
    public void setRealName(String realName) { this.realName = realName; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
    public Integer getLoginFailCount() { return loginFailCount; }
    public void setLoginFailCount(Integer loginFailCount) { this.loginFailCount = loginFailCount; }
    public LocalDateTime getLockUntil() { return lockUntil; }
    public void setLockUntil(LocalDateTime lockUntil) { this.lockUntil = lockUntil; }
    public Set<Role> getRoles() { return roles; }
    public void setRoles(Set<Role> roles) { this.roles = roles; }
    public Set<String> getPermissionCodes() { return permissionCodes; }
    public void setPermissionCodes(Set<String> permissionCodes) { this.permissionCodes = permissionCodes; }
}
