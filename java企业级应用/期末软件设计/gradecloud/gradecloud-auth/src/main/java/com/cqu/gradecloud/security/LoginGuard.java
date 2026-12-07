package com.cqu.gradecloud.security;

import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 登录失败防护（同一用户名连续失败达到阈值临时锁定，M2.1）。
 *
 * <p>Caffeine 内存计数（key=username，任务书细化口径；TTL=lock-minutes）：
 * 连续 max-fail 次（默认 5）失败后锁定 lock-minutes（默认 10）分钟，
 * 期间登录一律抛 423（LOGIN_LOCKED，消息含估算剩余分钟）；
 * 登录成功 {@link #reset} 清零，缓存过期即自动解锁。</p>
 *
 * <p>锁定态保存在 JVM 内存：应用重启（如冒烟脚本杀 jar）后自动清零，
 * 不影响后续演示；跨实例共享需换集中式存储（教学单机场景不需要）。</p>
 *
 * <p>{@link #unlock(String)} 供 M3 管理员重置密码后调用，强制解锁被锁账号。</p>
 *
 * @author 20240395严浩睿
 */
@Component
public class LoginGuard {

    /** 允许的连续失败次数（gradeboot.login.max-fail，默认 5） */
    private final int maxFail;

    /** 锁定时长（分钟，gradeboot.login.lock-minutes，默认 10；同时作为缓存 TTL） */
    private final int lockMinutes;

    /** 失败计数缓存（key=username，值=计数与最近失败时间，TTL=lockMinutes 过期自动解锁） */
    private final Cache<String, FailRecord> fails;

    /**
     * 构造注入阈值配置并构建计数缓存（TTL 与锁定时长同源，一处配置两处生效）。
     *
     * @param maxFail     最大连续失败次数
     * @param lockMinutes 锁定分钟数
     */
    public LoginGuard(@Value("${gradeboot.login.max-fail:5}") int maxFail,
                      @Value("${gradeboot.login.lock-minutes:10}") int lockMinutes) {
        this.maxFail = maxFail;
        this.lockMinutes = lockMinutes;
        this.fails = Caffeine.newBuilder()
                .expireAfterWrite(Duration.ofMinutes(lockMinutes))
                .maximumSize(10_000)
                .build();
    }

    /**
     * 登录前检查是否已锁定：连续失败达阈值且未过锁定时长则抛 423。
     *
     * <p>剩余时间按"最近一次失败时间 + lockMinutes"估算（约分钟，向上取整）；
     * 若按时间推算已过锁定窗口（缓存尚未过期）则顺手清零放行。</p>
     *
     * @param username 登录名
     * @throws BizException 锁定中抛 LOGIN_LOCKED(423)，消息含剩余约分钟
     */
    public void checkLocked(String username) {
        if (username == null) {
            return;
        }
        FailRecord record = fails.getIfPresent(username);
        if (record == null || record.count < maxFail) {
            return;
        }
        long elapsedSeconds = (System.currentTimeMillis() - record.lastFailAt) / 1000;
        long remainSeconds = lockMinutes * 60L - elapsedSeconds;
        if (remainSeconds <= 0) {
            fails.invalidate(username); // 时间窗已过、缓存未过期：直接解锁
            return;
        }
        long remainMinutes = (remainSeconds + 59) / 60; // 向上取整为"约 N 分钟"
        throw new BizException(ErrorCode.LOGIN_LOCKED,
                "登录失败次数过多，账号已临时锁定，请约 " + remainMinutes + " 分钟后再试");
    }

    /**
     * 记一次登录失败（密码错/验证码错）；达到阈值后 checkLocked 开始拒绝。
     *
     * @param username 登录名
     */
    public void recordFailure(String username) {
        if (username == null || username.isBlank()) {
            return;
        }
        fails.asMap().compute(username, (k, prev) -> prev == null
                ? new FailRecord(1, System.currentTimeMillis())
                : new FailRecord(prev.count + 1, System.currentTimeMillis()));
    }

    /**
     * 登录成功清零失败计数（解锁）。
     *
     * @param username 登录名
     */
    public void reset(String username) {
        if (username != null) {
            fails.invalidate(username);
        }
    }

    /**
     * 强制解锁（M3 管理员重置密码后调用），语义别名 of reset。
     *
     * @param username 登录名
     */
    public void unlock(String username) {
        reset(username);
    }

    /**
     * 失败记录（不可变值对象）：累计次数 + 最近一次失败时间戳。
     *
     * @author 20240395严浩睿
     */
    private static final class FailRecord {

        /** 累计失败次数 */
        private final int count;

        /** 最近一次失败时间戳（毫秒） */
        private final long lastFailAt;

        /**
         * 构造失败记录。
         *
         * @param count      累计次数
         * @param lastFailAt 最近失败时间戳
         */
        private FailRecord(int count, long lastFailAt) {
            this.count = count;
            this.lastFailAt = lastFailAt;
        }
    }
}
