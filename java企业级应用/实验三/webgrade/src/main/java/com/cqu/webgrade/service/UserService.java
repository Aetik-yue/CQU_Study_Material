package com.cqu.webgrade.service;

import com.cqu.webgrade.config.AppConstants;
import com.cqu.webgrade.config.AppContext;
import com.cqu.webgrade.dao.StudentDao;
import com.cqu.webgrade.dao.TeacherDao;
import com.cqu.webgrade.dao.UserDao;
import com.cqu.webgrade.domain.dto.LoginUser;
import com.cqu.webgrade.domain.entity.Student;
import com.cqu.webgrade.domain.entity.Teacher;
import com.cqu.webgrade.domain.entity.User;
import com.cqu.webgrade.event.AuditEvent;
import com.cqu.webgrade.event.EventBus;
import com.cqu.webgrade.exception.BizException;
import com.cqu.webgrade.security.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 用户与认证服务：登录校验（验证码之后的账号密码环节）、
 * 失败锁定（实验二规则迁移）、LoginUser 装配、资料与密码维护。
 * <p>
 * 通过 ServiceProxyFactory 包装后自动获得写操作审计切面。
 */
public class UserService implements UserServiceOps {

    private final UserDao userDao;
    private final TeacherDao teacherDao;
    private final StudentDao studentDao;
    private final PasswordEncoder encoder;
    private final EventBus bus;

    public UserService(UserDao userDao, TeacherDao teacherDao, StudentDao studentDao,
                       PasswordEncoder encoder, EventBus bus) {
        this.userDao = userDao;
        this.teacherDao = teacherDao;
        this.studentDao = studentDao;
        this.encoder = encoder;
        this.bus = bus;
    }

    /**
     * 登录（账号密码环节）。
     *
     * @return 装配完成的 LoginUser
     * @throws BizException 账号密码错误 / 已禁用 / 锁定中
     */
    public LoginUser login(String username, String password) {
        User u = userDao.findByUsername(username);
        long start = System.currentTimeMillis();
        if (u == null) {
            auditFail(null, username, "用户不存在", start);
            throw new BizException("用户名或密码错误");
        }
        if (u.isLocked()) {
            auditFail(u.getId(), username, "账号锁定中", start);
            throw new BizException("账号已锁定，请 " + AppConstants.LOGIN_LOCK_MINUTES + " 分钟后再试");
        }
        if (!u.isEnabled()) {
            auditFail(u.getId(), username, "账号已禁用", start);
            throw new BizException("账号已禁用，请联系管理员");
        }
        if (!encoder.matches(password, u.getSalt(), u.getPassword())) {
            int fails = (u.getLoginFailCount() == null ? 0 : u.getLoginFailCount()) + 1;
            if (fails >= AppConstants.LOGIN_FAIL_LOCK_THRESHOLD) {
                userDao.recordFail(u.getId(), fails, LocalDateTime.now().plusMinutes(AppConstants.LOGIN_LOCK_MINUTES));
            } else {
                userDao.recordFail(u.getId(), fails, null);
            }
            auditFail(u.getId(), username, "密码错误(" + fails + ")", start);
            throw new BizException("用户名或密码错误");
        }
        userDao.resetFail(u.getId());
        LoginUser lu = assemble(u);
        bus.post(AuditEvent.success(u.getId(), username, "认证", "LOGIN", username, "登录成功",
                System.currentTimeMillis() - start));
        return lu;
    }

    /** 装配会话快照：角色 + 权限码 + 业务身份（教师/学生 id） */
    public LoginUser assemble(User u) {
        Set<String> roleCodes = new HashSet<>();
        userDao.findRoles(u.getId()).forEach(r -> roleCodes.add(r.getRoleCode()));
        Set<String> permCodes = new HashSet<>(userDao.findPermissionCodes(u.getId()));

        Long teacherId = null;
        Long studentId = null;
        Teacher t = teacherDao.findByUserId(u.getId());
        if (t != null) {
            teacherId = t.getId();
        }
        Student s = studentDao.findByUserId(u.getId());
        if (s != null) {
            studentId = s.getId();
        }
        return new LoginUser(u.getId(), u.getUsername(), u.getRealName(),
                roleCodes, permCodes, teacherId, studentId);
    }

    /** 忘记 Fail 计数（记住我自动登录成功时调用，语义等同登录成功） */
    public void markLoginOk(long userId, String username) {
        userDao.resetFail(userId);
        EventBus.getInstance().post(AuditEvent.success(userId, username, "认证", "AUTO_LOGIN",
                username, "记住我自动登录", 0));
    }

    /** 修改密码（校验旧密码） */
    public void changePassword(long userId, String oldPwd, String newPwd) {
        User u = userDao.findById(userId);
        if (u == null) {
            throw BizException.notFound("用户不存在");
        }
        if (!encoder.matches(oldPwd, u.getSalt(), u.getPassword())) {
            throw new BizException("旧密码不正确");
        }
        if (newPwd == null || newPwd.length() < 6) {
            throw new BizException("新密码至少 6 位");
        }
        String salt = encoder.generateSalt();
        userDao.updatePassword(userId, salt, encoder.encode(newPwd, salt));
    }

    /** 更新个人资料 */
    public void updateProfile(long userId, String realName, String email, String phone) {
        userDao.updateProfile(userId, realName, email, phone);
    }

    // ===== 管理页（ADMIN）：用户 CRUD =====

    public java.util.List<User> pageUsers(String keyword, int pageNo, int pageSize) {
        return userDao.page(keyword, (pageNo - 1) * pageSize, pageSize);
    }

    public long countUsers(String keyword) {
        return userDao.count(keyword);
    }

    public java.util.List<com.cqu.webgrade.domain.entity.Role> allRoles() {
        return AppContext.get().roleDao().findAll();
    }

    /** 新建用户（管理页） */
    public long createUser(String username, String rawPwd, String realName, String email, String phone, List<Long> roleIds) {
        if (username == null || username.isBlank()) {
            throw new BizException("用户名不能为空");
        }
        if (userDao.findByUsername(username) != null) {
            throw new BizException("用户名已存在");
        }
        User u = new User();
        u.setUsername(username);
        u.setSalt(encoder.generateSalt());
        u.setPassword(encoder.encode(rawPwd == null || rawPwd.isBlank() ? "123456" : rawPwd, u.getSalt()));
        u.setRealName(realName);
        u.setEmail(email);
        u.setPhone(phone);
        u.setStatus(1);
        long id = userDao.insert(u);
        if (roleIds != null && !roleIds.isEmpty()) {
            userDao.assignRoles(id, roleIds);
        }
        return id;
    }

    /** 重置密码为 123456 */
    public void resetPassword(long userId) {
        String salt = encoder.generateSalt();
        userDao.updatePassword(userId, salt, encoder.encode("123456", salt));
    }

    public void updateStatus(long userId, int status) {
        userDao.updateStatus(userId, status);
    }

    public void assignRoles(long userId, List<Long> roleIds) {
        userDao.assignRoles(userId, roleIds);
    }

    public void deleteUser(long userId) {
        userDao.delete(userId);
    }

    private void auditFail(Long userId, String username, String reason, long start) {
        bus.post(AuditEvent.failure(userId, username, "认证", "LOGIN", username,
                reason, System.currentTimeMillis() - start));
    }
}
