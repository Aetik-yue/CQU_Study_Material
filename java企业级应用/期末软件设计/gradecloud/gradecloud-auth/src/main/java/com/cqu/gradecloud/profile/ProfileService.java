package com.cqu.gradecloud.profile;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.api.support.RemoteAuditPublisher;
import com.cqu.gradecloud.notify.SsePushService;
import com.cqu.gradecloud.rbac.entity.SysUser;
import com.cqu.gradecloud.rbac.mapper.SysUserMapper;
import com.cqu.gradecloud.security.LoginGuard;
import com.cqu.gradecloud.security.LoginUser;
import com.cqu.gradecloud.security.PasswordEncoder;
import com.cqu.gradecloud.security.RefreshTokenService;
import com.cqu.gradecloud.security.UserContext;
import org.springframework.stereotype.Service;

import java.util.ArrayList;

/**
 * 个人中心 Service（资料查询/修改 + 改密，M7.3）。
 *
 * <p><strong>改密安全闭环（implement.md M7.3 安全设计点）</strong>：</p>
 * <ol>
 *   <li>旧密码 PBKDF2 {@code matches} 比对，错 → 400"旧密码错误"（不透露任何
 *       账号存在性信息——已登录态本来就知道账号存在，直接 400 即可）；</li>
 *   <li>新密码 {@code encode}（每用户独立随机盐）回写 sys_user.password；</li>
 *   <li>{@link RefreshTokenService#revokeAllByUser} <strong>吊销该用户全部
 *       refresh 会话</strong>——强制全部终端重新登录（旧 refresh 再用即 423
 *       重放口径之外的"已吊销"路径）；<strong>配套</strong>
 *       {@link SsePushService#removeByUser} 驱逐该账号全部 SSE 连接——
 *       refresh 吊销只终结续期能力，无状态 SSE 长连接不显式关闭就会
 *       "改密后仍收到推送"（与 AuthController.logout 同口径，M7 评审整改）；</li>
 *   <li>{@link LoginGuard#reset} <strong>清零登录失败计数</strong>——改密成功
 *       后历史失败计数若已达阈值会把刚改完密码的用户锁在门外，必须清零。</li>
 * </ol>
 *
 * <p><strong>为什么不需要 evictUser（契约钉死口径，Javadoc 留痕）</strong>：
 * 改密<strong>不改变任何权限数据</strong>（角色/授权/数据范围原样），
 * {@code userPerms} 缓存的 {@link LoginUser} 快照依然有效——权限维度无需失效；
 * 需要失效的是<strong>会话维度</strong>（refresh token 已由 revokeAllByUser
 * 吊销）。access token 是<strong>无状态 JWT</strong>，签发后服务端不留存、
 * 无法单点吊销——旧 access 在自然过期前（默认 120 分钟）仍可用，这是双 token
 * 架构的既定取舍（缩短窗口靠 access-ttl-minutes 配置，M7  smoke 以"旧 access
 * 仍可用 + 旧 refresh 423"实证该口径）。</p>
 *
 * <p>资料修改为部分更新（null 字段不改，与 ScoreUpdateDTO 同口径）；
 * <strong>username 不提供修改入口</strong>（登录名是会话与审计的身份锚点）。</p>
 *
 * <p>审计：资料修改（profile.update）与改密（profile.password）均埋点；
 * 查询不审计。</p>
 *
 * @author 20240395严浩睿
 */
@Service
public class ProfileService {

    /** 用户 Mapper */
    private final SysUserMapper sysUserMapper;

    /** 密码编码器（PBKDF2，SecurityBeans 容器单例） */
    private final PasswordEncoder passwordEncoder;

    /** refreshToken 服务（改密后吊销全部会话） */
    private final RefreshTokenService refreshTokenService;

    /** 登录失败防护（改密后清零计数） */
    private final LoginGuard loginGuard;

    /** 审计事件发布器 */
    private final RemoteAuditPublisher auditPublisher;

    /**
     * SSE 推送服务（改密吊销会话时驱逐该账号全部在线连接）。
     *
     * <p>依赖方向：profile &rarr; notify（上层模块调用通知模块数据面清理），
     * 与 AuthController.logout 同口径；不把驱逐藏进 security 包的
     * RefreshTokenService.revokeAllByUser——那会让底层安全组件反向依赖上层
     * 通知模块（security &harr; notify 包级双向依赖），且"会话终结"语义在
     * 调用点显式表达更可读。</p>
     */
    private final SsePushService ssePushService;

