package com.cqu.gradecloud.security;

import com.cqu.gradecloud.common.BizException;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 公共模块安全底座单元测试：覆盖 JWT 签发验签与网关内部 HMAC 防绕过签名。
 *
 * @author 20240395严浩睿
 */
class InternalSignAndJwtTest {

    @Test
    void jwtCreateAndParseShouldRoundTrip() {
        JwtProperties props = new JwtProperties();
        JwtTokenProvider provider = new JwtTokenProvider(props);
        String token = provider.createAccess(1001L, "admin", Set.of("ADMIN"));
        TokenPayload payload = provider.parse(token);
        assertEquals(1001L, payload.getUserId());
        assertEquals("admin", payload.getUsername());
        assertTrue(payload.getRoles().contains("ADMIN"));
    }

    @Test
    void jwtTamperedShouldThrowUnauthorized() {
        JwtProperties props = new JwtProperties();
        JwtTokenProvider provider = new JwtTokenProvider(props);
        String token = provider.createAccess(1L, "admin", Set.of("ADMIN")) + "tamper";
        BizException ex = assertThrows(BizException.class, () -> provider.parse(token));
        assertEquals(401, ex.getErrorCode().getCode());
    }

    @Test
    void internalHmacSignShouldVerifyAndRejectTamperOrExpired() {
        String secret = "gradecloud-internal-hmac-zero-trust-secret-2026";
        String ts = String.valueOf(System.currentTimeMillis());
        String sig = InternalSignUtil.sign(secret, "gradecloud-gateway", "1", "admin", ts);
        assertTrue(InternalSignUtil.verify(secret, "gradecloud-gateway", "1", "admin", ts, sig));
        // 篡改 userId 试图提权应被拒绝
        assertFalse(InternalSignUtil.verify(secret, "gradecloud-gateway", "2", "admin", ts, sig));
        // 超过 5 分钟重放时间窗应被拒绝
        String expiredTs = String.valueOf(System.currentTimeMillis() - 10 * 60 * 1000L);
        String expiredSig = InternalSignUtil.sign(secret, "gradecloud-gateway", "1", "admin", expiredTs);
        assertFalse(InternalSignUtil.verify(secret, "gradecloud-gateway", "1", "admin", expiredTs, expiredSig));
    }
}
