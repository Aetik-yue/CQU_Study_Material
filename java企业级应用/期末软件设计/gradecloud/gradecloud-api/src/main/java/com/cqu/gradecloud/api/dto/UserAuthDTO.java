package com.cqu.gradecloud.api.dto;

import com.cqu.gradecloud.security.DataScope;
import java.util.Set;

/**
 * 内部身份权限聚合 DTO（auth 服务对外提供给网关和下游服务的只读快照）。
 *
 * @author 20240395严浩睿
 */
public class UserAuthDTO {
    private Long userId;
    private String username;
    private Set<String> roles;
    private Set<String> permissions;
    private DataScope dataScope;

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public Set<String> getRoles() { return roles; }
    public void setRoles(Set<String> roles) { this.roles = roles; }
    public Set<String> getPermissions() { return permissions; }
    public void setPermissions(Set<String> permissions) { this.permissions = permissions; }
    public DataScope getDataScope() { return dataScope; }
    public void setDataScope(DataScope dataScope) { this.dataScope = dataScope; }
}
