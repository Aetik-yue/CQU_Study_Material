package com.cqu.webgrade.dao;

import com.cqu.webgrade.domain.entity.Role;
import com.cqu.webgrade.jdbc.JdbcTemplate;

import java.sql.ResultSet;
import java.util.List;

/**
 * 角色 DAO（sys_role）。
 */
public class RoleDao {

    private final JdbcTemplate jdbc;

    public RoleDao(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static Role map(ResultSet rs) throws Exception {
        Role r = new Role();
        r.setId(rs.getLong("id"));
        r.setRoleName(rs.getString("role_name"));
        r.setRoleCode(rs.getString("role_code"));
        r.setParentId(rs.getLong("parent_id"));
        r.setDescription(rs.getString("description"));
        r.setStatus(rs.getInt("status"));
        r.setCreateTime(rs.getTimestamp("create_time").toLocalDateTime());
        return r;
    }

    private static final String COLS = "id,role_name,role_code,parent_id,description,status,create_time";

    public List<Role> findAll() {
        return jdbc.query("SELECT " + COLS + " FROM sys_role ORDER BY id", RoleDao::map);
    }

    public Role findById(long id) {
        return jdbc.queryOne("SELECT " + COLS + " FROM sys_role WHERE id=?", RoleDao::map, id);
    }

    public long insert(Role r) {
        return jdbc.insert("INSERT INTO sys_role(role_name,role_code,parent_id,description) VALUES(?,?,?,?)",
                r.getRoleName(), r.getRoleCode(), r.getParentId() == null ? 0L : r.getParentId(), r.getDescription());
    }

    public int update(Role r) {
        return jdbc.update("UPDATE sys_role SET role_name=?, role_code=?, description=? WHERE id=?",
                r.getRoleName(), r.getRoleCode(), r.getDescription(), r.getId());
    }

    public int delete(long id) {
        jdbc.tx(tmp -> {
            tmp.update("DELETE FROM sys_role_permission WHERE role_id=?", id);
            tmp.update("DELETE FROM sys_user_role WHERE role_id=?", id);
            tmp.update("DELETE FROM sys_role WHERE id=?", id);
        });
        return 1;
    }

    /** 角色已绑定的权限 id */
    public List<Long> findPermissionIds(long roleId) {
        return jdbc.query("SELECT permission_id FROM sys_role_permission WHERE role_id=?",
                rs -> rs.getLong(1), roleId);
    }

    /** 重新分配角色权限（事务） */
    public void assignPermissions(long roleId, List<Long> permIds) {
        jdbc.tx(tmp -> {
            tmp.update("DELETE FROM sys_role_permission WHERE role_id=?", roleId);
            for (Long pid : permIds) {
                tmp.update("INSERT INTO sys_role_permission(role_id, permission_id) VALUES(?,?)", roleId, pid);
            }
        });
    }
}
