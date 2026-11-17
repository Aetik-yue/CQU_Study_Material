package com.cqu.gradeboot.rbac.controller;

import com.cqu.gradeboot.common.PageResult;
import com.cqu.gradeboot.common.Result;
import com.cqu.gradeboot.rbac.dto.PermissionPageQuery;
import com.cqu.gradeboot.rbac.dto.PermissionSaveDTO;
import com.cqu.gradeboot.rbac.service.PermissionService;
import com.cqu.gradeboot.rbac.vo.PermissionVO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 权限管理接口（/api/rbac/permissions，M3，权限码 rbac:perm）。
 *
 * <p>URL 级由 PermissionInterceptor RULES（/api/rbac/permissions/** → rbac:perm）
 * 拦截，写操作 Service 方法以 {@code @RequiresPermission("rbac:perm")} 双登记（坑 30）。</p>
 *
 * <p>端点清单：全量 MENU+OP 树（角色授权页 el-tree 数据源）、分页列表
 * （type/keyword 过滤）、新增/修改/删除（MENU 必填 path；有子权限或被角色引用
 * 禁删 → 409；变更 → evictAllUsers）。</p>
 *
 * @author 20240395严浩睿
 */
@RestController
@RequestMapping("/api/rbac/permissions")
public class PermissionController {

    /** 权限管理 Service */
    private final PermissionService permissionService;

    /**
     * 构造注入。
     *
     * @param permissionService 权限管理 Service
     */
    public PermissionController(PermissionService permissionService) {
        this.permissionService = permissionService;
    }

    /**
     * 全量权限树（MENU + OP 两级通用树，管理页与授权页共用）。
     *
     * @return 权限树（sort 升序）
     */
    @GetMapping("/tree")
    public Result<List<PermissionVO>> tree() {
        return Result.ok(permissionService.tree());
    }

    /**
     * 分页查询权限列表（type 精确 + keyword 对码/名称模糊）。
     *
     * @param query 分页查询参数
     * @return 权限分页（平铺）
     */
    @GetMapping
    public Result<PageResult<PermissionVO>> page(PermissionPageQuery query) {
        return Result.ok(permissionService.page(query));
    }

    /**
     * 新增权限项（code 唯一；MENU 必填 path；变更 → evictAllUsers）。
     *
     * @param dto 新增请求体
     * @return 新权限 VO
     */
    @PostMapping
    public Result<PermissionVO> create(@Valid @RequestBody PermissionSaveDTO dto) {
        return Result.ok(permissionService.create(dto));
    }

    /**
     * 修改权限项（code 唯一性排除自身；变更 → evictAllUsers）。
     *
     * @param id  权限 id
     * @param dto 修改请求体
     * @return 修改后的权限 VO
     */
    @PutMapping("/{id}")
    public Result<PermissionVO> update(@PathVariable Long id, @Valid @RequestBody PermissionSaveDTO dto) {
        return Result.ok(permissionService.update(id, dto));
    }

    /**
     * 删除权限项（有子权限或被角色引用禁删 → 409；变更 → evictAllUsers）。
     *
     * @param id 权限 id
     * @return 恒成功
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        permissionService.delete(id);
        return Result.ok();
    }
}
