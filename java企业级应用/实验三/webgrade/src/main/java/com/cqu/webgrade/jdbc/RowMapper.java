package com.cqu.webgrade.jdbc;

/**
 * 行映射函数接口：把 ResultSet 当前行映射为一个 Java 对象。
 * <p>
 * 自研 JdbcTemplate 的核心抽象之一，lambda 即可使用，
 * 例如 {@code rs -> new Student(rs.getLong("id"), rs.getString("name"))}。
 *
 * @param <T> 目标对象类型
 */
@FunctionalInterface
public interface RowMapper<T> {

    /**
     * 映射当前行。
     *
     * @param rs 已定位到当前行的结果集
     * @return 映射后的对象
     * @throws Exception 读取字段或构造对象失败
     */
    T mapRow(java.sql.ResultSet rs) throws Exception;
}
