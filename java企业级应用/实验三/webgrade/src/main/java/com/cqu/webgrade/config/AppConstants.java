package com.cqu.webgrade.config;

/**
 * 全局常量（不可实例化）。
 * <p>
 * 集中管理 session 键名、默认值、安全参数等，避免散落各处的魔法字符串。
 */
public final class AppConstants {

    private AppConstants() {}

    /** session 中当前登录用户的键名 */
    public static final String SESSION_USER = "currentUser";

    /** session 中 CSRF token 的键名 */
    public static final String SESSION_CSRF = "_csrf";

    /** session 中图形验证码的键名 */
    public static final String SESSION_CAPTCHA = "captcha";

    /** flash 消息（PRG 模式一次性提示）的 session 键名 */
    public static final String SESSION_FLASH = "flashMsg";

    /** 默认分页大小 */
    public static final int DEFAULT_PAGE_SIZE = 10;

    /** 记住我 Cookie 名称 */
    public static final String COOKIE_REMEMBER = "rm_token";

    /** 记住我有效期（秒）：7 天 */
    public static final int REMEMBER_TTL_SECONDS = 7 * 24 * 3600;

    /** 连续登录失败锁定阈值 */
    public static final int LOGIN_FAIL_LOCK_THRESHOLD = 5;

    /** 登录失败锁定时长（分钟） */
    public static final int LOGIN_LOCK_MINUTES = 15;

    /** 角色编码 */
    public static final String ROLE_ADMIN = "ROLE_ADMIN";
    public static final String ROLE_TEACHER = "ROLE_TEACHER";
    public static final String ROLE_STUDENT = "ROLE_STUDENT";

    /** 审计客户端标识 */
    public static final String CLIENT_TAG = "WEB";

    /** 主题 Cookie/存储键（前端 localStorage，仅注释说明） */
    public static final String THEME_KEY = "webgrade-theme";
}
