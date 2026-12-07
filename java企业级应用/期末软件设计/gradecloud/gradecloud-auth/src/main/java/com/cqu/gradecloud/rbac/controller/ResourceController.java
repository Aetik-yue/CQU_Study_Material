package com.cqu.gradecloud.rbac.controller;

import com.cqu.gradecloud.common.PageQuery;
import com.cqu.gradecloud.common.PageResult;
import com.cqu.gradecloud.common.Result;
import com.cqu.gradecloud.rbac.dto.ResourceSaveDTO;
import com.cqu.gradecloud.rbac.service.ResourceService;
import com.cqu.gradecloud.rbac.vo.ResourceVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RestController;

/**
 * 接口资源管理接口（/api/rbac/resources，M3，权限码 rbac:res）。
 *
 * <p>sys_resource 表标准 CRUD。<strong>plan 口径（类 Javadoc 契约）</strong>：
 * 资源管理用于管理页演示与资源级校验登记，<strong>不承载 URL 到权限码的映射</strong>
 * ——映射单一事实源是 PermissionInterceptor.RULES（plan §5.1 表注）。</p>
 *
 * @author 20240395严浩睿
 */
@Tag(name = "rbac", description = "RBAC 管理：资源管理")
@RestController
@RequestMapping("/api/rbac/resources")
public class ResourceController {

    /** 资源管理 Service */
    private final ResourceService resourceService;

    /**
     * 构造注入。
     *
     * @param resourceService 资源管理 Service
     */
    public ResourceController(ResourceService resourceService) {
        this.resourceService = resourceService;
    }

    /**
     * 分页查询资源列表（keyword 对资源码/名称/地址模糊）。
     *
     * @param query 分页查询参数
     * @return 资源分页
     */
    @Operation(summary = "资源分页查询")
    @GetMapping
    public Result<PageResult<ResourceVO>> page(PageQuery query) {
        return Result.ok(resourceService.page(query));
    }

    /**
     * 新增资源（code 唯一）。
     *
     * @param dto 新增请求体
     * @return 新资源 VO
     */
    @Operation(summary = "新增资源")
    @PostMapping
    public Result<ResourceVO> create(@Valid @RequestBody ResourceSaveDTO dto) {
        return Result.ok(resourceService.create(dto));
    }

    /**
     * 修改资源（code 唯一性排除自身）。
     *
     * @param id  资源 id
     * @param dto 修改请求体
     * @return 修改后的资源 VO
     */
    @Operation(summary = "修改资源")
    @PutMapping("/{id}")
    public Result<ResourceVO> update(@PathVariable Long id, @Valid @RequestBody ResourceSaveDTO dto) {
        return Result.ok(resourceService.update(id, dto));
    }

    /**
     * 删除资源。
     *
     * @param id 资源 id
     * @return 恒成功
     */
    @Operation(summary = "删除资源")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        resourceService.delete(id);
        return Result.ok();
    }
}
