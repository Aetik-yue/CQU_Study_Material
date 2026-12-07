package com.cqu.webgrade.security;

import com.cqu.webgrade.config.AppConstants;
import com.cqu.webgrade.jdbc.JdbcTemplate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HexFormat;

/**
 * 记住我服务（免登录）：Cookie 存原 token（HttpOnly），库存 SHA-256 哈希。
 * <p>
 * 安全设计：①库里不存原 token（拖库不可逆推）②每次自动登录轮换 token
 * （旧 token 立即作废）③登录成功时 changeSessionId 防会话固定 ④过期清理。
 */
public class RememberMeService {

    private static final Logger log = LoggerFactory.getLogger(RememberMeService.class);

    private final JdbcTemplate jdbc;
    private final SecureRandom random = new SecureRandom();

    public RememberMeService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 签发新 token：返回原 token（写入 Cookie），库中存哈希 */
    public String issue(long userId) {
        byte[] raw = new byte[32];
        random.nextBytes(raw);
        String token = HexFormat.of().formatHex(raw);
        jdbc.insert("INSERT INTO sys_remember_me(token_hash, user_id, expires_at) VALUES(?,?,?)",
                sha256(token), userId, LocalDateTime.now().plusSeconds(AppConstants.REMEMBER_TTL_SECONDS));
        return token;
    }

    /** 校验 token：有效返回 userId 并轮换（返回新 token），无效返回 null */
    public record VerifyResult(Long userId, String newToken) {}

    public VerifyResult verify(String token) {
        if (token == null || token.length() != 64) {
            return null;
        }
        String hash = sha256(token);
        Long userId = jdbc.queryOne(
                "SELECT user_id FROM sys_remember_me WHERE token_hash=? AND expires_at > NOW()",
                rs -> rs.getLong(1), hash);
        if (userId == null) {
            return null;
        }
        // 轮换：删旧发新
        jdbc.update("DELETE FROM sys_remember_me WHERE token_hash=?", hash);
        return new VerifyResult(userId, issue(userId));
    }

    /** 登出作废 */
    public void revoke(String token) {
        if (token != null) {
            jdbc.update("DELETE FROM sys_remember_me WHERE token_hash=?", sha256(token));
        }
    }

    /** 清理过期行（登录时顺带触发，保证表不过度膨胀） */
    public void cleanupExpired() {
        int n = jdbc.update("DELETE FROM sys_remember_me WHERE expires_at < NOW()");
        if (n > 0) {
            log.debug("清理过期记住我 token {} 条", n);
        }
    }

    private static String sha256(String token) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
