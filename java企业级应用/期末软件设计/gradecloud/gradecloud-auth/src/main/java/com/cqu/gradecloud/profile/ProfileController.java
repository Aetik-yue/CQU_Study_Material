package com.cqu.gradecloud.profile;

import com.cqu.gradecloud.common.Result;
import com.cqu.gradecloud.security.RequiresPermission;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RestController;

/**
 * 个人中心接口（/api/profile/**，M7.3）。
 *
 * <p><strong>双登记纪律（附录A 坑 30）</strong>：RULES 既有规则
 * {@code ^/api/profile(/.*)?$ * → profile:view}（方法不限，覆盖 GET/PUT
 * 三个端点）+ 方法级同码 {@code @RequiresPermission("profile:view")}。
 * 三角色种子均授 profile:view（data.sql 角色绑定 2032），实际语义等同
 * "登录即可、只能改自己"（Service 内 user_id 强制取登录态）。</p>
 *
 * <p>三个端点均只操作<strong>本人</strong>资料（UserContext 强制，
 * 不接受任何用户标识参数）：资料查询 / 资料修改（username 不可改）/
 * 改密（旧密码校验 + 吊销全部 refresh 会话，见 ProfileService 安全闭环）。</p>
 *
 * @author 20240395严浩睿
 */
@Tag(name = "profile", description = "个人中心：资料修改/改密")
@RestController
public class ProfileController {

    /** 个人中心 Service */
    private final ProfileService profileService;

    /**
     * 构造注入。
     *
     * @param profileService 个人中心 Service
     */
    public ProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    /**
     * 查询本人资料（id/username/realName/email/phone/roles）。
     *
     * @return 个人资料 VO
     */
    @Operation(summary = "查询个人资料")
    @GetMapping("/api/profile")
    @RequiresPermission("profile:view")
    public Result<ProfileVO> get() {
        return Result.ok(profileService.getProfile());
    }

    /**
     * 修改本人资料（realName/email/phone 部分更新；username 不可改）。
     *
     * @param dto 资料修改请求体（空字段 = 不改）
     * @return 修改后的资料 VO（回显）
     */
    @Operation(summary = "修改个人资料")
    @PutMapping("/api/profile")
    @RequiresPermission("profile:view")
    public Result<ProfileVO> update(@Valid @RequestBody ProfileUpdateDTO dto) {
        return Result.ok(profileService.updateProfile(dto));
    }

    /**
     * 修改本人密码（旧密码校验 → PBKDF2 改密 → 吊销全部 refresh 会话 +
     * 清零登录失败计数；旧 access 无状态可用至自然过期，既定取舍见
     * Service Javadoc）。
     *
     * @param dto 改密请求体（oldPassword + newPassword）
     * @return 空载荷成功响应
     */
    @Operation(summary = "修改密码（旧密码校验；改后吊销全部 refresh）")
    @PutMapping("/api/profile/password")
    @RequiresPermission("profile:view")
    public Result<Void> changePassword(@Valid @RequestBody PasswordChangeDTO dto) {
        profileService.changePassword(dto);
        return Result.ok();
    }
}
