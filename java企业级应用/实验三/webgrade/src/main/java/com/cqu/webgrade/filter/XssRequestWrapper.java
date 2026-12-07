package com.cqu.webgrade.filter;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

/**
 * XSS 防护请求包装器（装饰器模式）：参数/头统一 HTML 转义。
 * <p>
 * 密码类字段（password/oldPassword/newPassword）不转义——
 * 它们只进单向哈希、永不回显，转义反而会改变明文导致校验失败。
 */
public class XssRequestWrapper extends HttpServletRequestWrapper {

    /** 不转义的参数名白名单 */
    private static final String[] RAW_PARAMS = {"password", "oldPassword", "newPassword"};

    public XssRequestWrapper(HttpServletRequest request) {
        super(request);
    }

    @Override
    public String getParameter(String name) {
        String v = super.getParameter(name);
        return isRaw(name) ? v : escape(v);
    }

    @Override
    public String[] getParameterValues(String name) {
        String[] vs = super.getParameterValues(name);
        if (vs == null || isRaw(name)) {
            return vs;
        }
        String[] out = new String[vs.length];
        for (int i = 0; i < vs.length; i++) {
            out[i] = escape(vs[i]);
        }
        return out;
    }

    @Override
    public java.util.Map<String, String[]> getParameterMap() {
        java.util.Map<String, String[]> raw = super.getParameterMap();
        java.util.Map<String, String[]> out = new java.util.LinkedHashMap<>();
        raw.forEach((k, v) -> out.put(k, getParameterValues(k)));
        return out;
    }

    @Override
    public String getHeader(String name) {
        return escape(super.getHeader(name));
    }

    private boolean isRaw(String name) {
        for (String p : RAW_PARAMS) {
            if (p.equals(name)) {
                return true;
            }
        }
        return false;
    }

    /** HTML 实体转义（防存储型 XSS 的第一道闸） */
    static String escape(String v) {
        if (v == null) {
            return null;
        }
        return v.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }
}
