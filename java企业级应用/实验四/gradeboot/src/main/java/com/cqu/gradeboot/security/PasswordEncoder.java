package com.cqu.gradeboot.security;

/**
 * 密码编码器接口（策略模式的抽象角色，自实验二 rbac-cli 移植）。
 *
 * <p>统一"编码"与"校验"两个能力：实现类负责加盐哈希与恒定时间比较。
 * 本工程唯一的实现为 {@link Pbkdf2PasswordEncoder}（PBKDF2WithHmacSHA256）。</p>
 *
 * <p>注意：本接口与实现均为纯 Java 类，不依赖 Spring，
 * 便于在工具链与测试环境（如 DbSeedRunner 之外的脱机脚本）中直接复用。</p>
 *
 * @author 20240395严浩睿
 */
public interface PasswordEncoder {

    /**
     * 对明文密码进行加盐哈希编码。
     *
     * @param rawPassword 明文密码（不允许为空）
     * @return 编码串（格式由实现类约定，如 {@code "<saltHex>:<hashHex>"}）
     */
    String encode(String rawPassword);

    /**
     * 校验明文密码是否与编码串匹配。
     *
     * @param rawPassword     待校验的明文密码
     * @param encodedPassword 库中保存的编码串
     * @return true 表示匹配
     */
    boolean matches(String rawPassword, String encodedPassword);
}
