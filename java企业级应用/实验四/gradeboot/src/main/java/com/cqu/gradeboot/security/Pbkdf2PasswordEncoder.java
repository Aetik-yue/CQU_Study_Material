package com.cqu.gradeboot.security;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.InvalidKeySpecException;

/**
 * PBKDF2 加盐哈希密码编码器（JDK 自带算法，不引入额外依赖，纯类无 Spring 依赖）。
 *
 * <p>自实验二 rbac-cli 的 {@code com.cqu.rbac.security.Pbkdf2PasswordEncoder} 等价移植，
 * 参数与编码格式保持完全一致，保证两个实验系统的口令哈希互相兼容：</p>
 * <ul>
 *   <li>算法：PBKDF2WithHmacSHA256；</li>
 *   <li>迭代次数：10000；</li>
 *   <li>随机盐：16 字节（每次 encode 独立生成）；</li>
 *   <li>哈希长度：256 位；</li>
 *   <li>编码格式：{@code "<saltHex>:<hashHex>"}（小写十六进制，冒号分隔）。</li>
 * </ul>
 *
 * <p>校验时解析盐值重算哈希，并用 {@link MessageDigest#isEqual} 做恒定时间比较，
 * 防御时序侧信道攻击。</p>
 *
 * <p>与实验二的差异：原实现抛出自定义 BusinessException，本工程为保持纯类
 * 无外部依赖，改为抛出 {@link IllegalArgumentException}，语义不变；
 * 原静态单例 {@code getInstance()} 已于 M2 移除（评审裁定收口"双轨"——
 * 静态单例与 Spring 容器单例并存会造成装配口径漂移），本类实例唯一来源为
 * {@code config/SecurityBeans#passwordEncoder} 的 @Bean，调用方一律构造注入
 * {@link PasswordEncoder} 接口。</p>
 *
 * <p><strong>实例化例外声明（评审整改第 2 轮 #5）</strong>：上段"唯一来源 @Bean"
 * 的唯一例外是 {@code auth/AuthController} 的静态常量 DUMMY_HASH——它在类加载期
 * 即需构造实例编码 dummy 口令（防"账号不存在"与"密码错误"两条失败路径的时序
 * 侧信道探测），此时容器尚未就绪、无法注入，只能 {@code new Pbkdf2PasswordEncoder()}
 * 直接构造；该常量仅为时序侧信道防护专用（与真实哈希同代价比对一次后即弃），
 * 不参与任何业务口令的编码/校验。</p>
 *
 * <p>设计模式：策略 Strategy——{@link PasswordEncoder} 的一种实现；
 * 生命周期单例由 Spring 容器管理（bean 默认 singleton 作用域）。</p>
 *
 * @author 20240395严浩睿
 */
public final class Pbkdf2PasswordEncoder implements PasswordEncoder {

    /** 加密算法：JDK 标准命名的 PBKDF2 变体 */
    private static final String ALGORITHM = "PBKDF2WithHmacSHA256";

    /** 迭代次数（与实验二保持一致） */
    private static final int ITERATIONS = 10000;

    /** 盐字节数（与实验二保持一致） */
    private static final int SALT_BYTES = 16;

    /** 哈希位数（与实验二保持一致） */
    private static final int HASH_BITS = 256;

    /** 盐与哈希的分隔符 */
    private static final String SEPARATOR = ":";

    /** 安全随机源（SecureRandom 线程安全，静态复用） */
    private static final SecureRandom RANDOM = new SecureRandom();

    /** 小写十六进制字符表 */
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    /**
     * 构造（public，实例化路径收口为 SecurityBeans 的 @Bean 方法）。
     */
    public Pbkdf2PasswordEncoder() {
    }

