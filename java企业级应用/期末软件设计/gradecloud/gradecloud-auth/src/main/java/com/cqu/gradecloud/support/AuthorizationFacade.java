package com.cqu.gradecloud.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.rbac.entity.SysPermission;
import com.cqu.gradecloud.rbac.entity.SysRole;
import com.cqu.gradecloud.rbac.entity.SysRolePermission;
import com.cqu.gradecloud.rbac.entity.SysUser;
import com.cqu.gradecloud.rbac.entity.SysUserRole;
import com.cqu.gradecloud.rbac.mapper.SysPermissionMapper;
import com.cqu.gradecloud.rbac.mapper.SysRoleMapper;
import com.cqu.gradecloud.rbac.mapper.SysRolePermissionMapper;
import com.cqu.gradecloud.rbac.mapper.SysUserMapper;
import com.cqu.gradecloud.rbac.mapper.SysUserRoleMapper;
import com.cqu.gradecloud.security.DataScope;
import com.cqu.gradecloud.security.LoginUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * 权限聚合外观（组合根，M2.1）。
 *
 * <p>统一入口：用户权限快照聚合（角色继承链并集）与 MENU 菜单树组装。
 * 权限快照走 Spring Cache（userPerms 缓存，Caffeine expireAfterWrite 5 分钟）。</p>
 *
 * <p><strong>附录A 坑 7：缓存失效必须在此层收口</strong>——@Cacheable 与 @CacheEvict
 * 必须同 cacheNames（userPerms）且同 key（userId），缓名不同步等于没失效。
 * M3 的角色授权/用户分配角色/权限修改一律调用 {@link #evictUser(Long)}，
 * 批量变更（角色批量授权影响多用户、权限项变更影响持码全部用户）用
 * {@link #evictUsers(Collection)} / {@link #evictAllUsers()}，
 * 严禁在 Controller 里散落操作缓存。</p>
 *
 * <p>角色继承：sys_role.parent_id 向上展开（启用角色才计入，深度守卫防环）；
 * 数据权限 dataScope 取角色链上最宽（ALL &gt; SELF &gt; NONE，
 * 评审整改 A8：以 {@link DataScope} 枚举承载，DB 字符串映射、未知值兜底 NONE）。</p>
 *
 * @author 20240395严浩睿
 */
@Service
public class AuthorizationFacade {

    /** 日志记录器（未知 data_scope 值告警） */
    private static final Logger log = LoggerFactory.getLogger(AuthorizationFacade.class);

    /** 用户 Mapper（校验用户存在与启用状态） */
    private final SysUserMapper sysUserMapper;

    /** 用户-角色 Mapper */
    private final SysUserRoleMapper sysUserRoleMapper;

    /** 角色 Mapper（角色链展开） */
    private final SysRoleMapper sysRoleMapper;

    /** 角色-权限 Mapper */
    private final SysRolePermissionMapper sysRolePermissionMapper;

    /** 权限 Mapper（权限码与菜单树） */
    private final SysPermissionMapper sysPermissionMapper;

    /** 自身代理引用（@Lazy 防循环依赖）：evictUsers 循环调 evictUser 必须经代理触发 @CacheEvict（坑 6：同类自调用不走代理） */
    @Autowired
    @Lazy
    private AuthorizationFacade self;

    /**
     * 构造注入全部 RBAC Mapper（聚合只读查询，无写路径）。
     *
     * @param sysUserMapper           用户 Mapper
     * @param sysUserRoleMapper       用户-角色 Mapper
     * @param sysRoleMapper           角色 Mapper
     * @param sysRolePermissionMapper 角色-权限 Mapper
     * @param sysPermissionMapper     权限 Mapper
     */
    public AuthorizationFacade(SysUserMapper sysUserMapper,
                               SysUserRoleMapper sysUserRoleMapper,
                               SysRoleMapper sysRoleMapper,
                               SysRolePermissionMapper sysRolePermissionMapper,
                               SysPermissionMapper sysPermissionMapper) {
        this.sysUserMapper = sysUserMapper;
        this.sysUserRoleMapper = sysUserRoleMapper;
        this.sysRoleMapper = sysRoleMapper;
        this.sysRolePermissionMapper = sysRolePermissionMapper;
        this.sysPermissionMapper = sysPermissionMapper;
    }

    /**
     * 聚合用户权限快照（userPerms 缓存，key=userId，TTL 5 分钟）。
     *
     * <p><strong>缓存窗口语义（评审整改 A7：Javadoc 与行为对齐）</strong>：
     * 缓存命中时本方法体<strong>不会执行</strong>——"禁用立即 401"仅对缓存
     * miss 的请求成立；命中窗口内返回的是旧快照，最长 5 分钟有效。
     * 因此 M3 禁用/删除用户、改权必须<strong>显式调用 {@link #evictUser(Long)}</strong>
     * （或批量 {@link #evictUsers(Collection)} / {@link #evictAllUsers()}），
     * 5 分钟 TTL 只是漏网兜底，不是失效机制。</p>
     *
     * <p>流程（缓存 miss 时执行）：校验用户存在且启用（禁用/删除 401）&rarr;
     * sys_user_role 取直接角色 &rarr; 沿 parent_id 展开启用角色链 &rarr;
     * 角色码集合 + 最宽数据范围 &rarr; sys_role_permission 并集取
     * sys_permission(status=1) 的全部 code（MENU 路由码 + OP 操作码）。</p>
     *
     * @param userId 用户 id
     * @return 不可变权限快照
     * @throws BizException 用户不存在或已禁用（UNAUTHORIZED 401）
     */
    @Cacheable(cacheNames = "userPerms", key = "#userId")
    public LoginUser loadLoginUser(Long userId) {
        if (userId == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null || user.getStatus() == null || user.getStatus() != 1) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "用户不存在或已禁用");
        }
        Map<Long, SysRole> chain = resolveActiveRoleChain(userId);
        if (chain.isEmpty()) {
            return new LoginUser(userId, user.getUsername(), Set.of(), Set.of(), DataScope.NONE);
        }
        // 角色码集合 + 最宽数据范围（ALL > SELF > NONE，评审整改 A8 枚举比较）
        Set<String> roleCodes = new TreeSet<>();
        DataScope widest = DataScope.NONE;
        for (SysRole role : chain.values()) {
            if (role.getCode() != null) {
                roleCodes.add(role.getCode());
            }
            DataScope scope = parseDataScope(role.getDataScope());
            if (scope.widerThan(widest)) {
                widest = scope;
            }
        }
        // 权限码并集：角色链全部角色的 sys_role_permission -> sys_permission(status=1)
        Set<String> permCodes = loadPermCodes(chain.keySet());
        return new LoginUser(userId, user.getUsername(),
                Set.copyOf(roleCodes), Set.copyOf(permCodes), widest);
    }

    /**
     * 清除指定用户的权限缓存（M3 授权变更收口点，坑 7）。
     *
     * <p>触发时机（M3 实现）：角色授权变更、用户分配角色、用户禁用/删除、
     * 权限修改——与 @Cacheable 同 cacheNames（userPerms）同 key（userId）。</p>
     *
     * @param userId 用户 id
     */
    @CacheEvict(cacheNames = "userPerms", key = "#userId")
    public void evictUser(Long userId) {
        // @CacheEvict 完成失效，方法体无需逻辑
    }

    /**
     * 批量清除多个用户的权限缓存（评审整改 A7）。
     *
     * <p>适用场景：M3 单个角色批量授权/取消授权（影响该角色下全部用户）、
     * 用户批量导入分配角色等"受影响用户集合已知"的变更——逐个精确失效，
     * 保留无关用户的缓存热数据。内部经 {@code @Lazy} 自身代理逐个调用
     * {@link #evictUser(Long)} 触发 @CacheEvict（坑 6：同类自调用不走代理，
     * 必须经代理调用注解才生效）。</p>
     *
     * @param userIds 受影响用户 id 集合（null 项自动跳过；空集合静默返回）
     */
    public void evictUsers(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return;
        }
        for (Long userId : userIds) {
            if (userId != null) {
                self.evictUser(userId);
            }
        }
    }

    /**
     * 清空全部用户权限缓存（评审整改 A7）。
     *
     * <p>适用场景：M3 权限项（sys_permission）增删改、权限码语义变更等
     * "影响全量用户"的底层变更——受影响用户集合不可枚举时用 allEntries
     * 一刀切；代价是短暂缓存冷启动（下个请求重新聚合，可接受）。</p>
     */
    @CacheEvict(cacheNames = "userPerms", allEntries = true)
    public void evictAllUsers() {
        // @CacheEvict 完成失效，方法体无需逻辑
    }

    /**
     * 组装用户 MENU 菜单树（GET /api/auth/me 的 menus 字段）。
     *
     * <p>角色聚合与 {@link #loadLoginUser} 同款（评审整改 A9）：复用
     * {@link #resolveActiveRoleChain}（过滤禁用角色 + parent_id 继承链 +
     * roleId null 过滤），与权限快照同一套角色口径——消除"禁用角色用户的
     * 菜单仍可见但接口 403"的错位。注意这里不能直接调用 loadLoginUser
     * 复用缓存：同类自调用不走缓存代理（附录A 坑 6），故仅共用私有聚合方法。
     * 仅返回用户角色链已授权的 type=MENU 且 status=1 权限，
     * 按 sort 升序、两级通用树（parentId=0 为根，父节点不在授权集内的子菜单提升为根）。</p>
     *
     * @param userId 用户 id
     * @return 菜单树（sort 升序，永不返回 null）
     */
    public List<MenuNode> menuTree(Long userId) {
        if (userId == null) {
            return new ArrayList<>();
        }
        Map<Long, SysRole> chain = resolveActiveRoleChain(userId);
        if (chain.isEmpty()) {
            return new ArrayList<>();
        }
        Set<String> permCodes = loadPermCodes(chain.keySet());
        if (permCodes.isEmpty()) {
            return new ArrayList<>();
        }
        // 按 MENU 路由码反查 MENU 权限行（status=1 已在查询条件兜底）
        List<SysPermission> menus = sysPermissionMapper.selectList(
                new LambdaQueryWrapper<SysPermission>()
                        .in(SysPermission::getCode, permCodes)
                        .eq(SysPermission::getType, "MENU")
                        .eq(SysPermission::getStatus, 1));
        if (menus.isEmpty()) {
            return new ArrayList<>();
        }
        menus.sort(Comparator.comparing(SysPermission::getSort,
                Comparator.nullsLast(Comparator.naturalOrder())));
        // 组树：id -> 节点；parentId=0 或父未授权 -> 根
        Map<Long, MenuNode> nodeById = new LinkedHashMap<>();
        List<MenuNode> roots = new ArrayList<>();
        for (SysPermission menu : menus) {
            nodeById.put(menu.getId(), toNode(menu));
        }
        for (SysPermission menu : menus) {
            MenuNode node = nodeById.get(menu.getId());
            Long parentId = menu.getParentId();
            MenuNode parent = parentId == null ? null : nodeById.get(parentId);
            if (parent == null || parentId == 0L) {
                roots.add(node);
            } else {
                parent.getChildren().add(node);
            }
        }
        return roots;
    }

    /**
     * 解析用户的有效启用角色链（loadLoginUser 与 menuTree 的共用聚合口径）。
     *
     * <p>sys_user_role 取直接角色（roleId null 过滤）&rarr; 沿 parent_id 向上
     * 展开启用角色（深度守卫 64 防环）；禁用角色（及其父链）不计入。</p>
     *
     * @param userId 用户 id
     * @return 角色链（roleId -> 角色，保持插入序）；无角色返回空 Map
     */
    private Map<Long, SysRole> resolveActiveRoleChain(Long userId) {
        List<SysUserRole> userRoles = sysUserRoleMapper.selectList(
                new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getUserId, userId));
        if (userRoles.isEmpty()) {
            return Map.of();
        }
        Set<Long> directRoleIds = new LinkedHashSet<>();
        for (SysUserRole ur : userRoles) {
            if (ur.getRoleId() != null) {
                directRoleIds.add(ur.getRoleId());
            }
        }
        Map<Long, SysRole> chain = new LinkedHashMap<>();
        Deque<Long> queue = new ArrayDeque<>(directRoleIds);
        int depthGuard = 0;
        while (!queue.isEmpty() && depthGuard++ < 64) {
            Long roleId = queue.poll();
            if (roleId == null || roleId == 0L || chain.containsKey(roleId)) {
                continue;
            }
            SysRole role = sysRoleMapper.selectById(roleId);
            if (role == null || role.getStatus() == null || role.getStatus() != 1) {
                continue; // 禁用角色（及其父链）不计入
            }
            chain.put(roleId, role);
            if (role.getParentId() != null && role.getParentId() != 0L) {
                queue.add(role.getParentId());
            }
        }
        return chain;
    }

    /**
     * 聚合角色集合的权限码并集（仅 status=1 的权限项）。
     *
     * @param roleIds 角色链角色 id 集合
     * @return 权限码并集（MENU 路由码 + OP 操作码）
     */
    private Set<String> loadPermCodes(Set<Long> roleIds) {
        if (roleIds.isEmpty()) {
            return Set.of();
        }
        List<SysRolePermission> rolePerms = sysRolePermissionMapper.selectList(
                new LambdaQueryWrapper<SysRolePermission>().in(SysRolePermission::getRoleId, roleIds));
        if (rolePerms.isEmpty()) {
            return Set.of();
        }
        Set<Long> permIds = new LinkedHashSet<>();
        for (SysRolePermission rp : rolePerms) {
            if (rp.getPermissionId() != null) {
                permIds.add(rp.getPermissionId());
            }
        }
        Set<String> permCodes = new TreeSet<>();
        if (!permIds.isEmpty()) {
            List<SysPermission> perms = sysPermissionMapper.selectList(
                    new LambdaQueryWrapper<SysPermission>()
                            .in(SysPermission::getId, permIds)
                            .eq(SysPermission::getStatus, 1));
            for (SysPermission perm : perms) {
                if (perm.getCode() != null) {
                    permCodes.add(perm.getCode());
                }
            }
        }
        return permCodes;
    }

    /**
     * 实体转菜单节点 VO。
     *
     * @param perm MENU 权限实体
     * @return 菜单节点
     */
    private MenuNode toNode(SysPermission perm) {
        return new MenuNode(perm.getId(), perm.getCode(), perm.getName(),
                perm.getPath(), perm.getIcon(), perm.getSort());
    }

    /**
     * DB data_scope 字符串映射为 {@link DataScope} 枚举（评审整改 A8）。
     *
     * <p>未知值（脏数据/拼写漂移）兜底 {@link DataScope#NONE}（最严口径，
     * 宁可不可见不可越权）并 log.warn 留排查线索。</p>
     *
     * @param raw DB 存储字符串（ALL/SELF/NONE，大小写不敏感；null/空视为 NONE）
     * @return 对应枚举（永不返回 null）
     */
    private static DataScope parseDataScope(String raw) {
        if (raw == null || raw.isBlank()) {
            return DataScope.NONE;
        }
        try {
            return DataScope.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            log.warn("[authz] unknown data_scope value: {}, fallback to NONE", raw);
            return DataScope.NONE;
        }
    }
}
