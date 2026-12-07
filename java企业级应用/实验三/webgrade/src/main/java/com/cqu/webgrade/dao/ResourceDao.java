package com.cqu.webgrade.dao;

import com.cqu.webgrade.domain.entity.Resource;
import com.cqu.webgrade.jdbc.JdbcTemplate;

import java.sql.ResultSet;
import java.util.List;

/**
 * 资源 DAO（sys_resource）。
 */
public class ResourceDao {

    private final JdbcTemplate jdbc;

    public ResourceDao(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static Resource map(ResultSet rs) throws Exception {
        Resource r = new Resource();
        r.setId(rs.getLong("id"));
        r.setResourceName(rs.getString("resource_name"));
        r.setResourceCode(rs.getString("resource_code"));
        r.setResourceType(rs.getString("resource_type"));
        r.setResourcePath(rs.getString("resource_path"));
        r.setDescription(rs.getString("description"));
        r.setStatus(rs.getInt("status"));
        r.setCreateTime(rs.getTimestamp("create_time").toLocalDateTime());
        return r;
    }

    public List<Resource> page(String keyword, int offset, int size) {
        String kw = "%" + (keyword == null ? "" : keyword.trim()) + "%";
        return jdbc.query("SELECT id,resource_name,resource_code,resource_type,resource_path,description,status,create_time "
                + "FROM sys_resource WHERE resource_name LIKE ? OR resource_code LIKE ? ORDER BY id LIMIT ? OFFSET ?",
                ResourceDao::map, kw, kw, size, offset);
    }

    public long count(String keyword) {
        String kw = "%" + (keyword == null ? "" : keyword.trim()) + "%";
        return jdbc.queryLong("SELECT COUNT(*) FROM sys_resource WHERE resource_name LIKE ? OR resource_code LIKE ?", kw, kw);
    }

    public long insert(Resource r) {
        return jdbc.insert("INSERT INTO sys_resource(resource_name,resource_code,resource_type,resource_path,description) VALUES(?,?,?,?,?)",
                r.getResourceName(), r.getResourceCode(), r.getResourceType(), r.getResourcePath(), r.getDescription());
    }

    public int update(Resource r) {
        return jdbc.update("UPDATE sys_resource SET resource_name=?, resource_code=?, resource_type=?, resource_path=?, description=? WHERE id=?",
                r.getResourceName(), r.getResourceCode(), r.getResourceType(), r.getResourcePath(), r.getDescription(), r.getId());
    }

    public int delete(long id) {
        return jdbc.update("DELETE FROM sys_resource WHERE id=?", id);
    }
}
