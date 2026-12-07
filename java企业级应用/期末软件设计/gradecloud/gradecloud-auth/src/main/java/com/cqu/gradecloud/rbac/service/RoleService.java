package com.cqu.gradecloud.rbac.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.common.RoleCode;
import com.cqu.gradecloud.common.PageResult;
import com.cqu.gradecloud.api.support.RemoteAuditPublisher;
import com.cqu.gradecloud.rbac.dto.RolePageQuery;
import com.cqu.gradecloud.rbac.dto.RolePermissionAssignDTO;
import com.cqu.gradecloud.rbac.dto.RoleSaveDTO;
import com.cqu.gradecloud.rbac.entity.SysPermission;
import com.cqu.gradecloud.rbac.entity.SysRole;
import com.cqu.gradecloud.rbac.entity.SysRolePermission;
import com.cqu.gradecloud.rbac.entity.SysUserRole;
import com.cqu.gradecloud.rbac.mapper.SysPermissionMapper;
import com.cqu.gradecloud.rbac.mapper.SysRoleMapper;
import com.cqu.gradecloud.rbac.mapper.SysRolePermissionMapper;
import com.cqu.gradecloud.rbac.mapper.SysUserRoleMapper;
import com.cqu.gradecloud.rbac.vo.RoleVO;
import com.cqu.gradecloud.security.DataScope;
import com.cqu.gradecloud.security.RequiresPermission;
import com.cqu.gradecloud.support.AuthorizationFacade;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * 角色管理 Service（M3，/api/rbac/roles，权限码 rbac:role）。
 *
 * <p>保护规则（implement.md M3）：内置角色 ADMIN/TEACHER/STUDENT（按 code 判定）
 * 禁改禁删；被用户绑定或有子角色禁删（409）；data_scope 取值以
 * {@link DataScope} 枚举校验（400）。</p>
 *
 * <p>缓存失效口径（坑 7，收口在 AuthorizationFacade）：</p>
 * <ul>
 *   <li>角色自身变更（dataScope/status/删除）→ 影响的恰好是绑定该角色的用户，
 *       用 {@link AuthorizationFacade#evictUsers} 精确失效（集合已知且通常很小）；</li>
 *   <li>角色授权变更（role_permission 先删后插）→ 影响持有该角色的全部用户，
 *       且权限码语义整体可能翻转，用 {@link AuthorizationFacade#evictAllUsers()}
 *       一刀切（集合虽可枚举，但授权场景宁可全量冷启动也不漏失效）。</li>
 * </ul>
 *
 * @author 20240395严浩睿
 */
@Service
public class RoleService {

    /** 内置角色码集合（禁改禁删，按 code 判定） */
    private static final Set<String> BUILTIN_CODES = Set.of(RoleCode.ADMIN, RoleCode.TEACHER, RoleCode.STUDENT);

    /** 角色 Mapper */
    private final SysRoleMapper sysRoleMapper;

    /** 用户-角色 Mapper（绑定计数与受影响用户集合） */
    private final SysUserRoleMapper sysUserRoleMapper;

    /** 角色-权限 Mapper（授权变更） */
    private final SysRolePermissionMapper sysRolePermissionMapper;

    /** 权限 Mapper（授权 id 存在性校验、权限码查询） */
    private final SysPermissionMapper sysPermissionMapper;

    /** 权限聚合外观（缓存失效收口，坑 7） */
    private final AuthorizationFacade authorizationFacade;

    /** 审计事件发布器 */
    private final RemoteAuditPublisher auditPublisher;

    /**
     * 构造注入全部依赖。
     *
     * @param sysRoleMapper           角色 Mapper
     * @param sysUserRoleMapper       用户-角色 Mapper
     * @param sysRolePermissionMapper 角色-权限 Mapper
     * @param sysPermissionMapper     权限 Mapper
     * @param authorizationFacade     权限聚合外观
     * @param auditPublisher          审计事件发布器
     */
    public RoleService(SysRoleMapper sysRoleMapper,
                       SysUserRoleMapper sysUserRoleMapper,
                       SysRolePermissionMapper sysRolePermissionMapper,
                       SysPermissionMapper sysPermissionMapper,
                       AuthorizationFacade authorizationFacade,
                       RemoteAuditPublisher auditPublisher) {
        this.sysRoleMapper = sysRoleMapper;
        this.sysUserRoleMapper = sysUserRoleMapper;
        this.sysRolePermissionMapper = sysRolePermissionMapper;
        this.sysPermissionMapper = sysPermissionMapper;
        this.authorizationFacade = authorizationFacade;
        this.auditPublisher = auditPublisher;
    }

    /**
     * 分页查询角色列表（VO 带绑定用户数与权限码数，批量两查组装）。
     *
     * @param query 分页查询参数
     * @return 角色分页
     */
    public PageResult<RoleVO> page(RolePageQuery query) {
        LambdaQueryWrapper<SysRole> wrapper = new LambdaQueryWrapper<>();
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = query.getKeyword().trim();
            wrapper.and(w -> w.like(SysRole::getCode, kw).or().like(SysRole::getName, kw));
        }
        if (query.getStatus() != null) {
            wrapper.eq(SysRole::getStatus, query.getStatus());
        }
        wrapper.orderByAsc(SysRole::getId);
        Page<SysRole> page = sysRoleMapper.selectPage(new Page<>(query.getPage(), query.getSize()), wrapper);

        List<Long> roleIds = page.getRecords().stream().map(SysRole::getId).collect(Collectors.toList());
        Map<Long, Long> userCounts = countGroupBy(true, roleIds);
        Map<Long, Long> permCounts = countGroupBy(false, roleIds);
        List<RoleVO> records = page.getRecords().stream()
                .map(role -> toVO(role,
                        userCounts.getOrDefault(role.getId(), 0L),
                        permCounts.getOrDefault(role.getId(), 0L)))
                .collect(Collectors.toList());
        return PageResult.of(records, page.getTotal(), page.getSize(), page.getCurrent());
    }

    /**
     * 新增角色（code 唯一；data_scope 枚举校验）。
     *
     * @param dto 新增请求体
     * @return 新角色 VO
     * @throws BizException 角色码已存在 409 / data_scope 非法 400 / status 非法 400
     */
    @RequiresPermission("rbac:role")
    @Transactional
    public RoleVO create(RoleSaveDTO dto) {
        long begin = RemoteAuditPublisher.nowNanos();
        validateDataScope(dto.getDataScope());
        validateStatus(dto.getStatus());
        if (countByCode(dto.getCode(), null) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "角色码已存在：" + dto.getCode());
        }
        SysRole role = new SysRole();
        role.setCode(dto.getCode());
        role.setName(dto.getName());
        role.setParentId(dto.getParentId() == null ? 0L : dto.getParentId());
        role.setDataScope(dto.getDataScope().trim().toUpperCase());
        role.setStatus(dto.getStatus() == null ? 1 : dto.getStatus());
        role.setRemark(dto.getRemark());
        sysRoleMapper.insert(role);
        auditPublisher.publishSuccess("rbac", "role.create",
                "code=" + role.getCode() + ",roleId=" + role.getId(), begin);
        return toVO(role, 0L, 0L);
    }

    /**
     * 修改角色：内置角色禁改；code 唯一性排除自身。
     *
     * <p>角色 dataScope/status 变更影响绑定该角色的全部用户快照，
     * 用 evictUsers(绑定用户集合) 精确失效（见类 Javadoc 缓存失效口径）。</p>
     *
     * @param id  角色 id
     * @param dto 修改请求体
     * @return 修改后的角色 VO
     * @throws BizException 角色不存在 404 / 内置角色 400 / 角色码冲突 409 / 取值非法 400
     */
    @RequiresPermission("rbac:role")
    @Transactional
    public RoleVO update(Long id, RoleSaveDTO dto) {
        long begin = RemoteAuditPublisher.nowNanos();
        SysRole role = requireRole(id);
        if (BUILTIN_CODES.contains(role.getCode())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "内置角色禁止修改：" + role.getCode());
        }
        validateDataScope(dto.getDataScope());
        validateStatus(dto.getStatus());
        if (countByCode(dto.getCode(), id) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "角色码已存在：" + dto.getCode());
        }
        // 父角色自指/成环校验（评审整改 C1，参照 PermissionService 同款 + 成环链路遍历）：
        // 允许 dirty 链上死循环（上限步数兜底），只要链路能回到本角色即判成环
        validateParentNoCycle(id, dto.getParentId());
        role.setCode(dto.getCode());
        role.setName(dto.getName());
        if (dto.getParentId() != null) {
            role.setParentId(dto.getParentId());
        }
        role.setDataScope(dto.getDataScope().trim().toUpperCase());
        if (dto.getStatus() != null) {
            role.setStatus(dto.getStatus());
        }
        role.setRemark(dto.getRemark());
        sysRoleMapper.updateById(role);
        // dataScope/status 变更影响绑定用户快照：精确失效该角色下的全部用户
        authorizationFacade.evictUsers(loadBoundUserIds(id));
        auditPublisher.publishSuccess("rbac", "role.update", "roleId=" + id, begin);
        return toVO(role, null, null);
    }

    /**
     * 删除角色：内置禁删；被用户绑定或有子角色禁删（409）。
     *
     * @param id 角色 id
     * @throws BizException 角色不存在 404 / 内置角色 400 / 被绑定或有子角色 409
     */
    @RequiresPermission("rbac:role")
    @Transactional
    public void delete(Long id) {
        long begin = RemoteAuditPublisher.nowNanos();
        SysRole role = requireRole(id);
        if (BUILTIN_CODES.contains(role.getCode())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "内置角色禁止删除：" + role.getCode());
        }
        long boundUsers = sysUserRoleMapper.selectCount(
                new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getRoleId, id));
        if (boundUsers > 0) {
            throw new BizException(ErrorCode.CONFLICT, "角色已绑定 " + boundUsers + " 个用户，禁止删除");
        }
        long children = sysRoleMapper.selectCount(
                new LambdaQueryWrapper<SysRole>().eq(SysRole::getParentId, id));
        if (children > 0) {
            throw new BizException(ErrorCode.CONFLICT, "角色存在 " + children + " 个子角色，禁止删除");
        }
        sysRolePermissionMapper.delete(
                new LambdaQueryWrapper<SysRolePermission>().eq(SysRolePermission::getRoleId, id));
        sysRoleMapper.deleteById(id);
        // 删除前已校验无绑定用户，evictUsers 防御性调用（并发绑定的窗口兜底）
        authorizationFacade.evictUsers(loadBoundUserIds(id));
        auditPublisher.publishSuccess("rbac", "role.delete", "roleId=" + id, begin);
    }

    /**
     * 角色授权（全量覆盖：先删后插，空数组即清空授权）。
     *
     * <p>变更影响持有该角色的全部用户的权限快照，且权限码语义可能整体翻转，
     * 用 evictAllUsers() 一刀切失效（见类 Javadoc 缓存失效口径）。</p>
     *
     * @param id  角色 id
     * @param dto 目标权限 id 全集
     * @throws BizException 角色不存在 404 / 权限 id 不存在 400
     */
    @RequiresPermission("rbac:role")
    @Transactional
    public void assignPermissions(Long id, RolePermissionAssignDTO dto) {
        long begin = RemoteAuditPublisher.nowNanos();
        SysRole role = requireRole(id);
        Set<Long> distinctIds = new LinkedHashSet<>(dto.getPermissionIds());
        if (!distinctIds.isEmpty()) {
            List<SysPermission> perms = sysPermissionMapper.selectBatchIds(distinctIds);
            if (perms.size() != distinctIds.size()) {
                throw new BizException(ErrorCode.BAD_REQUEST, "存在不存在的权限 id");
            }
        }
        sysRolePermissionMapper.delete(
                new LambdaQueryWrapper<SysRolePermission>().eq(SysRolePermission::getRoleId, id));
        for (Long permId : distinctIds) {
            SysRolePermission rp = new SysRolePermission();
            rp.setRoleId(id);
            rp.setPermissionId(permId);
            sysRolePermissionMapper.insert(rp);
        }
        // 授权变更影响全部持有该角色的用户：受影响集合语义模糊（权限码整体翻转），
        // 一刀切 evictAllUsers 保证不漏失效（短暂缓存冷启动可接受）
        authorizationFacade.evictAllUsers();
        auditPublisher.publishSuccess("rbac", "role.permissions",
                "roleId=" + id + ",count=" + distinctIds.size(), begin);
    }

    /**
     * 查询角色已授权限 id 列表（前端权限树叶子按 id 勾选回显，评审整改 A4）。
     *
     * <p>整改前返回权限码字符串列表，前端拿码去匹配权限树的 id 叶子恒不命中
     * （回显错位：打开对话框全不勾，误点保存即清空该角色全部授权）——
     * 现直接返回 {@code sys_role_permission.permission_id} 集合（升序去重），
     * 与权限树节点 id 同口径；前端保留防御性归一。</p>
     *
     * @param id 角色 id
     * @return 已授权限 id 集合（升序去重）
     * @throws BizException 角色不存在 404
     */
    @RequiresPermission("rbac:role")
    public List<Long> listPermissions(Long id) {
        requireRole(id);
        List<SysRolePermission> links = sysRolePermissionMapper.selectList(
                new LambdaQueryWrapper<SysRolePermission>().eq(SysRolePermission::getRoleId, id));
        if (links.isEmpty()) {
            return Collections.emptyList();
        }
        TreeSet<Long> permIds = links.stream().map(SysRolePermission::getPermissionId)
                .filter(pid -> pid != null && pid != 0L)
                .collect(Collectors.toCollection(TreeSet::new));
        return new ArrayList<>(permIds);
    }

    /**
     * 父角色自指/成环校验（评审整改 C1，参照 PermissionService 自指校验同款）。
     *
     * <p>规则：parentId 不能指向自身；沿父链向上遍历，若回到本角色即成环
     * （遍历上限 100 层兜底存量脏数据死链）；parentId 为空或 0（根）不校验。</p>
     *
     * @param selfId   本角色 id
     * @param parentId 目标父角色 id（可空）
     * @throws BizException 自指或成环（400）
     */
    private void validateParentNoCycle(Long selfId, Long parentId) {
        if (parentId == null || parentId == 0L) {
            return;
        }
        if (parentId.equals(selfId)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "父角色不能指向自身");
        }
        Long cursor = parentId;
        for (int depth = 0; depth < 100 && cursor != null && cursor != 0L; depth++) {
            if (cursor.equals(selfId)) {
                throw new BizException(ErrorCode.BAD_REQUEST, "父角色链路成环，禁止设置");
            }
            SysRole parent = sysRoleMapper.selectById(cursor);
            cursor = parent == null ? null : parent.getParentId();
        }
    }

    /**
     * 统计指定角色 id 集合在某关联表的分组行数（selectMaps + group by）。
     *
     * <p>用于角色列表 VO 的 userCount/permCount 批量统计，避免逐行 count（N+1）。</p>
     *
     * @param countUsers true 统计 sys_user_role（绑定用户数）；false 统计 sys_role_permission
     * @param roleIds    角色 id 集合
     * @return roleId -> 行数
     */
    private Map<Long, Long> countGroupBy(boolean countUsers, List<Long> roleIds) {
        if (roleIds.isEmpty()) {
            return Map.of();
        }
        List<Map<String, Object>> rows;
        if (countUsers) {
            QueryWrapper<SysUserRole> wrapper = new QueryWrapper<>();
            wrapper.select("role_id", "COUNT(*) AS cnt").in("role_id", roleIds).groupBy("role_id");
            rows = sysUserRoleMapper.selectMaps(wrapper);
        } else {
            QueryWrapper<SysRolePermission> wrapper = new QueryWrapper<>();
            wrapper.select("role_id", "COUNT(*) AS cnt").in("role_id", roleIds).groupBy("role_id");
            rows = sysRolePermissionMapper.selectMaps(wrapper);
        }
        return rows.stream().collect(Collectors.toMap(
                row -> ((Number) row.get("role_id")).longValue(),
                row -> ((Number) row.get("cnt")).longValue(),
                (a, b) -> a));
    }

    /**
     * 加载绑定某角色的全部用户 id（缓存精确失效与删除校验用）。
     *
     * @param roleId 角色 id
     * @return 绑定用户 id 集合
     */
    private Set<Long> loadBoundUserIds(Long roleId) {
        return sysUserRoleMapper.selectList(
                        new LambdaQueryWrapper<SysUserRole>().eq(SysUserRole::getRoleId, roleId))
                .stream().map(SysUserRole::getUserId).filter(uid -> uid != null && uid != 0L)
                .collect(Collectors.toSet());
    }

    /**
     * 按角色码统计行数（唯一性校验，可排除自身 id）。
     *
     * @param code        角色码
     * @param excludeSelf 排除的角色 id（新增传 null）
     * @return 行数
     */
    private long countByCode(String code, Long excludeSelf) {
        LambdaQueryWrapper<SysRole> wrapper = new LambdaQueryWrapper<SysRole>()
                .eq(SysRole::getCode, code);
        if (excludeSelf != null) {
            wrapper.ne(SysRole::getId, excludeSelf);
        }
        return sysRoleMapper.selectCount(wrapper);
    }

    /**
     * 加载角色或抛 404。
     *
     * @param id 角色 id
     * @return 角色实体
     * @throws BizException 角色不存在（404）
     */
    private SysRole requireRole(Long id) {
        SysRole role = sysRoleMapper.selectById(id);
        if (role == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "角色不存在：id=" + id);
        }
        return role;
    }

    /**
     * 校验 data_scope 取值（DataScope 枚举三值，大小写不敏感）。
     *
     * @param dataScope 数据权限范围
     * @throws BizException 非法取值（400）
     */
    private void validateDataScope(String dataScope) {
        if (dataScope == null || dataScope.isBlank()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "data_scope 不能为空");
        }
        try {
            DataScope.valueOf(dataScope.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new BizException(ErrorCode.BAD_REQUEST, "data_scope 仅支持 ALL/SELF/NONE");
        }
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
     * 实体转 VO（计数可空：update 场景不重复统计）。
     *
     * @param role      角色实体
     * @param userCount 绑定用户数（null 表示不统计）
     * @param permCount 权限码数（null 表示不统计）
     * @return 角色 VO
     */
    private RoleVO toVO(SysRole role, Long userCount, Long permCount) {
        RoleVO vo = new RoleVO();
        vo.setId(role.getId());
        vo.setCode(role.getCode());
        vo.setName(role.getName());
        vo.setParentId(role.getParentId());
        vo.setDataScope(role.getDataScope());
        vo.setStatus(role.getStatus());
        vo.setRemark(role.getRemark());
        vo.setCreatedAt(role.getCreatedAt());
        vo.setUserCount(userCount);
        vo.setPermCount(permCount);
        return vo;
    }

}
