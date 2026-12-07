package com.cqu.gradecloud.security;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * 微服务内部零信任 HMAC-SHA256 签名工具（防绕过网关直连与伪造身份头）。
 *
 * <p>设计背景：在单体拆分为微服务后，若下游服务仅信任 {@code X-User-Id} 明文请求头，
 * 攻击者一旦探测到内网端口（如 :8082/:8083）即可绕过网关直接伪造 {@code X-User-Id: 1}
 * 获取超级管理员身份。为此本组件对 {@code caller|userId|username|timestamp} 计算
 * HMAC-SHA256 签名，并在核验时执行<strong>5 分钟时间窗检查</strong>与
 * <strong>{@link MessageDigest#isEqual} 恒定时间比较</strong>，兼顾防绕过、防篡改与防重放。</p>
 *
 * @author 20240395严浩睿
 */
public final class InternalSignUtil {

    /** HMAC 算法名称 */
    private static final String HMAC_ALGO = "HmacSHA256";

    /** 允许的最大时钟偏移与重放窗口：5 分钟 */
    private static final long MAX_SKEW_MS = 5 * 60 * 1000L;

    /** 十六进制字符表 */
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private InternalSignUtil() {
    }

    /**
     * 生成内部信任签名。
     *
     * @param secret    内部共享密钥
     * @param caller    调用方服务名（如 gradecloud-gateway）
     * @param userId    用户 ID（系统级无用户上下文调用传空串或 "0"）
     * @param username  用户名（系统级调用传空串）
     * @param timestamp 毫秒时间戳字符串
     * @return 64 位小写十六进制签名
     */
    public static String sign(String secret, String caller, String userId, String username, String timestamp) {
        String safeCaller = caller == null ? "" : caller;
        String safeUid = userId == null ? "" : userId;
        String safeUser = username == null ? "" : username;
        String safeTs = timestamp == null ? "" : timestamp;
        String payload = safeCaller + "|" + safeUid + "|" + safeUser + "|" + safeTs;
        try {
            Mac mac = Mac.getInstance(HMAC_ALGO);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGO));
            byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return toHex(digest);
        } catch (Exception e) {
            throw new IllegalStateException("内部签名计算失败: " + e.getMessage(), e);
        }
    }

    /**
     * 校验内部信任签名（含 5 分钟防重放窗口与恒定时间比对）。
     *
     * @param secret    内部共享密钥
     * @param caller    调用方服务名
     * @param userId    用户 ID 字符串
     * @param username  用户名
     * @param timestamp 毫秒时间戳字符串
     * @param signature 待核验签名
     * @return true 表示核验通过
     */
    public static boolean verify(String secret, String caller, String userId,
                                 String username, String timestamp, String signature) {
        if (secret == null || secret.isEmpty()
                || caller == null || caller.isEmpty()
                || timestamp == null || timestamp.isEmpty()
                || signature == null || signature.length() != 64) {
            return false;
        }
        long ts;
        try {
            ts = Long.parseLong(timestamp);
        } catch (NumberFormatException e) {
            return false;
        }
        long diff = Math.abs(System.currentTimeMillis() - ts);
        if (diff > MAX_SKEW_MS) {
            return false;
        }
        String expected = sign(secret, caller, userId, username, timestamp);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8));
    }

    private static String toHex(byte[] bytes) {
        char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            out[i * 2] = HEX[v >>> 4];
            out[i * 2 + 1] = HEX[v & 0x0F];
        }
        return new String(out);
    }
}
