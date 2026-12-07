package com.cqu.gradecloud.rbac.controller;

import com.cqu.gradecloud.common.PageResult;
import com.cqu.gradecloud.common.Result;
import com.cqu.gradecloud.rbac.dto.RolePermissionAssignDTO;
import com.cqu.gradecloud.rbac.dto.RolePageQuery;
import com.cqu.gradecloud.rbac.dto.RoleSaveDTO;
import com.cqu.gradecloud.rbac.service.RoleService;
import com.cqu.gradecloud.rbac.vo.RoleVO;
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

import java.util.List;

/**
 * 角色管理接口（/api/rbac/roles，M3，权限码 rbac:role）。
 *
 * <p>URL 级由 PermissionInterceptor RULES（/api/rbac/roles/** → rbac:role）拦截，
 * 写操作 Service 方法以 {@code @RequiresPermission("rbac:role")} 双登记（坑 30）。</p>
 *
 * <p>端点清单：分页列表（VO 带绑定用户数、权限码数、dataScope）、新增/修改/删除
 * （内置角色 ADMIN/TEACHER/STUDENT 禁改禁删；被绑定或有子角色禁删 → 409）、
 * 角色授权（先删后插 → evictAllUsers）、角色已授权限 id 列表（树勾选回显，A4）。</p>
 *
 * @author 20240395严浩睿
 */
@Tag(name = "rbac", description = "RBAC 管理：角色管理")
@RestController
@RequestMapping("/api/rbac/roles")
public class RoleController {

    /** 角色管理 Service */
    private final RoleService roleService;

    /**
     * 构造注入。
     *
     * @param roleService 角色管理 Service
     */
    public RoleController(RoleService roleService) {
        this.roleService = roleService;
    }

    /**
     * 分页查询角色列表（keyword 对角色码/名称模糊，status 精确）。
     *
     * @param query 分页查询参数
     * @return 角色分页（VO 带绑定用户数与权限码数）
     */
    @Operation(summary = "角色分页查询")
    @GetMapping
    public Result<PageResult<RoleVO>> page(RolePageQuery query) {
        return Result.ok(roleService.page(query));
    }

    /**
     * 新增角色（code 唯一；data_scope 三值校验）。
     *
     * @param dto 新增请求体
     * @return 新角色 VO
     */
    @Operation(summary = "新增角色（code 唯一 409）")
    @PostMapping
    public Result<RoleVO> create(@Valid @RequestBody RoleSaveDTO dto) {
        return Result.ok(roleService.create(dto));
    }

    /**
     * 修改角色（内置角色禁改；dataScope/status 变更 evictUsers 受影响用户）。
     *
     * @param id  角色 id
     * @param dto 修改请求体
     * @return 修改后的角色 VO
     */
    @Operation(summary = "修改角色")
    @PutMapping("/{id}")
    public Result<RoleVO> update(@PathVariable Long id, @Valid @RequestBody RoleSaveDTO dto) {
        return Result.ok(roleService.update(id, dto));
    }

    /**
     * 删除角色（内置禁删；被用户绑定或有子角色禁删 → 409）。
     *
     * @param id 角色 id
     * @return 恒成功
     */
    @Operation(summary = "删除角色（内置角色/已绑定用户禁删）")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        roleService.delete(id);
        return Result.ok();
    }

    /**
     * 角色授权（全量覆盖先删后插；变更影响全部持有该角色用户 → evictAllUsers）。
     *
     * @param id  角色 id
     * @param dto 目标权限 id 全集
     * @return 恒成功
     */
    @Operation(summary = "分配角色权限（授权缓存即时失效，R4 闭环）")
    @PutMapping("/{id}/permissions")
    public Result<Void> assignPermissions(@PathVariable Long id,
                                          @Valid @RequestBody RolePermissionAssignDTO dto) {
        roleService.assignPermissions(id, dto);
        return Result.ok();
    }

    /**
     * 查询角色已授权限 id 列表（前端权限树叶子按 id 勾选回显，评审整改 A4）。
     *
     * @param id 角色 id
     * @return 已授权限 id 列表（升序去重）
     */
    @Operation(summary = "查询角色已授权限码")
    @GetMapping("/{id}/permissions")
    public Result<List<Long>> listPermissions(@PathVariable Long id) {
        return Result.ok(roleService.listPermissions(id));
    }
}
