package com.cqu.gradecloud.rbac.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.common.PageResult;
import com.cqu.gradecloud.api.support.RemoteAuditPublisher;
import com.cqu.gradecloud.rbac.dto.UserCreateDTO;
import com.cqu.gradecloud.rbac.dto.UserPageQuery;
import com.cqu.gradecloud.rbac.dto.UserResetPasswordDTO;
import com.cqu.gradecloud.rbac.dto.UserRoleAssignDTO;
import com.cqu.gradecloud.rbac.dto.UserStatusDTO;
import com.cqu.gradecloud.rbac.dto.UserUpdateDTO;
import com.cqu.gradecloud.rbac.entity.SysRole;
import com.cqu.gradecloud.rbac.entity.SysUser;
import com.cqu.gradecloud.rbac.entity.SysUserRole;
import com.cqu.gradecloud.rbac.mapper.SysRoleMapper;
import com.cqu.gradecloud.rbac.mapper.SysUserMapper;
import com.cqu.gradecloud.rbac.mapper.SysUserRoleMapper;
import com.cqu.gradecloud.rbac.vo.UserVO;
import com.cqu.gradecloud.security.LoginGuard;
import com.cqu.gradecloud.security.LoginUser;
import com.cqu.gradecloud.security.PasswordEncoder;
import com.cqu.gradecloud.security.RefreshTokenService;
import com.cqu.gradecloud.security.RequiresPermission;
import com.cqu.gradecloud.security.UserContext;
import com.cqu.gradecloud.support.AuthorizationFacade;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 用户管理 Service（M3，/api/rbac/users，权限码 rbac:user）。
 *
 * <p>保护规则（implement.md M3）：禁删/禁停用自己与内置管理员 admin；
 * 修改用户名时 admin 用户名禁改；删除用户同时清除角色绑定、吊销全部
 * refreshToken 并 evictUser；停用用户同样吊销会话 + evictUser
 * （附录A 坑 29：禁用用户必须显式失效权限缓存，5 分钟 TTL 只是兜底）。</p>
 *
 * <p>审计：全部写操作成功发布 module=rbac、operation=user.xxx 的成功事件
 * （{@link RemoteAuditPublisher#publishSuccess} 自动填身份与 IP，耗时以
 * System.nanoTime 计时）；失败由全局异常处理器兜底留痕。</p>
 *
 * @author 20240395严浩睿
 */
@Service
public class UserService {

    /** 内置管理员登录名（禁止删除/停用/改名） */
    private static final String ADMIN_USERNAME = "admin";

    /** 用户 Mapper */
    private final SysUserMapper sysUserMapper;

    /** 用户-角色 Mapper */
    private final SysUserRoleMapper sysUserRoleMapper;

    /** 角色 Mapper（角色名组装与存在性校验） */
    private final SysRoleMapper sysRoleMapper;

    /** refreshToken 服务（删除/停用/重置密码时吊销全部会话） */
    private final RefreshTokenService refreshTokenService;

    /** 权限聚合外观（缓存失效收口，坑 7） */
    private final AuthorizationFacade authorizationFacade;

    /** 密码编码器（PBKDF2） */
    private final PasswordEncoder passwordEncoder;

    /** 登录失败防护（重置密码后强制解锁） */
    private final LoginGuard loginGuard;

    /** 审计事件发布器 */
    private final RemoteAuditPublisher auditPublisher;

    /**
     * 构造注入全部依赖。
     *
     * @param sysUserMapper        用户 Mapper
     * @param sysUserRoleMapper    用户-角色 Mapper
     * @param sysRoleMapper        角色 Mapper
     * @param refreshTokenService  refreshToken 服务
     * @param authorizationFacade  权限聚合外观
     * @param passwordEncoder      密码编码器
     * @param loginGuard           登录失败防护
     * @param auditPublisher       审计事件发布器
     */
    public UserService(SysUserMapper sysUserMapper,
                       SysUserRoleMapper sysUserRoleMapper,
                       SysRoleMapper sysRoleMapper,
                       RefreshTokenService refreshTokenService,
                       AuthorizationFacade authorizationFacade,
                       PasswordEncoder passwordEncoder,
                       LoginGuard loginGuard,
                       RemoteAuditPublisher auditPublisher) {
        this.sysUserMapper = sysUserMapper;
        this.sysUserRoleMapper = sysUserRoleMapper;
        this.sysRoleMapper = sysRoleMapper;
        this.refreshTokenService = refreshTokenService;
        this.authorizationFacade = authorizationFacade;
        this.passwordEncoder = passwordEncoder;
        this.loginGuard = loginGuard;
        this.auditPublisher = auditPublisher;
    }

    /**
     * 分页查询用户列表。
     *
     * <p>过滤条件：keyword（username/real_name 模糊）、status 精确；
     * VO 的 roleNames/roleIds 由本方法按页内 userIds 批量两查组装
     * （禁止前端循环请求；roleIds 供分配角色对话框回显，评审整改 A3）。</p>
     *
     * @param query 分页查询参数
     * @return 用户分页（不含密码哈希）
     */
    public PageResult<UserVO> page(UserPageQuery query) {
        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<>();
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = query.getKeyword().trim();
            wrapper.and(w -> w.like(SysUser::getUsername, kw).or().like(SysUser::getRealName, kw));
        }
        if (query.getStatus() != null) {
            wrapper.eq(SysUser::getStatus, query.getStatus());
        }
        wrapper.orderByAsc(SysUser::getId);
        Page<SysUser> page = sysUserMapper.selectPage(new Page<>(query.getPage(), query.getSize()), wrapper);

        // 批量组装角色绑定：页内 userIds -> user_role -> roles -> name/id
        List<Long> userIds = page.getRecords().stream().map(SysUser::getId).collect(Collectors.toList());
        Map<Long, List<String>> roleNamesByUser = loadRoleNames(userIds);
        Map<Long, List<Long>> roleIdsByUser = loadRoleIds(userIds);
        List<UserVO> records = page.getRecords().stream()
                .map(user -> toVO(user,
                        roleNamesByUser.getOrDefault(user.getId(), Collections.emptyList()),
                        roleIdsByUser.getOrDefault(user.getId(), Collections.emptyList())))
                .collect(Collectors.toList());
        return PageResult.of(records, page.getTotal(), page.getSize(), page.getCurrent());
    }

    /**
     * 新增用户（username 唯一；可选携带初始角色集合）。
     *
     * @param dto 新增请求体
     * @return 新用户 VO
     * @throws BizException 用户名已存在 409 / 角色不存在 400 / status 非法 400
     */
    @RequiresPermission("rbac:user")
    @Transactional
    public UserVO create(UserCreateDTO dto) {
        long begin = RemoteAuditPublisher.nowNanos();
        validateStatus(dto.getStatus());
        if (countByUsername(dto.getUsername()) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "用户名已存在：" + dto.getUsername());
        }
        SysUser user = new SysUser();
        user.setUsername(dto.getUsername());
        // password 仅经 PBKDF2 编码落库，明文不进库不进日志
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setRealName(dto.getRealName());
        user.setEmail(dto.getEmail());
        user.setPhone(dto.getPhone());
        user.setStatus(dto.getStatus() == null ? 1 : dto.getStatus());
        sysUserMapper.insert(user);
        if (dto.getRoleIds() != null && !dto.getRoleIds().isEmpty()) {
            bindRoles(user.getId(), dto.getRoleIds());
        }
        auditPublisher.publishSuccess("rbac", "user.create",
                "username=" + user.getUsername() + ",userId=" + user.getId(), begin);
        return toVO(user, Collections.emptyList(), Collections.emptyList());
    }

    /**
     * 修改用户资料（不改密码；内置管理员 admin 禁止改名）。
     *
     * <p>修改后一律 evictUser：status 变更为停用时必须失效缓存（坑 29），
     * 其余字段变更虽不影响权限语义，但统一失效成本极低且避免遗漏分支。</p>
     *
     * @param id  用户 id
     * @param dto 修改请求体
     * @return 修改后的用户 VO
     * @throws BizException 用户不存在 404 / admin 改名 400 / 用户名冲突 409 / status 非法 400
     */
    @RequiresPermission("rbac:user")
    @Transactional
    public UserVO update(Long id, UserUpdateDTO dto) {
        long begin = RemoteAuditPublisher.nowNanos();
        SysUser user = requireUser(id);
        if (dto.getStatus() != null) {
            validateStatus(dto.getStatus());
        }
        if (dto.getUsername() != null && !dto.getUsername().equals(user.getUsername())) {
            if (isAdmin(user)) {
                throw new BizException(ErrorCode.BAD_REQUEST, "内置管理员账号禁止修改用户名");
            }
            if (countByUsername(dto.getUsername()) > 0) {
                throw new BizException(ErrorCode.CONFLICT, "用户名已存在：" + dto.getUsername());
            }
            user.setUsername(dto.getUsername());
        }
        if (dto.getRealName() != null) {
            user.setRealName(dto.getRealName());
        }
        if (dto.getEmail() != null) {
            user.setEmail(dto.getEmail());
        }
        if (dto.getPhone() != null) {
            user.setPhone(dto.getPhone());
        }
        if (dto.getStatus() != null) {
            user.setStatus(dto.getStatus());
            // 停用即时生效：吊销全部 refresh 会话（启用无会话可吊销，调用幂等无害）
            refreshTokenService.revokeAllByUser(id);
        }
        sysUserMapper.updateById(user);
        // 缓存失效收口（坑 7）：单用户变更用精确 evictUser
        authorizationFacade.evictUser(id);
        auditPublisher.publishSuccess("rbac", "user.update",
                "userId=" + id + ",username=" + user.getUsername(), begin);
        return toVO(user,
                loadRoleNames(List.of(id)).getOrDefault(id, Collections.emptyList()),
                loadRoleIds(List.of(id)).getOrDefault(id, Collections.emptyList()));
    }

    /**
     * 删除用户：禁删自己、禁删内置管理员；同时清除角色绑定、
     * 吊销全部 refreshToken 并 evictUser（坑 29：删除用户必须立即失效缓存）。
     *
     * @param id 用户 id
     * @throws BizException 用户不存在 404 / 删除自己或 admin 400
     */
    @RequiresPermission("rbac:user")
    @Transactional
    public void delete(Long id) {
        long begin = RemoteAuditPublisher.nowNanos();
        SysUser user = requireUser(id);
        if (id.equals(UserContext.getRequired().getUserId())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "不能删除当前登录账号自己");
        }
        if (isAdmin(user)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "内置管理员账号禁止删除");
        }
        // 清角色绑定 -> 删账号 -> 吊销全部 refresh -> 失效权限缓存
        sysUserRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, id));
        sysUserMapper.deleteById(id);
        refreshTokenService.revokeAllByUser(id);
        authorizationFacade.evictUser(id);
        auditPublisher.publishSuccess("rbac", "user.delete", "userId=" + id, begin);
    }

    /**
     * 启用/停用用户：禁操作自己与内置管理员；停用吊销全部会话 + evictUser。
     *
     * @param id  用户 id
     * @param dto 目标状态
     * @throws BizException 用户不存在 404 / 操作自己或 admin 400 / status 非法 400
     */
    @RequiresPermission("rbac:user")
    @Transactional
    public void changeStatus(Long id, UserStatusDTO dto) {
        long begin = RemoteAuditPublisher.nowNanos();
        validateStatus(dto.getStatus());
        SysUser user = requireUser(id);
        if (id.equals(UserContext.getRequired().getUserId())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "不能停用/启用当前登录账号自己");
        }
        if (isAdmin(user)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "内置管理员账号禁止停用/启用");
        }
        user.setStatus(dto.getStatus());
        sysUserMapper.updateById(user);
        refreshTokenService.revokeAllByUser(id);
        // 坑 29：禁用/启用都显式失效缓存——禁用是安全要求，启用是清理"已禁用"旧快照
        authorizationFacade.evictUser(id);
        auditPublisher.publishSuccess("rbac", "user.status",
                "userId=" + id + ",status=" + dto.getStatus(), begin);
    }

    /**
     * 管理员重置用户密码：编码新密码 + 强制解锁 LoginGuard + 吊销全部 refresh 会话。
     *
     * <p>不 evictUser：密码变更不影响权限快照语义（快照不含凭证），
     * 踢下线由吊销 refreshToken + 前端 401 续期失败兜底完成。</p>
     *
     * @param id  用户 id
     * @param dto 新密码
     * @throws BizException 用户不存在 404
     */
    @RequiresPermission("rbac:user")
    @Transactional
    public void resetPassword(Long id, UserResetPasswordDTO dto) {
        long begin = RemoteAuditPublisher.nowNanos();
        SysUser user = requireUser(id);
        SysUser patch = new SysUser();
        patch.setId(id);
        patch.setPassword(passwordEncoder.encode(dto.getPassword()));
        sysUserMapper.updateById(patch);
        // M2.1 约定：锁定账号的解锁通道 = 管理员重置密码
        loginGuard.unlock(user.getUsername());
        refreshTokenService.revokeAllByUser(id);
        auditPublisher.publishSuccess("rbac", "user.password", "userId=" + id, begin);
    }

    /**
     * 给用户分配角色（全量覆盖：先删后插，空数组即清空绑定）。
     *
     * <p>分配后 evictUser：单用户变更，精确失效保留其他用户缓存热数据
     * （受影响用户集合已知且仅此一人，无需 evictAllUsers 一刀切）。</p>
     *
     * @param id  用户 id
     * @param dto 目标角色 id 全集
     * @throws BizException 用户不存在 404 / 角色不存在 400
     */
    @RequiresPermission("rbac:user")
    @Transactional
    public void assignRoles(Long id, UserRoleAssignDTO dto) {
        long begin = RemoteAuditPublisher.nowNanos();
        requireUser(id);
        sysUserRoleMapper.delete(new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, id));
        if (!dto.getRoleIds().isEmpty()) {
            bindRoles(id, dto.getRoleIds());
        }
        authorizationFacade.evictUser(id);
        auditPublisher.publishSuccess("rbac", "user.roles",
                "userId=" + id + ",roleIds=" + dto.getRoleIds(), begin);
    }

    /**
     * 校验并绑定角色集合（供 create/assignRoles 复用）。
     *
     * @param userId  用户 id
     * @param roleIds 角色 id 集合（非空）
     * @throws BizException 存在不存在的角色（400）
     */
    private void bindRoles(Long userId, List<Long> roleIds) {
        Set<Long> distinctIds = new HashSet<>(roleIds);
        List<SysRole> roles = sysRoleMapper.selectBatchIds(distinctIds);
        if (roles.size() != distinctIds.size()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "存在不存在的角色 id");
        }
        for (Long roleId : distinctIds) {
            SysUserRole ur = new SysUserRole();
            ur.setUserId(userId);
            ur.setRoleId(roleId);
            sysUserRoleMapper.insert(ur);
        }
    }

    /**
     * 按用户 id 集合批量加载角色名映射（列表 VO 组装，两次批量查询）。
     *
     * @param userIds 用户 id 集合
     * @return userId -> 角色名列表
     */
    private Map<Long, List<String>> loadRoleNames(List<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        List<SysUserRole> links = sysUserRoleMapper.selectList(
                new LambdaQueryWrapper<SysUserRole>().in(SysUserRole::getUserId, userIds));
        if (links.isEmpty()) {
            return Map.of();
        }
        Set<Long> roleIds = links.stream().map(SysUserRole::getRoleId)
                .filter(rid -> rid != null && rid != 0L).collect(Collectors.toSet());
        if (roleIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> roleNameById = sysRoleMapper.selectBatchIds(roleIds).stream()
                .collect(Collectors.toMap(SysRole::getId, SysRole::getName, (a, b) -> a));
        return links.stream().collect(Collectors.groupingBy(SysUserRole::getUserId,
                Collectors.mapping(link -> roleNameById.getOrDefault(link.getRoleId(), ""),
                        Collectors.toList())));
    }

    /**
     * 按用户 id 集合批量加载角色 id 映射（分配角色对话框回显用，评审整改 A3）。
     *
     * <p>与 {@link #loadRoleNames} 同源（sys_user_role），单独成方法保持
     * 两个组装口径互不干扰；id 全局 Long→String 序列化由 JacksonConfig 统一处理。</p>
     *
     * @param userIds 用户 id 集合
     * @return userId -> 角色 id 列表
     */
    private Map<Long, List<Long>> loadRoleIds(List<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        return sysUserRoleMapper.selectList(
                        new LambdaQueryWrapper<SysUserRole>().in(SysUserRole::getUserId, userIds))
                .stream()
                .filter(link -> link.getRoleId() != null && link.getRoleId() != 0L)
                .collect(Collectors.groupingBy(SysUserRole::getUserId,
                        Collectors.mapping(SysUserRole::getRoleId, Collectors.toList())));
    }

    /**
     * 按用户名统计行数（唯一性校验用）。
     *
     * @param username 登录名
     * @return 行数
     */
    private long countByUsername(String username) {
        return sysUserMapper.selectCount(
                new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username));
    }

    /**
     * 加载用户或抛 404。
     *
     * @param id 用户 id
     * @return 用户实体
     * @throws BizException 用户不存在（404）
     */
    private SysUser requireUser(Long id) {
        SysUser user = sysUserMapper.selectById(id);
        if (user == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "用户不存在：id=" + id);
        }
        return user;
    }

    /**
     * 判断是否内置管理员（用户名 admin 判定，与种子数据固定 id=1 双保险解耦）。
     *
     * @param user 用户实体
     * @return true 表示内置管理员
     */
    private boolean isAdmin(SysUser user) {
        return ADMIN_USERNAME.equals(user.getUsername());
    }

    /**
     * 校验状态取值（1 启用 0 禁用）。
     *
     * @param status 状态值
     * @throws BizException 非法取值（400）
     */
    private void validateStatus(Integer status) {
        if (status != null && status != 0 && status != 1) {
            throw new BizException(ErrorCode.BAD_REQUEST, "status 仅支持 0（禁用）/1（启用）");
        }
    }

    /**
     * 实体转 VO。
     *
     * @param user      用户实体
     * @param roleNames 角色名列表
     * @param roleIds   角色 id 列表（分配角色回显，评审整改 A3）
     * @return 用户 VO
     */
    private UserVO toVO(SysUser user, List<String> roleNames, List<Long> roleIds) {
        UserVO vo = new UserVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setRealName(user.getRealName());
        vo.setEmail(user.getEmail());
        vo.setPhone(user.getPhone());
        vo.setStatus(user.getStatus());
        vo.setLastLoginAt(user.getLastLoginAt());
        vo.setCreatedAt(user.getCreatedAt());
        vo.setRoleNames(roleNames);
        vo.setRoleIds(roleIds);
        return vo;
    }

}
