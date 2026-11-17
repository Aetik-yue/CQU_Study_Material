package com.cqu.gradeboot.common;

/**
 * 统一业务错误码枚举。
 *
 * <p>Service 层抛出 {@link BizException} 时必须携带本枚举之一；
 * HTTP 状态码与响应体 code 保持一致，前端据此做统一错误处理。</p>
 *
 * @author 20240395严浩睿
 */
public enum ErrorCode {

    /** 未认证：未登录、token 缺失或已失效 */
    UNAUTHORIZED(401, "未登录或凭证已失效"),

    /** 禁止访问：已登录但缺少所需权限 */
    FORBIDDEN(403, "没有访问权限"),

    /** 资源不存在 */
    NOT_FOUND(404, "资源不存在"),

    /** 方法不支持：资源存在但不接受当前 HTTP 方法（GET/POST 误用等） */
    METHOD_NOT_ALLOWED(405, "请求方法不支持"),

    /** 请求参数错误 */
    BAD_REQUEST(400, "请求参数错误"),

    /** 登录锁定：连续失败次数过多，账号被临时锁定 */
    LOGIN_LOCKED(423, "登录失败次数过多，账号已被临时锁定"),

    /** 数据冲突：唯一键重复、并发修改等 */
    CONFLICT(409, "数据冲突"),

    /** 服务器内部错误 */
    SERVER_ERROR(500, "服务器内部错误");

    /** HTTP 状态码与响应体 code 共用的错误码 */
    private final int code;

    /** 默认错误提示消息 */
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    /**
     * 获取错误码数值。
     *
     * @return 错误码（与 HTTP 状态一致）
     */
    public int getCode() {
        return code;
    }

    /**
     * 获取默认错误提示消息。
     *
     * @return 错误提示消息
     */
    public String getMessage() {
        return message;
    }
}