    /**
     * 构造注入全部依赖。
     *
     * @param sysUserMapper       用户 Mapper
     * @param passwordEncoder     密码编码器
     * @param refreshTokenService refresh 会话服务
     * @param loginGuard          登录失败防护
     * @param auditPublisher      审计发布器
     * @param ssePushService      SSE 推送服务（改密驱逐连接）
     */
    public ProfileService(SysUserMapper sysUserMapper,
                          PasswordEncoder passwordEncoder,
                          RefreshTokenService refreshTokenService,
                          LoginGuard loginGuard,
                          RemoteAuditPublisher auditPublisher,
                          SsePushService ssePushService) {
        this.sysUserMapper = sysUserMapper;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokenService = refreshTokenService;
        this.loginGuard = loginGuard;
        this.auditPublisher = auditPublisher;
        this.ssePushService = ssePushService;
    }

    /**
     * 查询当前登录用户资料（id/username/realName/email/phone/roles）。
     *
     * <p>roles 取登录快照（UserContext 已聚合，无需再查角色表）；
     * 展示字段（realName/email/phone）点查 sys_user 主档补齐（快照不含展示字段，
     * 与 AuthController.me 同口径）。</p>
     *
     * @return 个人资料 VO
     */
    public ProfileVO getProfile() {
        LoginUser user = UserContext.getRequired();
        SysUser row = sysUserMapper.selectById(user.getUserId());
        ProfileVO vo = new ProfileVO();
        vo.setId(user.getUserId());
        vo.setUsername(user.getUsername());
        vo.setRealName(row == null ? null : row.getRealName());
        vo.setEmail(row == null ? null : row.getEmail());
        vo.setPhone(row == null ? null : row.getPhone());
        vo.setRoles(new ArrayList<>(user.getRoles()));
        return vo;
    }

    /**
     * 修改个人资料（部分更新：realName/email/phone 空 = 不改；username 不可改）。
     *
     * @param dto 资料修改请求体
     * @return 修改后的资料 VO（回显）
     */
    public ProfileVO updateProfile(ProfileUpdateDTO dto) {
        long begin = RemoteAuditPublisher.nowNanos();
        LoginUser user = UserContext.getRequired();
        SysUser patch = new SysUser();
        patch.setId(user.getUserId());
        if (dto.getRealName() != null) {
            patch.setRealName(dto.getRealName());
        }
        if (dto.getEmail() != null) {
            patch.setEmail(dto.getEmail());
        }
        if (dto.getPhone() != null) {
            patch.setPhone(dto.getPhone());
        }
        // username 不出现在 DTO 中：身份锚点无修改入口（契约）
        sysUserMapper.updateById(patch);
        auditPublisher.publishSuccess("profile", "profile.update",
                "userId=" + user.getUserId(), begin);
        return getProfile();
    }

    /**
     * 修改密码（旧密码校验 → PBKDF2 改密 → 吊销全部 refresh + 清零登录计数）。
     *
     * <p>失败口径：旧密码错 400（不改任何数据、不吊销会话——错密码不是攻击信号，
     * 已登录态的重试属正常用户行为；防爆破由登录态之外的 LoginGuard 承担）。</p>
     *
     * <p>会话口径见类 Javadoc：refresh 全吊销（revokeAllByUser）、SSE 连接
     * 全驱逐（removeByUser）、失败计数清零（LoginGuard.reset）、权限缓存
     * <strong>不失效</strong>（权限未变，evictUser 不需要）、旧 access 无状态
     * 可用至自然过期（既定取舍）。</p>
     *
     * @param dto 改密请求体（oldPassword + newPassword）
     * @throws BizException 400 旧密码错误 / 404 用户不存在（防御）
     */
    public void changePassword(PasswordChangeDTO dto) {
        long begin = RemoteAuditPublisher.nowNanos();
        LoginUser user = UserContext.getRequired();
        SysUser row = sysUserMapper.selectById(user.getUserId());
        if (row == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        if (!passwordEncoder.matches(dto.getOldPassword(), row.getPassword())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "旧密码错误");
        }
        // 新密码独立随机盐编码回写（PBKDF2 10000 迭代，教学口径见报告安全章节）
        row.setPassword(passwordEncoder.encode(dto.getNewPassword()));
        sysUserMapper.updateById(row);
        // 会话维度收尾：吊销全部 refresh（强制全终端重登）+ 清零失败计数（防误锁）
        refreshTokenService.revokeAllByUser(user.getUserId());
        // 配套驱逐该账号全部 SSE 连接：refresh 吊销不终结无状态长连接，
        // 不显式关闭则改密后旧连接仍会收到推送（与 logout 同口径）
        ssePushService.removeByUser(user.getUserId());
        loginGuard.reset(user.getUsername());
        auditPublisher.publishSuccess("profile", "profile.password",
                "userId=" + user.getUserId(), begin);
    }
}
