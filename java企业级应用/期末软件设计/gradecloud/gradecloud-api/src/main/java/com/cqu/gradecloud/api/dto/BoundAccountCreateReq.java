package com.cqu.gradecloud.api.dto;

/**
 * 跨服务创建绑定登录账号请求（academic -> auth）。
 *
 * @author 20240395严浩睿
 */
public class BoundAccountCreateReq {
    private String username;
    private String password;
    private String realName;
    private String roleCode;

    public BoundAccountCreateReq() {}
    public BoundAccountCreateReq(String username, String password, String realName, String roleCode) {
        this.username = username;
        this.password = password;
        this.realName = realName;
        this.roleCode = roleCode;
    }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public String getRealName() { return realName; }
    public void setRealName(String realName) { this.realName = realName; }
    public String getRoleCode() { return roleCode; }
    public void setRoleCode(String roleCode) { this.roleCode = roleCode; }
}
