package com.cqu.gradecloud.common;

import java.util.Objects;

/**
 * 业务异常：Service 层在业务规则不满足时抛出，
 * 由全局异常处理器统一转换为 {@link Result} 形状的 JSON 响应。
 *
 * <p>异常必须携带 {@link ErrorCode}，使响应体的 code 与 HTTP 状态码
 * 始终与错误语义一致；消息可在默认消息基础上自定义。
 * 构造器对错误码做非空校验（快速失败），避免异常对象携带空错误码
 * 导致全局处理器转换时 NPE。</p>
 *
 * @author 20240395严浩睿
 */
public class BizException extends RuntimeException {

    /** 业务错误码（决定响应 code 与 HTTP 状态） */
    private final ErrorCode errorCode;

    /**
     * 使用错误码默认消息构造业务异常。
     *
     * @param errorCode 业务错误码（不允许为 null，否则抛 NullPointerException）
     */
    public BizException(ErrorCode errorCode) {
        super(Objects.requireNonNull(errorCode, "errorCode must not be null").getMessage());
        this.errorCode = errorCode;
    }

    /**
     * 使用自定义消息构造业务异常。
     *
     * @param errorCode 业务错误码（不允许为 null，否则抛 NullPointerException）
     * @param message   自定义提示消息
     */
    public BizException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = Objects.requireNonNull(errorCode, "errorCode must not be null");
    }

    /**
     * 获取业务错误码。
     *
     * @return 业务错误码枚举
     */
    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
