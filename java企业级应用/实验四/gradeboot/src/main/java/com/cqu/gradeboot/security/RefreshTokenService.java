package com.cqu.gradeboot.security;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.cqu.gradeboot.auth.dto.TokenResponse;
import com.cqu.gradeboot.common.BizException;
import com.cqu.gradeboot.common.ErrorCode;
import com.cqu.gradeboot.event.AuditEvent;
import com.cqu.gradeboot.event.AuditPublisher;
import com.cqu.gradeboot.rbac.entity.SysLoginToken;
import com.cqu.gradeboot.rbac.entity.SysUser;
import com.cqu.gradeboot.rbac.mapper.SysLoginTokenMapper;
import com.cqu.gradeboot.rbac.mapper.SysUserMapper;
import com.cqu.gradeboot.support.AuthorizationFacade;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HexFormat;

/**
 * refreshToken 服务：签发 / 轮换 / 吊销（双 token 安全闭环，M2.1）。
 *
 * <p>安全设计：</p>
 * <ul>
 *   <li>refresh token 原文为 SecureRandom 256bit 的 hex 串（64 字符），只在签发时
 *       返回给客户端一次；库中只存其 SHA-256 哈希（sys_login_token.token_hash，
 *       CHAR(64) 唯一索引），绝不明文落库——泄库不泄会话；</li>
 *   <li>轮换（refresh 接口）：旧 token 置 revoked=1 并签发新 token（本类同时负责
 *       重聚合权限并签发配套 access token，返回完整 {@link TokenResponse}）；</li>
 *   <li><strong>旋转幂等窗口（评审整改 A2，附录A 坑 28）</strong>：轮换成功时把
 *       (旧 token 哈希 → 新 TokenResponse) 放入进程内 Caffeine 缓存
 *       {@link #recentRotations}（60 秒 TTL）。此后该旧 token 的任何"复用"——
 *       无论是 CAS 并发败者，还是稍晚到达读到 revoked=1 的多标签页串行复用——
 *       都先查该缓存：<strong>命中即返回缓存中的同一对新对（良性并发复用，
 *       幂等语义）</strong>，不判重放；未命中才判定真重放（吊销全部 + 423 + 审计）。
 *       修掉的场景：同账号多标签页各自触发 401 续期，B 页晚于 A 页几毫秒到达，
 *       旧实现会把 B 判为重放 → 全吊销 → A/B 连锁踢下线；</li>
 *   <li>真重放口径：revoked=1 且幂等窗口未命中（60 秒窗口过期后再用 / logout
 *       吊销后再用 / 跨实例重启后缓存已空再用）——这是攻击信号，立即吊销该用户
 *       全部 token 并抛 423，同时发布安全审计事件（module=auth、
 *       operation=refresh_replay、result=0，含 username）留痕；</li>
 *   <li>并发双花防护：轮换用"CAS 条件更新（id 相等且 revoked 仍为 0）"，更新影响行数为 0
 *       说明同一 token 已被并发抢先消费，按上面的幂等窗口口径处理；</li>
 *   <li>吊销：logout 吊销单个 token（不写幂等窗口——logout 后复用直接判重放）；
 *       改密/重放事件吊销该用户全部有效 token。</li>
 * </ul>
 *
 * @author 20240395严浩睿
 */
@Service
public class RefreshTokenService {

    /** 安全随机源（256bit 原文来源） */
    private static final SecureRandom RANDOM = new SecureRandom();

    /** refresh token 原文字节数（256bit） */
    private static final int RAW_BYTES = 32;

