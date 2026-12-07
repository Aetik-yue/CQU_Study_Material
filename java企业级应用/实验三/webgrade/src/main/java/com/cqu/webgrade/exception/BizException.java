package com.cqu.webgrade.exception;

/**
 * 业务异常：Service 校验失败/数据权限不足等统一抛出，
 * BaseServlet 捕获后按请求类型渲染 JSON 或错误提示。
 */
public class BizException extends RuntimeException {

    /** HTTP 语义码（403 无权 / 400 参数 / 404 不存在 / 500 通用） */
    private final int code;

    public BizException(String message) {
        this(400, message);
    }

    public BizException(int code, String message) {
        super(message);
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    public static BizException forbidden(String msg) {
        return new BizException(403, msg == null ? "无权访问该数据" : msg);
    }

    public static BizException notFound(String msg) {
        return new BizException(404, msg == null ? "数据不存在" : msg);
    }
}
