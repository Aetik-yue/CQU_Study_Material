package com.cqu.gradecloud.rbac.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.common.PageQuery;
import com.cqu.gradecloud.common.PageResult;
import com.cqu.gradecloud.api.support.RemoteAuditPublisher;
import com.cqu.gradecloud.rbac.dto.ResourceSaveDTO;
import com.cqu.gradecloud.rbac.entity.SysResource;
import com.cqu.gradecloud.rbac.mapper.SysResourceMapper;
import com.cqu.gradecloud.rbac.vo.ResourceVO;
import com.cqu.gradecloud.security.RequiresPermission;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 接口资源管理 Service（M3，/api/rbac/resources，权限码 rbac:res）。
 *
 * <p>sys_resource 表标准 CRUD。<strong>plan 口径（类契约必须与实现一致）</strong>：
 * 资源管理仅用于管理页演示与资源级校验登记，<strong>不承载 URL 到权限码的映射</strong>
 * ——映射单一事实源是 {@code PermissionInterceptor.RULES}（plan §5.1 表注），
 * 因此本 Service 不做"资源变更后鉴权行为变化"的缓存失效（资源行不参与权限聚合）。</p>
 *
 * @author 20240395严浩睿
 */
@Service
public class ResourceService {

    /** 资源 Mapper */
    private final SysResourceMapper sysResourceMapper;

    /** 审计事件发布器 */
    private final RemoteAuditPublisher auditPublisher;

    /**
     * 构造注入。
     *
     * @param sysResourceMapper 资源 Mapper
     * @param auditPublisher    审计事件发布器
     */
    public ResourceService(SysResourceMapper sysResourceMapper, RemoteAuditPublisher auditPublisher) {
        this.sysResourceMapper = sysResourceMapper;
        this.auditPublisher = auditPublisher;
    }

    /**
     * 分页查询资源列表（keyword 对 code/name/url 模糊匹配）。
     *
     * @param query 分页查询参数（复用 PageQuery）
     * @return 资源分页
     */
    public PageResult<ResourceVO> page(PageQuery query) {
        LambdaQueryWrapper<SysResource> wrapper = new LambdaQueryWrapper<>();
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = query.getKeyword().trim();
            wrapper.and(w -> w.like(SysResource::getCode, kw)
                    .or().like(SysResource::getName, kw)
                    .or().like(SysResource::getUrl, kw));
        }
        wrapper.orderByAsc(SysResource::getId);
        Page<SysResource> page =
                sysResourceMapper.selectPage(new Page<>(query.getPage(), query.getSize()), wrapper);
        List<ResourceVO> records = page.getRecords().stream().map(this::toVO).collect(Collectors.toList());
        return PageResult.of(records, page.getTotal(), page.getSize(), page.getCurrent());
    }

    /**
     * 新增资源（code 唯一）。
     *
     * @param dto 新增请求体
     * @return 新资源 VO
     * @throws BizException 资源码已存在 409 / status 非法 400
     */
    @RequiresPermission("rbac:res")
    @Transactional
    public ResourceVO create(ResourceSaveDTO dto) {
        long begin = RemoteAuditPublisher.nowNanos();
        validateStatus(dto.getStatus());
        if (countByCode(dto.getCode(), null) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "资源码已存在：" + dto.getCode());
        }
        SysResource resource = new SysResource();
        applySaveDTO(resource, dto);
        sysResourceMapper.insert(resource);
        auditPublisher.publishSuccess("rbac", "res.create",
                "code=" + resource.getCode() + ",resId=" + resource.getId(), begin);
        return toVO(resource);
    }

    /**
     * 修改资源（code 唯一性排除自身）。
     *
     * @param id  资源 id
     * @param dto 修改请求体
     * @return 修改后的资源 VO
     * @throws BizException 资源不存在 404 / 资源码冲突 409 / status 非法 400
     */
    @RequiresPermission("rbac:res")
    @Transactional
    public ResourceVO update(Long id, ResourceSaveDTO dto) {
        long begin = RemoteAuditPublisher.nowNanos();
        SysResource resource = requireResource(id);
        validateStatus(dto.getStatus());
        if (countByCode(dto.getCode(), id) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "资源码已存在：" + dto.getCode());
        }
        applySaveDTO(resource, dto);
        sysResourceMapper.updateById(resource);
        auditPublisher.publishSuccess("rbac", "res.update", "resId=" + id, begin);
        return toVO(resource);
    }

    /**
     * 删除资源（sys_resource 无下游引用，直接删除）。
     *
     * @param id 资源 id
     * @throws BizException 资源不存在 404
     */
    @RequiresPermission("rbac:res")
    @Transactional
    public void delete(Long id) {
        long begin = RemoteAuditPublisher.nowNanos();
        requireResource(id);
        sysResourceMapper.deleteById(id);
        auditPublisher.publishSuccess("rbac", "res.delete", "resId=" + id, begin);
    }

    /**
     * 把请求体字段应用到实体（method 归一化大写，空串视为不限方法）。
     *
     * @param resource 资源实体
     * @param dto      保存请求体
     */
    private void applySaveDTO(SysResource resource, ResourceSaveDTO dto) {
        resource.setCode(dto.getCode());
        resource.setName(dto.getName());
        resource.setUrl(dto.getUrl());
        resource.setMethod(dto.getMethod() == null || dto.getMethod().isBlank()
                ? null : dto.getMethod().trim().toUpperCase());
        resource.setStatus(dto.getStatus() == null ? 1 : dto.getStatus());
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
     * 按资源码统计行数（唯一性校验，可排除自身 id）。
     *
     * @param code        资源码
     * @param excludeSelf 排除的资源 id（新增传 null）
     * @return 行数
     */
    private long countByCode(String code, Long excludeSelf) {
        LambdaQueryWrapper<SysResource> wrapper = new LambdaQueryWrapper<SysResource>()
                .eq(SysResource::getCode, code);
        if (excludeSelf != null) {
            wrapper.ne(SysResource::getId, excludeSelf);
        }
        return sysResourceMapper.selectCount(wrapper);
    }

    /**
     * 加载资源或抛 404。
     *
     * @param id 资源 id
     * @return 资源实体
     * @throws BizException 资源不存在（404）
     */
    private SysResource requireResource(Long id) {
        SysResource resource = sysResourceMapper.selectById(id);
        if (resource == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "资源不存在：id=" + id);
        }
        return resource;
    }

    /**
     * 实体转 VO。
     *
     * @param resource 资源实体
     * @return 资源 VO
     */
    private ResourceVO toVO(SysResource resource) {
        ResourceVO vo = new ResourceVO();
        vo.setId(resource.getId());
        vo.setCode(resource.getCode());
        vo.setName(resource.getName());
        vo.setUrl(resource.getUrl());
        vo.setMethod(resource.getMethod());
        vo.setStatus(resource.getStatus());
        vo.setCreatedAt(resource.getCreatedAt());
        return vo;
    }

}
