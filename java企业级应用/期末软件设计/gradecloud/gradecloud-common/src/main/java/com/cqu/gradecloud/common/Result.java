package com.cqu.gradecloud.common;

/**
 * 统一 REST 响应包装类（全局接口返回体契约）。
 *
 * <p>所有接口一律返回该结构：{@code code=0} 表示成功，非 0（4xx/5xx）表示失败；
 * 前端请求层据此统一判断业务结果。</p>
 *
 * <p>统一通过静态工厂 {@link #ok()} / {@link #fail(ErrorCode)} 创建，
 * 响应形状为 {@code {code, message, data}}（静态工厂模式）。</p>
 *
 * @param <T> 业务数据类型
 * @author 20240395严浩睿
 */
public class Result<T> {

    /** 响应码：0 成功；4xx 客户端错误；5xx 服务端错误 */
    private int code;

    /** 提示消息：成功为 success，失败为具体原因 */
    private String message;

    /** 业务数据载荷，失败时可为 null */
    private T data;

    /**
     * 仅供反序列化使用的无参构造。
     */
    public Result() {
    }

    /**
     * 构造统一响应体。
     *
     * @param code    响应码
     * @param message 提示消息
     * @param data    业务数据
     */
    public Result(int code, String message, T data) {
        this.code = code;
        this.message = message;
        this.data = data;
    }

    /**
     * 成功响应（无数据）。
     *
     * @param <T> 数据类型
     * @return code=0、message=success 的成功响应
     */
    public static <T> Result<T> ok() {
        return new Result<>(0, "success", null);
    }

    /**
     * 成功响应（携带数据）。
     *
     * @param data 业务数据
     * @param <T>  数据类型
     * @return code=0、message=success、data=入参 的成功响应
     */
    public static <T> Result<T> ok(T data) {
        return new Result<>(0, "success", data);
    }

    /**
     * 成功响应（自定义提示消息 + 数据载荷，M5.2 评审整改：重复发布幂等短路）。
     *
     * <p>适用场景：成功但"无变更"——如对已全部发布的班级重复 POST
     * /api/scores/publish，需要把幂等结论写进 message 让前端原样展示，
     * 而不是恒为 success 的通用提示。全工程一律走静态工厂创建响应体，
     * 不手写 {@code new Result<>(...)}（唯一例外：反序列化）。</p>
     *
     * @param message 成功提示消息（如"成绩已全部发布，无变更"）
     * @param data    业务数据（可为 null）
     * @param <T>     数据类型
     * @return code=0、message=入参、data=入参 的成功响应
     */
    public static <T> Result<T> ok(String message, T data) {
        return new Result<>(0, message, data);
    }

    /**
     * 失败响应（由错误码枚举推导默认提示消息）。
     *
     * @param errorCode 业务错误码枚举
     * @param <T>       数据类型
     * @return code 与 message 取自枚举的失败响应
     */
    public static <T> Result<T> fail(ErrorCode errorCode) {
        return new Result<>(errorCode.getCode(), errorCode.getMessage(), null);
    }

    /**
     * 失败响应（错误码枚举 + 自定义提示消息）。
     *
     * @param errorCode 业务错误码枚举（决定 code）
     * @param message   自定义提示消息
     * @param <T>       数据类型
     * @return 失败响应
     */
    public static <T> Result<T> fail(ErrorCode errorCode, String message) {
        return new Result<>(errorCode.getCode(), message, null);
    }

    /**
     * 失败响应（错误码枚举 + 自定义提示消息 + 业务数据，评审整改 A9 重载）。
     *
     * <p>适用场景：失败时仍需携带明细载荷（如 400 参数校验失败返回
     * {字段名: 错误提示} 明细）。全工程失败响应一律走本静态工厂族，
     * 不得手写 {@code new Result<>(...)}（唯一例外：反序列化）。</p>
     *
     * @param errorCode 业务错误码枚举（决定 code）
     * @param message   自定义提示消息
     * @param data      失败明细数据（可为 null）
     * @param <T>       数据类型
     * @return 失败响应
     */
    public static <T> Result<T> fail(ErrorCode errorCode, String message, T data) {
        return new Result<>(errorCode.getCode(), message, data);
    }

    /**
     * 获取响应码。
     *
     * @return 响应码
     */
    public int getCode() {
        return code;
    }

    /**
     * 设置响应码。
     *
     * @param code 响应码
     */
    public void setCode(int code) {
        this.code = code;
    }

    /**
     * 获取提示消息。
     *
     * @return 提示消息
     */
    public String getMessage() {
        return message;
    }

    /**
     * 设置提示消息。
     *
     * @param message 提示消息
     */
    public void setMessage(String message) {
        this.message = message;
    }

    /**
     * 获取业务数据。
     *
     * @return 业务数据
     */
    public T getData() {
        return data;
    }

    /**
     * 设置业务数据。
     *
     * @param data 业务数据
     */
    public void setData(T data) {
        this.data = data;
    }
}
