package com.cqu.gradeboot.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cqu.gradeboot.biz.entity.BizScore;
import com.cqu.gradeboot.biz.mapper.BizScoreMapper;
import com.cqu.gradeboot.rbac.entity.SysUser;
import com.cqu.gradeboot.rbac.mapper.SysRolePermissionMapper;
import com.cqu.gradeboot.rbac.mapper.SysUserMapper;
import com.cqu.gradeboot.security.PasswordEncoder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 数据库种子收尾器（ApplicationRunner，应用启动最后一步执行）。
 *
 * <p>职责一：PBKDF2 密码回填。data.sql 出于"哈希不进 SQL"的安全约定，
 * sys_user.password 先插占位标记 {@code NEED_PBKDF2_INIT}；本 Runner 启动时
 * 扫描该标记行，按账号映射表生成真实 PBKDF2 哈希（每用户独立随机盐）后
 * updateById 回填。幂等：无标记行则直接跳过；已回填的账号不会重复处理。</p>
 *
 * <p>职责二：种子完整性校验（仅告警不阻断）——sys_role_permission 总数必须 &gt; 0、
 * biz_score 已发布数必须 &gt; 0，否则 log.warn 提示，供排障定位。</p>
 *
 * <p>失败策略（fail-fast）：回填过程任何异常都记 log.error 并向上抛出，
 * 使应用启动失败——种子数据不完整的服务不如不起来，避免演示时才发现
 * 账号无法登录。</p>
 *
 * @author 20240395严浩睿
 */
@Component
public class DbSeedRunner implements ApplicationRunner {

    /** 日志记录器 */
    private static final Logger log = LoggerFactory.getLogger(DbSeedRunner.class);

    /** data.sql 中的密码占位标记（与 test/gen-data-sql.mjs 保持一致） */
    private static final String PENDING_MARK = "NEED_PBKDF2_INIT";

    /**
     * 占位账号 -> 明文密码映射（与 M1.2 种子清单一致）。
     * 出现在标记行但不在映射表中的账号视为数据异常，按 fail-fast 处理。
     */
    private static final Map<String, String> RAW_PASSWORDS = Map.of(
            "admin", "Admin@123",
            "t001", "Teacher@123",
            "s001", "Student@123");

    /** 用户 Mapper（扫描标记行 + 回填更新） */
    private final SysUserMapper sysUserMapper;

    /** 角色-权限 Mapper（完整性校验用） */
    private final SysRolePermissionMapper sysRolePermissionMapper;

    /** 成绩 Mapper（完整性校验用） */
    private final BizScoreMapper bizScoreMapper;

    /** 密码编码器（M2 收口：构造注入 SecurityBeans 容器单例，替代原静态单例获取） */
    private final PasswordEncoder passwordEncoder;

    /**
     * 构造注入（构造器注入便于测试与不可变依赖）。
     *
     * @param sysUserMapper           用户 Mapper
     * @param sysRolePermissionMapper 角色-权限 Mapper
     * @param bizScoreMapper          成绩 Mapper
     * @param passwordEncoder         密码编码器（PBKDF2）
     */
    public DbSeedRunner(SysUserMapper sysUserMapper,
                        SysRolePermissionMapper sysRolePermissionMapper,
                        BizScoreMapper bizScoreMapper,
                        PasswordEncoder passwordEncoder) {
        this.sysUserMapper = sysUserMapper;
        this.sysRolePermissionMapper = sysRolePermissionMapper;
        this.bizScoreMapper = bizScoreMapper;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * 启动收尾入口：先回填密码（失败即抛出，阻断启动），再做强弱校验。
     *
     * @param args 应用启动参数
     */
    @Override
    public void run(ApplicationArguments args) {
        // 职责一：密码回填（fail-fast，失败抛异常终止启动）
        backfillPasswordHashes();
        // 职责二：种子完整性校验（仅告警，不阻断）
        verifySeedData();
    }

    /**
     * 扫描占位标记行并回填真实 PBKDF2 哈希（每用户独立随机盐）。
     *
     * <p>任何异常（查询失败/未知账号/哈希失败）都记 log.error 后原样抛出，
     * 由 Spring Boot 以启动失败的方式快速暴露问题。</p>
     */
    private void backfillPasswordHashes() {
        try {
            List<SysUser> pending = sysUserMapper.selectList(
                    new LambdaQueryWrapper<SysUser>().eq(SysUser::getPassword, PENDING_MARK));
            if (pending.isEmpty()) {
                log.info("[DbSeedRunner] no pending password placeholder, skip backfill.");
                return;
            }
            for (SysUser user : pending) {
                String raw = RAW_PASSWORDS.get(user.getUsername());
                if (raw == null) {
                    // 种子里出现了映射表之外的占位账号：数据不完整，按 fail-fast 处理
                    throw new IllegalStateException(
                            "占位账号缺少明文密码映射，请补充 DbSeedRunner.RAW_PASSWORDS: "
                                    + user.getUsername());
                }
                // encode 每次独立生成 16 字节随机盐，同明文不同用户哈希不同（防彩虹表）
                user.setPassword(passwordEncoder.encode(raw));
                sysUserMapper.updateById(user);
                log.info("[DbSeedRunner] password hash backfilled for user: {}", user.getUsername());
            }
            log.info("[DbSeedRunner] PBKDF2 backfill done, total {} user(s).", pending.size());
        } catch (Exception e) {
            log.error("[DbSeedRunner] password backfill FAILED, application will stop.", e);
            // 直接抛出 -> SpringApplication.run 失败 -> 进程退出（fail-fast）
            throw e instanceof RuntimeException re ? re : new IllegalStateException(e);
        }
    }

    /**
     * 种子完整性校验（只告警不阻断）：
     * sys_role_permission 总数 &gt; 0；biz_score 已发布（status=1）数 &gt; 0。
     */
    private void verifySeedData() {
        Long rolePermCount = sysRolePermissionMapper.selectCount(null);
        if (rolePermCount == null || rolePermCount <= 0) {
            log.warn("[DbSeedRunner] seed check: sys_role_permission is EMPTY, "
                    + "RBAC authorization will not work. Check sql/data.sql execution.");
        }
        Long publishedScoreCount = bizScoreMapper.selectCount(
                new LambdaQueryWrapper<BizScore>().eq(BizScore::getStatus, 1));
        if (publishedScoreCount == null || publishedScoreCount <= 0) {
            log.warn("[DbSeedRunner] seed check: no PUBLISHED biz_score (status=1), "
                    + "rank/warning/demo pages will be empty. Check sql/data.sql execution.");
        }
        log.info("[DbSeedRunner] seed check done: role_permissions={}, published_scores={}",
                rolePermCount, publishedScoreCount);
    }
}