    /**
     * 对明文密码进行 PBKDF2 加盐哈希：每次调用独立生成 16 字节随机盐，
     * 返回 {@code "<saltHex>:<hashHex>"} 编码串（长度固定为 32 + 1 + 64 = 97 字符）。
     *
     * @param rawPassword 明文密码（不允许为空）
     * @return 编码串
     * @throws IllegalArgumentException 密码为空时抛出
     */
    @Override
    public String encode(String rawPassword) {
        if (rawPassword == null || rawPassword.isEmpty()) {
            throw new IllegalArgumentException("密码不能为空");
        }
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        byte[] hash = pbkdf2(rawPassword.toCharArray(), salt, ITERATIONS, HASH_BITS);
        return toHex(salt) + SEPARATOR + toHex(hash);
    }

    /**
     * 校验明文密码与编码串是否匹配：从编码串中解析盐值，用相同参数重算哈希，
     * 再做恒定时间比较；编码串损坏或参数非法一律返回 false（不抛异常）。
     *
     * @param rawPassword     待校验的明文密码
     * @param encodedPassword 库中保存的 {@code "<saltHex>:<hashHex>"} 编码串
     * @return true 表示匹配
     */
    @Override
    public boolean matches(String rawPassword, String encodedPassword) {
        if (rawPassword == null || rawPassword.isEmpty()
                || encodedPassword == null || encodedPassword.isEmpty()) {
            return false;
        }
        int idx = encodedPassword.indexOf(SEPARATOR);
        if (idx <= 0 || idx == encodedPassword.length() - 1) {
            return false;
        }
        byte[] salt;
        byte[] expectedHash;
        try {
            salt = fromHex(encodedPassword.substring(0, idx));
            expectedHash = fromHex(encodedPassword.substring(idx + 1));
        } catch (IllegalArgumentException e) {
            return false; // 编码串损坏，视为不匹配
        }
        byte[] actualHash = pbkdf2(rawPassword.toCharArray(), salt, ITERATIONS, expectedHash.length * 8);
        // 恒定时间比较，避免时序侧信道
        return MessageDigest.isEqual(expectedHash, actualHash);
    }

    /**
     * 核心：PBKDF2 密钥派生（通过 JDK SecretKeyFactory 完成）。
     * 派生结束后立即清除内存中的口令副本（clearPassword），减少驻留时间。
     *
     * @param password       口令字符数组
     * @param salt           盐
     * @param iterations     迭代次数
     * @param keyLengthBits  派生密钥长度（位）
     * @return 派生哈希字节串
     * @throws IllegalArgumentException JDK 不支持算法等底层失败（理论上不会发生）
     */
    private byte[] pbkdf2(char[] password, byte[] salt, int iterations, int keyLengthBits) {
        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, keyLengthBits);
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance(ALGORITHM);
            return factory.generateSecret(spec).getEncoded();
        } catch (NoSuchAlgorithmException | InvalidKeySpecException e) {
            throw new IllegalArgumentException("密码加密失败：" + e.getMessage(), e);
        } finally {
            spec.clearPassword(); // 及时清除内存中的口令
        }
    }

    /**
     * 字节数组转小写十六进制字符串。
     *
     * @param bytes 字节数组
     * @return 十六进制字符串
     */
    private static String toHex(byte[] bytes) {
        char[] chars = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int b = bytes[i] & 0xFF;
            chars[i * 2] = HEX[b >>> 4];
            chars[i * 2 + 1] = HEX[b & 0x0F];
        }
        return new String(chars);
    }

    /**
     * 十六进制字符串转字节数组。
     *
     * @param hex 十六进制字符串（长度必须为偶数且字符合法）
     * @return 字节数组
     * @throws IllegalArgumentException 非法 hex 输入
     */
    private static byte[] fromHex(String hex) {
        if (hex == null || hex.length() % 2 != 0) {
            throw new IllegalArgumentException("非法的 hex 字符串");
        }
        int len = hex.length();
        byte[] out = new byte[len / 2];
        for (int i = 0; i < len; i += 2) {
            int hi = Character.digit(hex.charAt(i), 16);
            int lo = Character.digit(hex.charAt(i + 1), 16);
            if (hi < 0 || lo < 0) {
                throw new IllegalArgumentException("非法的 hex 字符");
            }
            out[i / 2] = (byte) ((hi << 4) | lo);
        }
        return out;
    }
}