    /**
     * 旋转幂等窗口：旧 token 哈希 → 轮换出的新 TokenResponse（60 秒 TTL）。
     *
     * <p>仅用于良性并发复用的幂等兜底（评审整改 A2 / 附录A 坑 28）；
     * logout 与重放吊销不写本缓存，故窗口过期/登出后的复用仍会被判真重放。
     * 进程内缓存，重启即清——重启后旧 token 复用直接走真重放口径（更严格，安全无损）。</p>
     */
    private final Cache<String, TokenResponse> recentRotations = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofSeconds(60))
            .build();

    /** 令牌 Mapper（SHA-256 哈希存取） */
    private final SysLoginTokenMapper sysLoginTokenMapper;

    /** 用户 Mapper（重放审计事件补 username，附录A 坑 28 配套） */
    private final SysUserMapper sysUserMapper;

    /** JWT 配置（refreshTtlDays 决定 expires_at、accessTtlMinutes 回填响应体） */
    private final JwtProperties jwtProperties;

    /** JWT 签发器（轮换成功路径签发配套 access token） */
    private final JwtTokenProvider jwtTokenProvider;

    /** 权限聚合外观（刷新时重聚合权限，角色/授权变更随续期自然生效） */
    private final AuthorizationFacade authorizationFacade;

    /** 审计事件发布器（重放等安全事件异步落库） */
    private final AuditPublisher auditPublisher;

    /**
     * 构造注入。
     *
     * @param sysLoginTokenMapper  令牌 Mapper
     * @param sysUserMapper        用户 Mapper
     * @param jwtProperties        JWT 配置属性
     * @param jwtTokenProvider     JWT 签发器
     * @param authorizationFacade  权限聚合外观
     * @param auditPublisher       审计事件发布器
     */
    public RefreshTokenService(SysLoginTokenMapper sysLoginTokenMapper,
                               SysUserMapper sysUserMapper,
                               JwtProperties jwtProperties,
                               JwtTokenProvider jwtTokenProvider,
                               AuthorizationFacade authorizationFacade,
                               AuditPublisher auditPublisher) {
        this.sysLoginTokenMapper = sysLoginTokenMapper;
        this.sysUserMapper = sysUserMapper;
        this.jwtProperties = jwtProperties;
        this.jwtTokenProvider = jwtTokenProvider;
        this.authorizationFacade = authorizationFacade;
        this.auditPublisher = auditPublisher;
    }

    /**
     * 签发新 refresh token：生成 256bit 随机 hex 原文，SHA-256 哈希落库，
     * 原文仅本次返回给客户端（不落库、不再出现）。
     *
     * @param userId 用户 id
     * @return refresh token 原文（64 字符 hex）
     */
    public String issue(Long userId) {
        byte[] buf = new byte[RAW_BYTES];
        RANDOM.nextBytes(buf);
        String raw = HexFormat.of().formatHex(buf);
        SysLoginToken row = new SysLoginToken();
        row.setUserId(userId);
        row.setTokenHash(sha256Hex(raw));
        row.setExpiresAt(LocalDateTime.now().plusDays(jwtProperties.getRefreshTtlDays()));
        row.setRevoked(0);
        sysLoginTokenMapper.insert(row);
        return raw;
    }

    /**
     * 轮换：校验旧 token（存在 / 未吊销 / 未过期）&rarr; <strong>重聚合权限前置校验
     * 用户可用</strong>（评审整改第 2 轮 #2）&rarr; 旧行置 revoked=1（CAS 防并发双花）
     * &rarr; 签发完整新对（access + refresh）&rarr; 记入幂等窗口并返回。
     *
     * <p><strong>顺序要点（评审整改第 2 轮 #2）</strong>：用户可用性校验
     * {@link AuthorizationFacade#loadLoginUser} 对禁用/删除用户抛 401，必须在
     * CAS 之前完成——否则用户已禁用时旧 token 先被 CAS 置 revoked、随后聚合抛异常，
     * 旧行"被消费却无新对签出"，且 60 秒内的复用还会因幂等窗口未写入被误判为
     * 真重放（全吊销 + 423）。先验证后轮换，禁用用户在旧 token 仍完好时即被
     * 拒绝，不产生任何无效轮换与孤儿行。</p>
     *
     * <p><strong>幂等窗口口径（评审整改 A2 / 附录A 坑 28）</strong>：
     * CAS 败者与读到 revoked=1 的复用请求，先查 {@link #recentRotations}——
     * 命中返回缓存中的同一新对（多标签页良性并发复用，绝不误杀）；
     * 未命中判定真重放：吊销该用户全部 token + 发布安全审计事件（含 username）
     * + 抛 423（LOGIN_LOCKED）。</p>
     *
     * @param rawToken 客户端提交的 refresh token 原文
     * @return 完整新 token 对（幂等命中时与首次轮换返回同一对）
     * @throws BizException 无效/过期/用户不可用 401；检测到真重放 423
     */
    public TokenResponse rotate(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "refresh token 缺失");
        }
        String oldHash = sha256Hex(rawToken);
        SysLoginToken row = sysLoginTokenMapper.selectOne(
                new LambdaQueryWrapper<SysLoginToken>().eq(SysLoginToken::getTokenHash, oldHash));
        if (row == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "refresh token 无效");
        }
        boolean revoked = row.getRevoked() != null && row.getRevoked() == 1;
        if (revoked) {
            // 已吊销：先查幂等窗口（良性复用），未命中判真重放（不给过期时间侧信道）
            return idempotentOrReplay(row, oldHash);
        }
        if (row.getExpiresAt() != null && row.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "refresh token 已过期，请重新登录");
        }
        // 用户可用性校验前置（评审整改第 2 轮 #2）：loadLoginUser 对禁用/删除用户抛 401，
        // 必须发生在 CAS 之前——先验证用户可用，再做 CAS 轮换，消除"用户已禁用时
        // 旧 token 被 CAS 置 revoked 却无新对签出"的无效消费与误判重放连锁
        LoginUser loginUser = authorizationFacade.loadLoginUser(row.getUserId());
        String accessToken = jwtTokenProvider.createAccess(
                loginUser.getUserId(), loginUser.getUsername(), loginUser.getRoles());
        // CAS 轮换：仅当 revoked 仍为 0 时置 1；影响行数 0 说明并发下 token 已被抢先消费
        SysLoginToken patch = new SysLoginToken();
        patch.setRevoked(1);
        int updated = sysLoginTokenMapper.update(patch, new LambdaUpdateWrapper<SysLoginToken>()
                .eq(SysLoginToken::getId, row.getId())
                .eq(SysLoginToken::getRevoked, 0));
        if (updated == 0) {
            // CAS 败者：转入幂等窗口判定，不再直接判重放（评审整改 A2）
            return idempotentOrReplay(row, oldHash);
        }
        // 轮换成功：签发完整新对并写入幂等窗口（签发后异常兜底见 issueNewPairAndRemember）
        return issueNewPairAndRemember(row.getUserId(), oldHash, accessToken);
    }

    /**
     * 已吊销旧 token 的统一处理（幂等窗口判定 + 真重放应急）。
     *
     * <p>命中 {@link #recentRotations}（60 秒窗口内首轮换成功过的旧 token 复用）
     * 返回同一新对（多标签页良性并发复用，坑 28）；未命中判真重放——
     * 吊销该用户全部 token + 发布安全审计事件（含 username）+ 抛 423。</p>
     *
     * @param row     旧 token 行（含 userId，供重放审计）
     * @param oldHash 旧 token 哈希（幂等窗口 key）
     * @return 幂等命中时的既有新对
     * @throws BizException 真重放 423（LOGIN_LOCKED）
     */
    private TokenResponse idempotentOrReplay(SysLoginToken row, String oldHash) {
        TokenResponse idempotent = recentRotations.getIfPresent(oldHash);
        if (idempotent != null) {
            return idempotent;
        }
        // 未命中 -> 真重放（窗口过期 / logout 吊销 / 跨实例重启）
        replayAlarm(row.getUserId(), "revoked refresh token reuse detected");
        throw new BizException(ErrorCode.LOGIN_LOCKED,
                "检测到 refresh token 重放，已吊销该账号全部会话，请重新登录");
    }

    /**
     * 轮换成功路径收尾：签发新 refresh 行 &rarr; 组装完整新对 &rarr; 写幂等窗口。
     *
     * <p><strong>签发后异常兜底（评审整改第 2 轮 #2）</strong>：新 refresh 行在此
     * 落库之后若任何一步失败（组装响应 / 写幂等窗口等），catch 中立即
     * {@link #revokeByRawToken} 吊销刚插入的新行再外抛——避免留下"已落库但从未
     * 发放到客户端"的孤儿 refresh 行（长期有效却无人持有，属会话隐患）。</p>
     *
     * @param userId      用户 id
     * @param oldHash     旧 refresh token 哈希（幂等窗口 key）
     * @param accessToken 已签发的 access token
     * @return 完整新 token 对
     */
    private TokenResponse issueNewPairAndRemember(Long userId, String oldHash, String accessToken) {
        String newRaw = issue(userId); // 新 refresh 行此处已落库（insert 原子：失败则无行）
        try {
            TokenResponse pair = new TokenResponse(accessToken, newRaw, jwtProperties.getAccessTtlMinutes());
            // 写幂等窗口：此后 60 秒内同旧 token 的复用（CAS 败者/多标签页串行）幂等返回本对
            recentRotations.put(oldHash, pair);
            return pair;
        } catch (RuntimeException e) {
            // 异常路径兜底：吊销刚插入的新行，不留"已签发未发放"的孤儿行
            revokeByRawToken(newRaw);
            throw e;
        }
    }

    /**
     * 按 token 原文吊销（logout 用）：将对应行置 revoked=1；
     * token 不存在或已吊销时静默返回（logout 幂等，不暴露 token 是否有效）。
     *
     * <p>注意：logout 不写幂等窗口——登出后的 refresh token 复用一律判真重放
     * （登出即失效，无"良性并发"可言）。</p>
     *
     * @param rawToken refresh token 原文（可为 null，静默返回）
     */
    public void revokeByRawToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        SysLoginToken patch = new SysLoginToken();
        patch.setRevoked(1);
        sysLoginTokenMapper.update(patch, new LambdaUpdateWrapper<SysLoginToken>()
                .eq(SysLoginToken::getTokenHash, sha256Hex(rawToken)));
    }

    /**
     * 吊销某用户全部有效 refresh token（重放应急 / 改密后强制下线，M3 改密也走这里）。
     *
     * @param userId 用户 id
     */
    public void revokeAllByUser(Long userId) {
        SysLoginToken patch = new SysLoginToken();
        patch.setRevoked(1);
        sysLoginTokenMapper.update(patch, new LambdaUpdateWrapper<SysLoginToken>()
                .eq(SysLoginToken::getUserId, userId)
                .eq(SysLoginToken::getRevoked, 0));
    }

    /**
     * 重放告警：吊销该用户全部 token 并发布安全审计事件（异步落库，仅留痕不阻断响应）。
     *
     * <p>事件补 username（附录A 坑 28 配套）：审计表 username 为冗余追溯字段，
     * 此前只落 userId 导致审计页无法直读账号；此处点查 sys_user 回填，
     * 查不到（用户已删除）时降级为 "uid={id}" 字面量。</p>
     *
     * @param userId   用户 id
     * @param errorMsg 重放检测原因摘要
     */
    private void replayAlarm(Long userId, String errorMsg) {
        revokeAllByUser(userId);
        String username = null;
        SysUser user = sysUserMapper.selectById(userId);
        if (user != null) {
            username = user.getUsername();
        }
        auditPublisher.publish(AuditEvent.fail(userId,
                username != null ? username : "uid=" + userId,
                "auth", "refresh_replay",
                "userId=" + userId, errorMsg, auditPublisher.currentIp(), 0L));
    }

    /**
     * SHA-256 摘要的十六进制表示（refresh token 只存此哈希）。
     *
     * @param raw token 原文
     * @return 64 字符小写 hex
     */
    private static String sha256Hex(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            // JDK 必带 SHA-256，理论不可达；为保持受检口径仍显式处理
            throw new IllegalStateException("SHA-256 algorithm missing", e);
        }
    }
}
