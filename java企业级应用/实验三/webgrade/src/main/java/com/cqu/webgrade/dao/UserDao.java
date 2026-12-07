package com.cqu.webgrade.dao;

import com.cqu.webgrade.domain.entity.Role;
import com.cqu.webgrade.domain.entity.User;
import com.cqu.webgrade.jdbc.JdbcTemplate;

import java.sql.ResultSet;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 用户 DAO（sys_user）。
 */
public class UserDao {

    private final JdbcTemplate jdbc;

    public UserDao(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 行映射（不含角色/权限装配） */
    private static User map(ResultSet rs) throws Exception {
        User u = new User();
        u.setId(rs.getLong("id"));
        u.setUsername(rs.getString("username"));
        u.setPassword(rs.getString("password"));
        u.setSalt(rs.getString("salt"));
        u.setRealName(rs.getString("real_name"));
        u.setEmail(rs.getString("email"));
        u.setPhone(rs.getString("phone"));
        u.setStatus(rs.getInt("status"));
        u.setLoginFailCount(rs.getInt("login_fail_count"));
        java.sql.Timestamp lu = rs.getTimestamp("lock_until");
        u.setLockUntil(lu == null ? null : lu.toLocalDateTime());
        u.setCreateTime(rs.getTimestamp("create_time").toLocalDateTime());
        return u;
    }

    private static final String COLS =
            "id,username,password,salt,real_name,email,phone,status,login_fail_count,lock_until,create_time";

    /** 按用户名查询 */
    public User findByUsername(String username) {
        return jdbc.queryOne("SELECT " + COLS + " FROM sys_user WHERE username=?", UserDao::map, username);
    }

    /** 按 id 查询 */
    public User findById(long id) {
        return jdbc.queryOne("SELECT " + COLS + " FROM sys_user WHERE id=?", UserDao::map, id);
    }

    /** 用户所属角色 */
    public List<Role> findRoles(long userId) {
        return jdbc.query("""
                SELECT r.id, r.role_name, r.role_code, r.parent_id, r.description, r.status
                FROM sys_role r JOIN sys_user_role ur ON ur.role_id = r.id
                WHERE ur.user_id=? AND r.status=1
                """, rs -> {
            Role r = new Role();
            r.setId(rs.getLong("id"));
            r.setRoleName(rs.getString("role_name"));
            r.setRoleCode(rs.getString("role_code"));
            r.setParentId(rs.getLong("parent_id"));
            r.setDescription(rs.getString("description"));
            r.setStatus(rs.getInt("status"));
            return r;
        }, userId);
    }

    /** 用户权限码集合（角色 → 权限） */
    public List<String> findPermissionCodes(long userId) {
        return jdbc.query("""
                SELECT DISTINCT p.permission_code FROM sys_permission p
                JOIN sys_role_permission rp ON rp.permission_id = p.id
                JOIN sys_user_role ur ON ur.role_id = rp.role_id
                WHERE ur.user_id=? AND p.status=1
                """, rs -> rs.getString(1), userId);
    }

    /** 新增用户，返回自增 id */
    public long insert(User u) {
        return jdbc.insert("""
                INSERT INTO sys_user(username,password,salt,real_name,email,phone,status)
                VALUES(?,?,?,?,?,?,?)
                """, u.getUsername(), u.getPassword(), u.getSalt(), u.getRealName(),
                u.getEmail(), u.getPhone(), u.getStatus() == null ? 1 : u.getStatus());
    }

    /** 更新基本资料 */
    public int updateProfile(long id, String realName, String email, String phone) {
        return jdbc.update("UPDATE sys_user SET real_name=?, email=?, phone=? WHERE id=?",
                realName, email, phone, id);
    }

    /** 修改密码（新盐+新哈希） */
    public int updatePassword(long id, String salt, String hash) {
        return jdbc.update("UPDATE sys_user SET salt=?, password=? WHERE id=?", salt, hash, id);
    }

    /** 启用/禁用 */
    public int updateStatus(long id, int status) {
        return jdbc.update("UPDATE sys_user SET status=? WHERE id=?", status, id);
    }

    /** 记录登录失败：次数+1，达到阈值则设置锁定截止时间 */
    public int recordFail(long id, int failCount, LocalDateTime lockUntil) {
        return jdbc.update("UPDATE sys_user SET login_fail_count=?, lock_until=? WHERE id=?",
                failCount, lockUntil, id);
    }

    /** 登录成功清零失败计数与锁定 */
    public int resetFail(long id) {
        return jdbc.update("UPDATE sys_user SET login_fail_count=0, lock_until=NULL WHERE id=?", id);
    }

    /** 分页查询（keyword 匹配用户名/姓名） */
    public List<User> page(String keyword, int offset, int size) {
        String kw = "%" + (keyword == null ? "" : keyword.trim()) + "%";
        return jdbc.query("SELECT " + COLS + " FROM sys_user WHERE username LIKE ? OR real_name LIKE ? "
                + "ORDER BY id LIMIT ? OFFSET ?", UserDao::map, kw, kw, size, offset);
    }

    public long count(String keyword) {
        String kw = "%" + (keyword == null ? "" : keyword.trim()) + "%";
        return jdbc.queryLong("SELECT COUNT(*) FROM sys_user WHERE username LIKE ? OR real_name LIKE ?", kw, kw);
    }

    /** 全量用户数（种子数据判断用） */
    public long countAll() {
        return jdbc.queryLong("SELECT COUNT(*) FROM sys_user");
    }

    /** 删除用户及其角色关联 */
    public int delete(long id) {
        jdbc.tx(tmp -> {
            tmp.update("DELETE FROM sys_user_role WHERE user_id=?", id);
            tmp.update("DELETE FROM sys_user WHERE id=?", id);
        });
        return 1;
    }

    /** 重新分配角色（先删后插，事务） */
    public void assignRoles(long userId, List<Long> roleIds) {
        jdbc.tx(tmp -> {
            tmp.update("DELETE FROM sys_user_role WHERE user_id=?", userId);
            for (Long rid : roleIds) {
                tmp.update("INSERT INTO sys_user_role(user_id, role_id) VALUES(?,?)", userId, rid);
            }
        });
    }
}
