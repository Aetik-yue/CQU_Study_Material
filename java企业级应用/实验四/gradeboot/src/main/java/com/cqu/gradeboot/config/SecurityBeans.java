package com.cqu.gradeboot.config;

import com.cqu.gradeboot.security.PasswordEncoder;
import com.cqu.gradeboot.security.Pbkdf2PasswordEncoder;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * 安全相关 Bean 装配（PasswordEncoder + CacheManager，M2.1）。
 *
 * <p><strong>评审裁定收口（M2）</strong>：Pbkdf2PasswordEncoder 原提供静态单例
 * {@code getInstance()}，与 Spring 容器单例形成"双轨"（同功能两个获取路径，
 * 装配口径漂移隐患）。本类起容器内唯一获取路径为 {@code new Pbkdf2PasswordEncoder()}
 * 的 @Bean（源类已删除静态单例）；调用方一律构造注入 {@link PasswordEncoder} 接口
 * （策略模式，如 DbSeedRunner、AuthController）。</p>
 *
 * <p>{@code @EnableCaching} 开启 @Cacheable/@CacheEvict 代理（userPerms 权限缓存）；
 * CaffeineCacheManager 对全部缓存统一 expireAfterWrite 5 分钟——授权变更场景
 * M3 通过 AuthorizationFacade.evictUser 显式失效（坑 7），5 分钟为兜底 TTL。</p>
 *
 * @author 20240395严浩睿
 */
@Configuration
@EnableCaching
public class SecurityBeans {

    /**
     * PBKDF2 密码编码器（容器单例）。
     *
     * <p>参数与实验二保持一致（PBKDF2WithHmacSHA256 / 10000 迭代 / 16 字节盐），
     * 报告安全设计章节需注明迭代量系教学取舍（低于 OWASP 建议量级）。</p>
     *
     * @return PasswordEncoder 实例
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new Pbkdf2PasswordEncoder();
    }

    /**
     * 缓存管理器：Caffeine，注册 userPerms 缓存并统一 5 分钟过期。
     *
     * <p>注意：该 TTL 对本工程经 CacheManager 的所有缓存生效（当前仅 userPerms）；
     * 验证码与登录锁定使用组件内私有 Caffeine 实例（独立 TTL），不受此配置影响。</p>
     *
     * @return CaffeineCacheManager
     */
    @Bean
    public CacheManager cacheManager() {
        CaffeineCacheManager manager = new CaffeineCacheManager("userPerms");
        manager.setCaffeine(Caffeine.newBuilder().expireAfterWrite(Duration.ofMinutes(5)));
        return manager;
    }
}
