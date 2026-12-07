package com.cqu.gradecloud.rbac.controller;

import com.cqu.gradecloud.common.PageResult;
import com.cqu.gradecloud.common.Result;
import com.cqu.gradecloud.rbac.dto.UserCreateDTO;
import com.cqu.gradecloud.rbac.dto.UserPageQuery;
import com.cqu.gradecloud.rbac.dto.UserResetPasswordDTO;
import com.cqu.gradecloud.rbac.dto.UserRoleAssignDTO;
import com.cqu.gradecloud.rbac.dto.UserStatusDTO;
import com.cqu.gradecloud.rbac.dto.UserUpdateDTO;
import com.cqu.gradecloud.rbac.service.UserService;
import com.cqu.gradecloud.rbac.vo.UserVO;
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
 * 用户管理接口（/api/rbac/users，M3，权限码 rbac:user）。
 *
 * <p>URL 级由 PermissionInterceptor RULES（/api/rbac/users/** → rbac:user）拦截，
 * 写操作 Service 方法再以 {@code @RequiresPermission("rbac:user")} 双登记
 * （implement.md 坑 30：URL 规则表与注解两处同步）。</p>
 *
 * <p>端点清单：分页列表（keyword/status 过滤，VO 带角色名列表与最后登录时间）、
 * 新增、修改（不改密码）、删除（禁删自己与 admin，同时吊销 refresh + evictUser）、
 * 启停用（禁操作自己与 admin）、重置密码（解锁 LoginGuard + 吊销 refresh）、
 * 分配角色（先删后插 + evictUser）。</p>
 *
 * @author 20240395严浩睿
 */
@Tag(name = "rbac", description = "RBAC 管理：用户管理")
@RestController
@RequestMapping("/api/rbac/users")
public class UserController {

    /** 用户管理 Service */
    private final UserService userService;

    /**
     * 构造注入。
     *
     * @param userService 用户管理 Service
     */
    public UserController(UserService userService) {
        this.userService = userService;
    }

    /**
     * 分页查询用户列表（keyword 对用户名/姓名模糊，status 精确过滤）。
     *
     * @param query 分页查询参数
     * @return 用户分页（VO 带角色名列表、最后登录时间，不含密码哈希）
     */
    @Operation(summary = "用户分页查询")
    @GetMapping
    public Result<PageResult<UserVO>> page(UserPageQuery query) {
        return Result.ok(userService.page(query));
    }

    /**
     * 新增用户（username 唯一；password PBKDF2 编码；可选绑定初始角色）。
     *
     * @param dto 新增请求体
     * @return 新用户 VO
     */
    @Operation(summary = "新增用户（username 唯一 409）")
    @PostMapping
    public Result<UserVO> create(@Valid @RequestBody UserCreateDTO dto) {
        return Result.ok(userService.create(dto));
    }

    /**
     * 修改用户资料（不改密码；admin 用户名禁改；修改后 evictUser）。
     *
     * @param id  用户 id
     * @param dto 修改请求体
     * @return 修改后的用户 VO
     */
    @Operation(summary = "修改用户资料")
    @PutMapping("/{id}")
    public Result<UserVO> update(@PathVariable Long id, @Valid @RequestBody UserUpdateDTO dto) {
        return Result.ok(userService.update(id, dto));
    }

    /**
     * 删除用户（禁删自己与 admin；清角色绑定 + 吊销全部 refresh + evictUser）。
     *
     * @param id 用户 id
     * @return 恒成功
     */
    @Operation(summary = "删除用户（禁删 admin/本人）")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        userService.delete(id);
        return Result.ok();
    }

    /**
     * 启用/停用用户（禁操作自己与 admin；停用吊销全部会话 + evictUser）。
     *
     * @param id  用户 id
     * @param dto 目标状态
     * @return 恒成功
     */
    @Operation(summary = "启用/禁用用户（禁用后驱逐缓存 + 吊销会话）")
    @PutMapping("/{id}/status")
    public Result<Void> changeStatus(@PathVariable Long id, @Valid @RequestBody UserStatusDTO dto) {
        userService.changeStatus(id, dto);
        return Result.ok();
    }

    /**
     * 管理员重置用户密码（PBKDF2 编码 + LoginGuard.unlock + 吊销全部 refresh）。
     *
     * @param id  用户 id
     * @param dto 新密码
     * @return 恒成功
     */
    @Operation(summary = "管理员重置用户密码（解锁 + 吊销 refresh）")
    @PutMapping("/{id}/password")
    public Result<Void> resetPassword(@PathVariable Long id, @Valid @RequestBody UserResetPasswordDTO dto) {
        userService.resetPassword(id, dto);
        return Result.ok();
    }

    /**
     * 给用户分配角色（全量覆盖先删后插；分配后 evictUser 单用户精确失效）。
     *
     * @param id  用户 id
     * @param dto 目标角色 id 全集
     * @return 恒成功
     */
    @Operation(summary = "分配用户角色（授权缓存即时失效，R4 闭环）")
    @PutMapping("/{id}/roles")
    public Result<Void> assignRoles(@PathVariable Long id, @Valid @RequestBody UserRoleAssignDTO dto) {
        userService.assignRoles(id, dto);
        return Result.ok();
    }
}
