package com.cqu.gradeboot.security;

import com.cqu.gradeboot.common.BizException;
import com.cqu.gradeboot.common.ErrorCode;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.WeakKeyException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * JWT 签发/解析单元测试（M8 收口，对应 implement.md M8 测试清单第一条）。
 *
 * <p>覆盖口径（附录A 坑 3，jjwt 0.12 新 API）：</p>
 * <ul>
 *   <li><strong>签发 → parse 往返</strong>：claims（uid/uname/roles/subject）
 *       逐字段断言，防止 claim 键名漂移；</li>
 *   <li><strong>过期 token</strong>：用负 TTL 构造已过期 token，parse 必须抛
 *       401 业务异常（ExpiredJwtException 的统一转换口径）；</li>
 *   <li><strong>篡改签名拒绝</strong>：改动紧凑串最后一段（签名段）任意字符，
 *       parse 必须 401——证明验签真实生效而非"解出来就用"；</li>
 *   <li><strong>密钥强度 fail-fast</strong>：secret 的 UTF-8 字节数 &lt; 32 时
 *       构造 JwtTokenProvider 即抛 {@link WeakKeyException}（启动即失败，
 *       绝不允许弱密钥降级运行）。</li>
 * </ul>
 *
 * <p>选型说明：JwtTokenProvider 只依赖 JwtProperties（secret/TTL），无 Spring
 * 容器依赖，故用纯单元测试（new + 直接调用）——比 @SpringBootTest 快一个量级，
 * 且断言目标（claims 结构/异常映射）本就是纯函数语义。</p>
 *
 * @author 20240395严浩睿
 */
class JwtTokenProviderTest {

    /** 测试用合法密钥（UTF-8 字节数 >= 32，与 application.yml 演示值同长度量级） */
    private static final String STRONG_SECRET = "gradeboot-jwt-secret-key-please-change-2026-cqu-03";

    /** 测试用户 id */
    private static final long UID = 3L;

    /** 测试登录名 */
    private static final String USERNAME = "s001";

    /** 测试角色快照 */
    private static final Set<String> ROLES = Set.of("STUDENT");

    /**
     * 构造一个使用合法密钥的签发器。
     *
     * @return JwtTokenProvider 实例
     */
    private JwtTokenProvider provider() {
        JwtProperties properties = new JwtProperties();
        properties.setSecret(STRONG_SECRET);
        properties.setAccessTtlMinutes(120);
        properties.setRefreshTtlDays(7);
        return new JwtTokenProvider(properties);
    }

    /**
     * 签发 → parse 往返：载荷 userId 经 parse 还原；claims 三件套
     * （uid/uname/roles）与 subject 经 jjwt 原始 claims 逐字段断言，
     * 防止 claim 键名漂移。
     *
     * <p>说明：TokenPayload 按评审整改 A9 只暴露 {@code getUserId()}
     * （无消费的 API 面已删），故 uname/roles/subject 的断言直接读
     * <strong>jwt 原始 claims</strong>（同一把密钥验签后取载荷）——
     * 这恰是"签发端写了什么"的最真实证据。</p>
     */
    @Test
    @DisplayName("签发后 parse 往返：userId 还原，claims（uid/uname/roles/subject）逐字段一致")
    void issueThenParseRoundTrip() {
        JwtTokenProvider provider = provider();
        String token = provider.createAccess(UID, USERNAME, ROLES);

        // 三段式紧凑串（header.payload.signature）
        assertEquals(3, token.split("\\.").length, "JWT 必须是三段式紧凑串");

        // 1) parse 侧：userId 还原（TokenPayload 的公开契约）
        assertEquals(UID, provider.parse(token).getUserId(), "parse 必须还原 userId");
        assertEquals(UID, provider.parseUid(token), "parseUid 便捷方法必须与 parse 同源");

        // 2) 原始 claims 侧：签发端写下的三件套 + subject 逐字段断言
        SecretKey key = io.jsonwebtoken.security.Keys.hmacShaKeyFor(
                STRONG_SECRET.getBytes(StandardCharsets.UTF_8));
        Claims claims = Jwts.parser().verifyWith(key).build()
                .parseSignedClaims(token).getPayload();
        assertEquals(USERNAME, claims.getSubject(), "subject 必须是登录名");
        assertEquals(UID, claims.get("uid", Long.class), "uid claim 必须是用户 id");
        assertEquals(USERNAME, claims.get("uname", String.class), "uname claim 必须冗余登录名");
        List<?> rolesClaim = claims.get("roles", List.class);
        assertNotNull(rolesClaim, "roles claim 必须存在");
        assertEquals(1, rolesClaim.size(), "roles claim 必须含且仅含一个角色");
        assertEquals("STUDENT", rolesClaim.get(0), "roles claim 内容必须是 STUDENT");
    }

    /**
     * 过期 token：负 TTL 使 exp 落在过去，parse 必须转换为 401 业务异常。
     */
    @Test
    @DisplayName("过期 token：parse 抛 401（ExpiredJwtException 统一转换）")
    void expiredTokenRejected() {
        JwtTokenProvider provider = provider();
        // 负 TTL：expiration = now - 1min，必然已过期
        String expired = provider.createAccess(UID, USERNAME, ROLES, -1L);

        BizException ex = assertThrows(BizException.class, () -> provider.parse(expired),
                "过期 token 必须被拒绝");
        assertEquals(ErrorCode.UNAUTHORIZED, ex.getErrorCode(), "过期 token 的口径是 401");
    }

