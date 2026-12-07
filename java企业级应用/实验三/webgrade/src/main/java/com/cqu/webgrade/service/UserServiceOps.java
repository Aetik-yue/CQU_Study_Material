package com.cqu.webgrade.service;

import com.cqu.webgrade.domain.dto.LoginUser;
import com.cqu.webgrade.domain.entity.Role;
import com.cqu.webgrade.domain.entity.User;

import java.util.List;

/**
 * 用户与认证服务接口：供 JDK 动态代理织入审计切面（代理只认接口）。
 */
public interface UserServiceOps {

    LoginUser login(String username, String password);

    LoginUser assemble(User u);

    void markLoginOk(long userId, String username);

    void changePassword(long userId, String oldPwd, String newPwd);

    void updateProfile(long userId, String realName, String email, String phone);

    List<User> pageUsers(String keyword, int pageNo, int pageSize);

    long countUsers(String keyword);

    List<Role> allRoles();

    long createUser(String username, String rawPwd, String realName,
                    String email, String phone, List<Long> roleIds);

    void resetPassword(long userId);

    void updateStatus(long userId, int status);

    void assignRoles(long userId, List<Long> roleIds);

    void deleteUser(long userId);
}
