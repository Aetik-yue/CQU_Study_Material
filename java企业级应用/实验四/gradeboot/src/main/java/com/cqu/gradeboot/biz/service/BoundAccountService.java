package com.cqu.gradeboot.biz.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cqu.gradeboot.common.BizException;
import com.cqu.gradeboot.common.ErrorCode;
import com.cqu.gradeboot.rbac.entity.SysRole;
import com.cqu.gradeboot.rbac.entity.SysUser;
import com.cqu.gradeboot.rbac.entity.SysUserRole;
import com.cqu.gradeboot.rbac.mapper.SysRoleMapper;
import com.cqu.gradeboot.rbac.mapper.SysUserMapper;
import com.cqu.gradeboot.rbac.mapper.SysUserRoleMapper;
import com.cqu.gradeboot.security.LoginGuard;
import com.cqu.gradeboot.security.PasswordEncoder;
import com.cqu.gradeboot.security.RefreshTokenService;
import com.cqu.gradeboot.support.AuthorizationFacade;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 业务档案绑定账号支撑 Service（M4，学生/教师绑定登录账号的共用组件）。
 *
 * <p>职责收敛：创建绑定账号（sys_user + user_role 内置角色绑定）与
 * 重置绑定账号密码（PBKDF2 编码 + LoginGuard.unlock + 吊销全部 refreshToken），
 * 与 rbac 管理员重置密码同款安全语义；供 StudentService/TeacherService 复用，
 * 避免两处重复实现（复用 M2 底座，不重复造轮子）。</p>
 *
 * @author 20240395严浩睿
 */
@Service
public class BoundAccountService {

    /** 学生角色码 */
    public static final String ROLE_STUDENT = "STUDENT";

    /** 教师角色码 */
    public static final String ROLE_TEACHER = "TEACHER";

    /** 用户 Mapper */
    private final SysUserMapper sysUserMapper;

    /** 角色 Mapper（按 code 取内置角色） */
    private final SysRoleMapper sysRoleMapper;

    /** 用户-角色 Mapper */
    private final SysUserRoleMapper sysUserRoleMapper;

    /** 密码编码器（PBKDF2） */
    private final PasswordEncoder passwordEncoder;

    /** 登录失败防护（重置密码后强制解锁） */
    private final LoginGuard loginGuard;

    /** refreshToken 服务（重置密码后吊销全部会话） */
    private final RefreshTokenService refreshTokenService;

    /** 权限聚合外观（删除绑定账号时失效其权限缓存） */
    private final AuthorizationFacade authorizationFacade;

    /**
     * 构造注入全部依赖。
     *
     * @param sysUserMapper        用户 Mapper
     * @param sysRoleMapper        角色 Mapper
     * @param sysUserRoleMapper    用户-角色 Mapper
     * @param passwordEncoder      密码编码器
     * @param loginGuard           登录失败防护
     * @param refreshTokenService  refreshToken 服务
     * @param authorizationFacade  权限聚合外观
     */
    public BoundAccountService(SysUserMapper sysUserMapper,
                               SysRoleMapper sysRoleMapper,
                               SysUserRoleMapper sysUserRoleMapper,
                               PasswordEncoder passwordEncoder,
                               LoginGuard loginGuard,
                               RefreshTokenService refreshTokenService,
                               AuthorizationFacade authorizationFacade) {
        this.sysUserMapper = sysUserMapper;
        this.sysRoleMapper = sysRoleMapper;
        this.sysUserRoleMapper = sysUserRoleMapper;
        this.passwordEncoder = passwordEncoder;
        this.loginGuard = loginGuard;
        this.refreshTokenService = refreshTokenService;
        this.authorizationFacade = authorizationFacade;
    }

    /**
     * 创建绑定登录账号（sys_user + user_role 内置角色），返回账号 id。
     *
     * <p>username 唯一（冲突 409）；password PBKDF2 编码落库；
     * 内置角色（STUDENT/TEACHER）按 code 查询，缺失视为种子损坏（400）。
     * 必须在调用方的 @Transactional 事务内调用（账号与档案行同生共死）。</p>
     *
     * @param username 登录名
     * @param password 明文密码
     * @param realName 真实姓名（取档案姓名）
     * @param roleCode 内置角色码（STUDENT/TEACHER）
     * @return 新账号 id
     * @throws BizException 用户名已存在 409 / 内置角色缺失 400
     */
    @Transactional
    public Long createBoundAccount(String username, String password, String realName, String roleCode) {
        long exists = sysUserMapper.selectCount(
                new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username));
        if (exists > 0) {
            throw new BizException(ErrorCode.CONFLICT, "登录账号已存在：" + username);
        }
        SysRole role = sysRoleMapper.selectOne(
                new LambdaQueryWrapper<SysRole>().eq(SysRole::getCode, roleCode));
        if (role == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "内置角色缺失：" + roleCode + "（请检查种子数据）");
        }
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(password));
        user.setRealName(realName);
        user.setStatus(1);
        sysUserMapper.insert(user);
        SysUserRole ur = new SysUserRole();
        ur.setUserId(user.getId());
        ur.setRoleId(role.getId());
        sysUserRoleMapper.insert(ur);
        return user.getId();
    }

    /**
     * 重置绑定账号密码（与 rbac 管理员重置密码同款逻辑）：
     * PBKDF2 编码 + LoginGuard.unlock（强制解锁）+ 吊销全部 refreshToken。
     *
     * @param accountId 绑定账号 id
     * @param newPassword 新密码明文
     * @throws BizException 账号不存在 404
     */
    @Transactional
    public void resetBoundPassword(Long accountId, String newPassword) {
        SysUser user = sysUserMapper.selectById(accountId);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "绑定账号不存在：id=" + accountId);
        }
        SysUser patch = new SysUser();
        patch.setId(accountId);
        patch.setPassword(passwordEncoder.encode(newPassword));
        sysUserMapper.updateById(patch);
        loginGuard.unlock(user.getUsername());
        refreshTokenService.revokeAllByUser(accountId);
    }

    /**
     * 删除绑定账号（教学口径：直接删除账号行与其角色绑定）。
     *
     * <p>教学口径说明：删除学生/教师档案时其绑定账号一并<strong>直接删除</strong>——
     * 教学演示环境追求操作直观（列表即刻干净），不保留禁用僵尸账号；
     * 正式系统应改为"禁用账号 + 数据归档"。删除后 evictUser 失效权限缓存
     * （附录A 坑 29：删除用户必须显式失效缓存）。</p>
     *
     * @param accountId 绑定账号 id
     */
    @Transactional
    public void deleteBoundAccount(Long accountId) {
        sysUserRoleMapper.delete(
                new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, accountId));
        sysUserMapper.deleteById(accountId);
        // 坑 29：账号行删除后必须立即失效其权限缓存，防止 5 分钟 TTL 窗口内旧快照续命
        authorizationFacade.evictUser(accountId);
    }
}
