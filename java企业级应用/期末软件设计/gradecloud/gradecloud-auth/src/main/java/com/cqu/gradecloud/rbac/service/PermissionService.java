package com.cqu.gradecloud.rbac.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.common.PageResult;
import com.cqu.gradecloud.api.support.RemoteAuditPublisher;
import com.cqu.gradecloud.rbac.dto.PermissionPageQuery;
import com.cqu.gradecloud.rbac.dto.PermissionSaveDTO;
import com.cqu.gradecloud.rbac.entity.SysPermission;
import com.cqu.gradecloud.rbac.entity.SysRolePermission;
import com.cqu.gradecloud.rbac.mapper.SysPermissionMapper;
import com.cqu.gradecloud.rbac.mapper.SysRolePermissionMapper;
import com.cqu.gradecloud.rbac.vo.PermissionVO;
import com.cqu.gradecloud.security.RequiresPermission;
import com.cqu.gradecloud.support.AuthorizationFacade;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 权限管理 Service（M3，/api/rbac/permissions，权限码 rbac:perm）。
 *
 * <p>保护规则（implement.md M3）：MENU 类型必须携带 path；有子权限或被
 * sys_role_permission 引用禁删（409）；code 唯一（409）；type 仅 MENU/OP（400）。</p>
 *
 * <p>缓存失效口径：权限项是所有用户权限快照的底层原料（code 变更直接改变
 * 权限码语义、status 变更改变聚合结果），受影响用户集合不可枚举，
 * 增删改一律 {@link AuthorizationFacade#evictAllUsers()} 一刀切（坑 7 收口）。</p>
 *
 * @author 20240395严浩睿
 */
@Service
public class PermissionService {

    /** 权限类型：菜单 */
    private static final String TYPE_MENU = "MENU";

    /** 权限类型：操作 */
    private static final String TYPE_OP = "OP";

    /** 权限 Mapper */
    private final SysPermissionMapper sysPermissionMapper;

    /** 角色-权限 Mapper（删除引用校验） */
    private final SysRolePermissionMapper sysRolePermissionMapper;

    /** 权限聚合外观（缓存失效收口，坑 7） */
    private final AuthorizationFacade authorizationFacade;

    /** 审计事件发布器 */
    private final RemoteAuditPublisher auditPublisher;

    /**
     * 构造注入全部依赖。
     *
     * @param sysPermissionMapper     权限 Mapper
     * @param sysRolePermissionMapper 角色-权限 Mapper
     * @param authorizationFacade     权限聚合外观
     * @param auditPublisher          审计事件发布器
     */
    public PermissionService(SysPermissionMapper sysPermissionMapper,
                             SysRolePermissionMapper sysRolePermissionMapper,
                             AuthorizationFacade authorizationFacade,
                             RemoteAuditPublisher auditPublisher) {
        this.sysPermissionMapper = sysPermissionMapper;
        this.sysRolePermissionMapper = sysRolePermissionMapper;
        this.authorizationFacade = authorizationFacade;
        this.auditPublisher = auditPublisher;
    }

    /**
     * 全量权限树（MENU + OP 两级通用树，角色授权页 el-tree 数据源）。
     *
     * <p>sort 升序、id 升序稳定排序；parentId=0 或父缺失的节点提升为根
     * （脏数据容错，孤儿不丢）。</p>
     *
     * @return 权限树（永不返回 null）
     */
    public List<PermissionVO> tree() {
        List<SysPermission> all = sysPermissionMapper.selectList(
                new LambdaQueryWrapper<SysPermission>()
                        .orderByAsc(SysPermission::getSort)
                        .orderByAsc(SysPermission::getId));
        Map<Long, PermissionVO> nodeById = new LinkedHashMap<>();
        for (SysPermission perm : all) {
            nodeById.put(perm.getId(), toVO(perm));
        }
        List<PermissionVO> roots = new ArrayList<>();
        for (SysPermission perm : all) {
            PermissionVO node = nodeById.get(perm.getId());
            Long parentId = perm.getParentId();
            PermissionVO parent = parentId == null ? null : nodeById.get(parentId);
            if (parent == null || parentId == 0L) {
                roots.add(node);
            } else {
                parent.getChildren().add(node);
            }
        }
        return roots;
    }

    /**
     * 分页查询权限列表（type 精确 + keyword 模糊过滤）。
     *
     * @param query 分页查询参数
     * @return 权限分页（平铺，无 children）
     */
    public PageResult<PermissionVO> page(PermissionPageQuery query) {
        LambdaQueryWrapper<SysPermission> wrapper = new LambdaQueryWrapper<>();
        if (query.getType() != null && !query.getType().isBlank()) {
            wrapper.eq(SysPermission::getType, query.getType().trim().toUpperCase());
        }
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = query.getKeyword().trim();
            wrapper.and(w -> w.like(SysPermission::getCode, kw).or().like(SysPermission::getName, kw));
        }
        wrapper.orderByAsc(SysPermission::getSort).orderByAsc(SysPermission::getId);
        Page<SysPermission> page =
                sysPermissionMapper.selectPage(new Page<>(query.getPage(), query.getSize()), wrapper);
        List<PermissionVO> records = page.getRecords().stream().map(this::toVO).collect(Collectors.toList());
        return PageResult.of(records, page.getTotal(), page.getSize(), page.getCurrent());
    }

    /**
     * 新增权限项（code 唯一；MENU 必填 path；父节点须存在）。
     *
     * @param dto 新增请求体
     * @return 新权限 VO
     * @throws BizException type 非法/MENU 缺 path/父不存在 400 / code 冲突 409
     */
    @RequiresPermission("rbac:perm")
    @Transactional
    public PermissionVO create(PermissionSaveDTO dto) {
        long begin = RemoteAuditPublisher.nowNanos();
        validateSaveDTO(dto);
        if (countByCode(dto.getCode(), null) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "权限码已存在：" + dto.getCode());
        }
        SysPermission perm = new SysPermission();
        applySaveDTO(perm, dto);
        sysPermissionMapper.insert(perm);
        // 权限是全部用户快照的底层原料，新增也可能被随即授权，统一 evictAllUsers
        authorizationFacade.evictAllUsers();
        auditPublisher.publishSuccess("rbac", "perm.create",
                "code=" + perm.getCode() + ",permId=" + perm.getId(), begin);
        return toVO(perm);
    }

    /**
     * 修改权限项（code 唯一性排除自身；parentId 不能指向自己）。
     *
     * @param id  权限 id
     * @param dto 修改请求体
     * @return 修改后的权限 VO
     * @throws BizException 权限不存在 404 / 校验失败 400 / code 冲突 409
     */
    @RequiresPermission("rbac:perm")
    @Transactional
    public PermissionVO update(Long id, PermissionSaveDTO dto) {
        long begin = RemoteAuditPublisher.nowNanos();
        SysPermission perm = requirePermission(id);
        validateSaveDTO(dto);
        if (dto.getParentId() != null && dto.getParentId().equals(id)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "父权限不能指向自身");
        }
        if (countByCode(dto.getCode(), id) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "权限码已存在：" + dto.getCode());
        }
        applySaveDTO(perm, dto);
        sysPermissionMapper.updateById(perm);
        // code/type/status 变更直接改变全部用户快照语义：一刀切失效
        authorizationFacade.evictAllUsers();
        auditPublisher.publishSuccess("rbac", "perm.update", "permId=" + id, begin);
        return toVO(perm);
    }

    /**
     * 删除权限项：有子权限或被 sys_role_permission 引用禁删（409）。
     *
     * @param id 权限 id
     * @throws BizException 权限不存在 404 / 有子权限或被引用 409
     */
    @RequiresPermission("rbac:perm")
    @Transactional
    public void delete(Long id) {
        long begin = RemoteAuditPublisher.nowNanos();
        requirePermission(id);
        long children = sysPermissionMapper.selectCount(
                new LambdaQueryWrapper<SysPermission>().eq(SysPermission::getParentId, id));
        if (children > 0) {
            throw new BizException(ErrorCode.CONFLICT, "权限存在 " + children + " 个子权限，禁止删除");
        }
        long refs = sysRolePermissionMapper.selectCount(
                new LambdaQueryWrapper<SysRolePermission>().eq(SysRolePermission::getPermissionId, id));
        if (refs > 0) {
            throw new BizException(ErrorCode.CONFLICT, "权限被 " + refs + " 个角色引用，禁止删除");
        }
        sysPermissionMapper.deleteById(id);
        authorizationFacade.evictAllUsers();
        auditPublisher.publishSuccess("rbac", "perm.delete", "permId=" + id, begin);
    }

    /**
     * 新增/修改通用校验：type 取值、MENU 必填 path、父节点存在性、status 取值。
     *
     * @param dto 保存请求体
     * @throws BizException 校验失败（400）
     */
    private void validateSaveDTO(PermissionSaveDTO dto) {
        String type = dto.getType() == null ? "" : dto.getType().trim().toUpperCase();
        if (!TYPE_MENU.equals(type) && !TYPE_OP.equals(type)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "type 仅支持 MENU/OP");
        }
        if (TYPE_MENU.equals(type) && (dto.getPath() == null || dto.getPath().isBlank())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "MENU 类型必须填写前端路由 path");
        }
        if (dto.getParentId() != null && dto.getParentId() != 0L
                && sysPermissionMapper.selectById(dto.getParentId()) == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "父权限不存在：id=" + dto.getParentId());
        }
        if (dto.getStatus() != null && dto.getStatus() != 0 && dto.getStatus() != 1) {
            throw new BizException(ErrorCode.BAD_REQUEST, "status 仅支持 0（禁用）/1（启用）");
        }
    }

    /**
     * 把请求体字段应用到实体（新增与修改共用）。
     *
     * @param perm 权限实体
     * @param dto  保存请求体
     */
    private void applySaveDTO(SysPermission perm, PermissionSaveDTO dto) {
        perm.setCode(dto.getCode());
        perm.setName(dto.getName());
        perm.setType(dto.getType().trim().toUpperCase());
        perm.setParentId(dto.getParentId() == null ? 0L : dto.getParentId());
        // MENU 才有路由 path 语义，OP 一律置空保持数据干净
        perm.setPath(TYPE_MENU.equals(perm.getType()) ? dto.getPath() : null);
        perm.setIcon(dto.getIcon());
        perm.setSort(dto.getSort() == null ? 0 : dto.getSort());
        perm.setStatus(dto.getStatus() == null ? 1 : dto.getStatus());
    }

    /**
     * 按权限码统计行数（唯一性校验，可排除自身 id）。
     *
     * @param code        权限码
     * @param excludeSelf 排除的权限 id（新增传 null）
     * @return 行数
     */
    private long countByCode(String code, Long excludeSelf) {
        LambdaQueryWrapper<SysPermission> wrapper = new LambdaQueryWrapper<SysPermission>()
                .eq(SysPermission::getCode, code);
        if (excludeSelf != null) {
            wrapper.ne(SysPermission::getId, excludeSelf);
        }
        return sysPermissionMapper.selectCount(wrapper);
    }

    /**
     * 加载权限或抛 404。
     *
     * @param id 权限 id
     * @return 权限实体
     * @throws BizException 权限不存在（404）
     */
    private SysPermission requirePermission(Long id) {
        SysPermission perm = sysPermissionMapper.selectById(id);
        if (perm == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "权限不存在：id=" + id);
        }
        return perm;
    }

    /**
     * 实体转 VO。
     *
     * @param perm 权限实体
     * @return 权限 VO
     */
    private PermissionVO toVO(SysPermission perm) {
        PermissionVO vo = new PermissionVO();
        vo.setId(perm.getId());
        vo.setCode(perm.getCode());
        vo.setName(perm.getName());
        vo.setType(perm.getType());
        vo.setParentId(perm.getParentId());
        vo.setPath(perm.getPath());
        vo.setIcon(perm.getIcon());
        vo.setSort(perm.getSort());
        vo.setStatus(perm.getStatus());
        vo.setCreatedAt(perm.getCreatedAt());
        return vo;
    }

}
