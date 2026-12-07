package com.cqu.webgrade.util;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * classpath 资源读取工具。
 * <p>
 * 用于读取 db.properties 与打包进 war 的 schema.sql（部署即建表，换机零配置）。
 */
public final class Resources {

    private Resources() {}

    /** 读取 classpath 文本文件（UTF-8） */
    public static String readText(String path) {
        try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("classpath 资源不存在: " + path);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("读取资源失败: " + path, e);
        }
    }

    /** 读取 classpath Properties */
    public static Properties readProperties(String path) {
        Properties p = new Properties();
        try (InputStream in = Thread.currentThread().getContextClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("classpath 资源不存在: " + path);
            }
            p.load(in);
            return p;
        } catch (IOException e) {
            throw new IllegalStateException("读取配置失败: " + path, e);
        }
    }

    /**
     * 解析 SQL 脚本为语句列表：剥离 -- 注释行，按分号拆分，忽略空语句。
     * 不支持存储过程等复杂块（本项目 DDL/DML 均为简单语句）。
     */
    public static List<String> splitSqlScript(String script) {
        List<String> statements = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String line : script.split("\r?\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("--") || trimmed.isEmpty()) {
                continue;
            }
            cur.append(line).append('\n');
            if (trimmed.endsWith(";")) {
                String stmt = cur.toString().trim();
                stmt = stmt.substring(0, stmt.length() - 1); // 去掉结尾分号
                if (!stmt.isBlank()) {
                    statements.add(stmt);
                }
                cur.setLength(0);
            }
        }
        String rest = cur.toString().trim();
        if (!rest.isBlank()) {
            statements.add(rest);
        }
        return statements;
    }
}
