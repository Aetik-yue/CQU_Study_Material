package com.cqu.gradecloud.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cqu.gradecloud.rbac.entity.SysUser;
import com.cqu.gradecloud.rbac.mapper.SysUserMapper;
import com.cqu.gradecloud.security.PasswordEncoder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * auth 服务种子密码 PBKDF2 回填器（与实验二/四安全口径一致）。
 *
 * @author 20240395严浩睿
 */
@Component
public class DbSeedRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DbSeedRunner.class);
    private static final String PENDING_MARK = "NEED_PBKDF2_INIT";
    private static final Map<String, String> RAW_PASSWORDS = Map.of(
            "admin", "Admin@123",
            "t001", "Teacher@123",
            "s001", "Student@123");

    private final SysUserMapper sysUserMapper;
    private final PasswordEncoder passwordEncoder;

    public DbSeedRunner(SysUserMapper sysUserMapper, PasswordEncoder passwordEncoder) {
        this.sysUserMapper = sysUserMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<SysUser> pending = sysUserMapper.selectList(
                new LambdaQueryWrapper<SysUser>().eq(SysUser::getPassword, PENDING_MARK));
        if (pending.isEmpty()) {
            log.info("[Auth DbSeedRunner] no pending password placeholder.");
            return;
        }
        for (SysUser user : pending) {
            String raw = RAW_PASSWORDS.get(user.getUsername());
            if (raw != null) {
                user.setPassword(passwordEncoder.encode(raw));
                sysUserMapper.updateById(user);
            }
        }
        log.info("[Auth DbSeedRunner] backfilled PBKDF2 hashes for {} users.", pending.size());
    }
}