    /**
     * 篡改签名：改动签名段一个字符，parse 必须 401（验签真实生效）。
     */
    @Test
    @DisplayName("篡改签名：改一个字符即拒（401），验签真实生效")
    void tamperedSignatureRejected() {
        JwtTokenProvider provider = provider();
        String token = provider.createAccess(UID, USERNAME, ROLES);
        String[] parts = token.split("\\.");
        // 翻转签名段首字符（ Base64url 字母表内替换，保证字符合法但仍不匹配原签名 ）
        char flipped = parts[2].charAt(0) == 'A' ? 'B' : 'A';
        String tampered = parts[0] + "." + parts[1] + "." + flipped + parts[2].substring(1);

        BizException ex = assertThrows(BizException.class, () -> provider.parse(tampered),
                "签名被篡改的 token 必须被拒绝");
        assertEquals(ErrorCode.UNAUTHORIZED, ex.getErrorCode(), "篡改签名的口径是 401");
    }

    /**
     * 篡改载荷（uid 改大）：签名随载荷变化而失效，同样必须 401——
     * 证明"改 payload 不改签名"的攻击路径被堵死。
     */
    @Test
    @DisplayName("篡改载荷：payload 改动同样导致验签失败（401）")
    void tamperedPayloadRejected() {
        JwtTokenProvider provider = provider();
        String token = provider.createAccess(UID, USERNAME, ROLES);
        String[] parts = token.split("\\.");
        // payload 段任意改动一个字符（保持 Base64url 合法字符）
        char flipped = parts[1].charAt(0) == 'A' ? 'B' : 'A';
        String tampered = parts[0] + "." + flipped + parts[1].substring(1) + "." + parts[2];

        BizException ex = assertThrows(BizException.class, () -> provider.parse(tampered),
                "载荷被篡改的 token 必须被拒绝");
        assertEquals(ErrorCode.UNAUTHORIZED, ex.getErrorCode(), "篡改载荷的口径是 401");
    }

    /**
     * 密钥强度：UTF-8 字节数不足 32 的 secret 必须在构造时 fail-fast
     * （附录A 坑 3：弱密钥不允许降级运行）。
     */
    @Test
    @DisplayName("密钥强度：secret 不足 32 字节构造即抛 WeakKeyException（fail-fast）")
    void weakSecretFailsFast() {
        JwtProperties properties = new JwtProperties();
        properties.setSecret("too-short-secret"); // 16 字节 < 32
        assertThrows(WeakKeyException.class, () -> new JwtTokenProvider(properties),
                "弱密钥必须 fail-fast，绝不允许降级运行");

        // 恰好 31 字节（边界 -1）同样拒绝；32 字节（边界）必须放行
        assertThrows(WeakKeyException.class,
                () -> new JwtTokenProvider(propertiesWithSecret("a".repeat(31))),
                "31 字节（差 1 字节）仍属弱密钥");
        assertDoesNotThrow(() -> new JwtTokenProvider(propertiesWithSecret("a".repeat(32))),
                "32 字节是 HS256 的最低合法长度，必须放行");
    }

    /**
     * 用另一把密钥签发的 token 不能被本提供器解析（跨密钥验签失败，401）。
     */
    @Test
    @DisplayName("跨密钥签发：换密钥签的 token 拒收（401）")
    void foreignKeySignatureRejected() {
        JwtProperties other = new JwtProperties();
        other.setSecret("another-gradeboot-jwt-secret-key-2026-cqu-99");
        JwtTokenProvider stranger = new JwtTokenProvider(other);
        String foreign = stranger.createAccess(UID, USERNAME, ROLES);

        BizException ex = assertThrows(BizException.class, () -> provider().parse(foreign),
                "非本密钥签发的 token 必须被拒绝");
        assertEquals(ErrorCode.UNAUTHORIZED, ex.getErrorCode());
    }

    /**
     * 签发密钥与 jjwt 的派生口径一致：HS256 显式指定，不因密钥长度升级
     * HS384/HS512（M2.1 四参重载的显式 SIG.HS256 口径，防算法漂移）。
     */
    @Test
    @DisplayName("签名算法恒为 HS256：不因密钥长度自动升级")
    void signatureAlgorithmStaysHs256() {
        JwtTokenProvider provider = provider();
        String token = provider.createAccess(UID, USERNAME, ROLES);
        SecretKey key = io.jsonwebtoken.security.Keys.hmacShaKeyFor(
                STRONG_SECRET.getBytes(StandardCharsets.UTF_8));
        String headerAlg = Jwts.parser().verifyWith(key).build()
                .parseSignedClaims(token).getHeader().getAlgorithm();
        assertEquals("HS256", headerAlg, "必须显式使用 HS256，禁止按密钥长度升级算法");
    }

    /**
     * 构造带指定 secret 的配置属性。
     *
     * @param secret 密钥原文
     * @return JwtProperties 实例
     */
    private JwtProperties propertiesWithSecret(String secret) {
        JwtProperties properties = new JwtProperties();
        properties.setSecret(secret);
        return properties;
    }
}
