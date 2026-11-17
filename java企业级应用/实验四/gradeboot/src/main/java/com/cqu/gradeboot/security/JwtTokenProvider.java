package com.cqu.gradeboot.security;

import com.cqu.gradeboot.common.BizException;
import com.cqu.gradeboot.common.ErrorCode;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * accessToken 签发与解析器（jjwt 0.12 API，HS256，M2.1）。
 *
 * <p>0.12 新 API 口径（附录A 坑 3，与 0.11 完全不同）：</p>
 * <ul>
 *   <li>签发：{@code Jwts.builder().subject(...).claim(...).expiration(...).signWith(key).compact()}；</li>
 *   <li>解析：{@code Jwts.parser().verifyWith(key).build().parseSignedClaims(jwt)}；</li>
 *   <li>密钥：{@code Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8))}，
 *       UTF-8 字节数不足 32 启动即抛 WeakKeyException。</li>
 * </ul>
 *
 * <p>claims 约定：subject=登录名、uid=用户 id、uname=登录名（冗余便于审计）、
 * roles=角色码列表快照。任何校验失败（签名不符/已过期/格式损坏）统一抛
 * {@link BizException}(UNAUTHORIZED 401)，由全局异常处理器转 JSON。</p>
 *
 * @author 20240395严浩睿
 */
@Component
public class JwtTokenProvider {

    /** JWT 配置属性（secret 与 TTL） */
    private final JwtProperties properties;

    /** HS256 签名密钥（构造时由 secret 派生，一次构建全程复用） */
    private final SecretKey key;

    /**
     * 构造签发解析器：用配置密钥派生 HS256 SecretKey。
     *
     * @param properties JWT 配置属性
     * @throws io.jsonwebtoken.security.WeakKeyException 密钥 UTF-8 字节数不足 32 时抛出（fail-fast）
     */
    public JwtTokenProvider(JwtProperties properties) {
        this.properties = properties;
        this.key = Keys.hmacShaKeyFor(properties.getSecret().getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 签发 accessToken（HS256，默认 TTL = jwt.access-ttl-minutes）。
     *
     * <p>委托 {@link #createAccess(long, String, Set, long)} 以配置的默认有效期签发；
     * claim：uid=用户 id、uname=登录名、roles=角色码快照；subject=登录名。</p>
     *
     * @param userId   用户 id
     * @param username 登录名
     * @param roles    角色码集合（快照进 claims，供审计与展示）
     * @return 紧凑 JWT 字符串
     */
    public String createAccess(long userId, String username, Set<String> roles) {
        return createAccess(userId, username, roles, properties.getAccessTtlMinutes());
    }

    /**
     * 签发 accessToken（HS256，自定义 TTL，评审整改 A9 重载）。
     *
     * <p>预留口径：M7 SSE 通道鉴权（附录A 坑 11）用 {@code ?access_token=} query
     * 传 token，token 进入 URL 有被访问日志/代理日志留痕的风险，故 SSE 端点
     * 应使用<strong>5 分钟短 TTL</strong> 的专用 access token（该口径下即使留痕
     * 也仅在极短窗口内有效）；常规登录/刷新仍走默认 TTL 版本。
     * 显式指定 {@code Jwts.SIG.HS256}，避免 signWith(key) 按密钥长度自动升级
     * 为 HS384/HS512 造成口径漂移。</p>
     *
     * @param userId     用户 id
     * @param username   登录名
     * @param roles      角色码集合（快照进 claims，供审计与展示）
     * @param ttlMinutes 有效期分钟数（M7 SSE 短时 token 场景传 5）
     * @return 紧凑 JWT 字符串
     */
    public String createAccess(long userId, String username, Set<String> roles, long ttlMinutes) {
        Date now = new Date();
        Date expiresAt = new Date(now.getTime() + ttlMinutes * 60_000L);
        return Jwts.builder()
                .subject(username)
                .claim("uid", userId)
                .claim("uname", username)
                .claim("roles", new ArrayList<>(roles == null ? Set.of() : roles))
                .issuedAt(now)
                .expiration(expiresAt)
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    /**
     * 解析 accessToken 并返回载荷（校验签名 + 有效期）。
     *
     * <p>使用 0.12 新 API {@code Jwts.parser().verifyWith(key).build().parseSignedClaims(jwt)}；
     * 过期抛 ExpiredJwtException、篡改抛 SignatureException、格式非法抛 MalformedJwtException，
     * 本方法统一捕获转换为 401 业务异常。</p>
     *
     * @param jwt 紧凑 JWT 字符串
     * @return 载荷（uid/uname/roles）
     * @throws BizException 校验失败（无效或过期）抛 UNAUTHORIZED(401)
     */
    public TokenPayload parse(String jwt) {
        try {
            Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(jwt).getPayload();
            Long uid = claims.get("uid", Long.class);
            String uname = claims.get("uname", String.class);
            List<?> roleList = claims.get("roles", List.class);
            Set<String> roles = new TreeSet<>();
            if (roleList != null) {
                for (Object r : roleList) {
                    if (r != null) {
                        roles.add(String.valueOf(r));
                    }
                }
            }
            if (uid == null) {
                // 缺关键 claim 的 token 视为无效（防御性：正常签发路径不会出现）
                throw new BizException(ErrorCode.UNAUTHORIZED);
            }
            return new TokenPayload(uid, uname == null ? "" : uname, roles);
        } catch (JwtException | IllegalArgumentException e) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "token 无效或已过期");
        }
    }

    /**
     * 解析 accessToken 并仅返回用户 id（常用便捷方法）。
     *
     * @param jwt 紧凑 JWT 字符串
     * @return 用户 id
     * @throws BizException 校验失败抛 UNAUTHORIZED(401)
     */
    public long parseUid(String jwt) {
        return parse(jwt).getUserId();
    }
}
