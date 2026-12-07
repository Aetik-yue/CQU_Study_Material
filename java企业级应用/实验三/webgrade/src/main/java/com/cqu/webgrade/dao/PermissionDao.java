package com.cqu.webgrade.dao;

import com.cqu.webgrade.domain.entity.Permission;
import com.cqu.webgrade.jdbc.JdbcTemplate;

import java.sql.ResultSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 权限 DAO（sys_permission）：权限树数据源。
 */
public class PermissionDao {

    private final JdbcTemplate jdbc;

    public PermissionDao(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static Permission map(ResultSet rs) throws Exception {
        Permission p = new Permission();
        p.setId(rs.getLong("id"));
        p.setPermissionName(rs.getString("permission_name"));
        p.setPermissionCode(rs.getString("permission_code"));
        p.setPermissionType(rs.getString("permission_type"));
        p.setParentId(rs.getLong("parent_id"));
        p.setResourceId(rs.getLong("resource_id") == 0 ? null : rs.getLong("resource_id"));
        p.setPath(rs.getString("path"));
        p.setIcon(rs.getString("icon"));
        p.setSortOrder(rs.getInt("sort_order"));
        p.setStatus(rs.getInt("status"));
        return p;
    }

    private static final String COLS =
            "id,permission_name,permission_code,permission_type,parent_id,resource_id,path,icon,sort_order,status";

    public List<Permission> findAll() {
        return jdbc.query("SELECT " + COLS + " FROM sys_permission ORDER BY sort_order, id", PermissionDao::map);
    }

    public Permission findById(long id) {
        return jdbc.queryOne("SELECT " + COLS + " FROM sys_permission WHERE id=?", PermissionDao::map, id);
    }

    /** 按权限码查询（种子数据绑定时使用） */
    public Long findIdByCode(String code) {
        return jdbc.queryOne("SELECT id FROM sys_permission WHERE permission_code=?",
                rs -> rs.getLong(1), code);
    }

    public long insert(Permission p) {
        return jdbc.insert("""
                INSERT INTO sys_permission(permission_name,permission_code,permission_type,parent_id,path,icon,sort_order)
                VALUES(?,?,?,?,?,?,?)
                """, p.getPermissionName(), p.getPermissionCode(), p.getPermissionType(),
                p.getParentId() == null ? 0L : p.getParentId(), p.getPath(), p.getIcon(),
                p.getSortOrder() == null ? 0 : p.getSortOrder());
    }

    public int update(Permission p) {
        return jdbc.update("""
                UPDATE sys_permission SET permission_name=?, permission_code=?, path=?, icon=?, sort_order=?
                WHERE id=?
                """, p.getPermissionName(), p.getPermissionCode(), p.getPath(), p.getIcon(),
                p.getSortOrder() == null ? 0 : p.getSortOrder(), p.getId());
    }

    public int delete(long id) {
        jdbc.tx(tmp -> {
            tmp.update("DELETE FROM sys_role_permission WHERE permission_id=?", id);
            tmp.update("DELETE FROM sys_permission WHERE parent_id=?", id);
            tmp.update("DELETE FROM sys_permission WHERE id=?", id);
        });
        return 1;
    }

    /** 全部 MENU 权限（动态菜单数据源），按 sort_order 有序 */
    public List<Permission> findMenus() {
        return jdbc.query("SELECT " + COLS + " FROM sys_permission WHERE permission_type='MENU' AND status=1 "
                + "ORDER BY sort_order, id", PermissionDao::map);
    }

    /** 在内存中把平铺列表组装为树（parent_id=0 为根） */
    public static List<Permission> buildTree(List<Permission> flat) {
        Map<Long, Permission> idx = new LinkedHashMap<>();
        for (Permission p : flat) {
            idx.put(p.getId(), p);
        }
        List<Permission> roots = new java.util.ArrayList<>();
        for (Permission p : flat) {
            if (p.getParentId() == null || p.getParentId() == 0 || !idx.containsKey(p.getParentId())) {
                roots.add(p);
            } else {
                idx.get(p.getParentId()).getChildren().add(p);
            }
        }
        return roots;
    }
}
