package com.cqu.gradeboot.config;

import com.cqu.gradeboot.common.BizException;
import com.cqu.gradeboot.common.ErrorCode;
import com.cqu.gradeboot.common.Result;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 全局异常处理器（@RestControllerAdvice）。
 *
 * <p>把各类异常统一转换为 {@link Result} 形状的 JSON 响应，
 * HTTP 状态码与响应体 code 保持一致：</p>
 * <ul>
 *   <li>业务异常 {@link BizException} —— 按携带的错误码返回；</li>
 *   <li>参数校验失败 {@link MethodArgumentNotValidException} —— 400 + 字段级明细；</li>
 *   <li>框架 4xx 异常（404/405/400，见下方各专用 handler）—— 返回正确状态码，
 *       避免 Spring Boot 3.2+ 的 {@link NoResourceFoundException} 等被兜底吞成 500；</li>
 *   <li>其余未知异常 —— 500 兜底（完整堆栈只进日志文件，不外泄给前端）。</li>
 * </ul>
 *
 * @author 20240395严浩睿
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 日志记录器 */
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * 业务异常：转换为对应错误码的失败响应。
     *
     * @param e 业务异常（携带 ErrorCode 与自定义消息）
     * @return HTTP 状态码 = 错误码，响应体为 Result 形状
     */
    @ExceptionHandler(BizException.class)
    public ResponseEntity<Result<Void>> handleBizException(BizException e) {
        return ResponseEntity.status(e.getErrorCode().getCode())
                .body(Result.fail(e.getErrorCode(), e.getMessage()));
    }

    /**
     * 参数校验失败（@Valid / JSR-380）：返回 400 与字段级明细。
     *
     * @param e 校验异常，包含全部字段错误
     * @return HTTP 400，data 为 {字段名: 错误提示} 明细
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Result<Map<String, String>>> handleValidation(MethodArgumentNotValidException e) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError fieldError : e.getBindingResult().getFieldErrors()) {
            fieldErrors.put(fieldError.getField(), fieldError.getDefaultMessage());
        }
        log.warn("参数校验失败: {}", fieldErrors);
        // 静态工厂口径（评审整改 A9）：消除全工程唯一一处手写 new Result<>
        return ResponseEntity.badRequest()
                .body(Result.fail(ErrorCode.BAD_REQUEST, "参数校验失败", fieldErrors));
    }

    /**
     * 静态资源/路径未命中：Spring Boot 3.2+ 访问不存在的静态资源或未知路径时
     * 抛出 {@link NoResourceFoundException}（附录A 坑 22），若不加专用 handler
     * 会被兜底 {@code Exception} 处理器吞成 500，误导前端排障。
     *
     * <p>正常日志级别记录（访问不存在的地址属于常态，不打 error 刷屏）。</p>
     *
     * @param e 资源未命中异常
     * @return HTTP 404，响应体为 Result 形状
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Result<Void>> handleNoResourceFound(NoResourceFoundException e) {
        log.debug("资源不存在: {}", e.getResourcePath());
        return ResponseEntity.status(ErrorCode.NOT_FOUND.getCode())
                .body(Result.fail(ErrorCode.NOT_FOUND));
    }

    /**
     * HTTP 方法不支持：资源存在但不接受当前请求方法
     * （如对只支持 GET 的接口发 POST），返回 405 而非兜底 500。
     *
     * @param e 方法不支持异常
     * @return HTTP 405，响应体为 Result 形状
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Result<Void>> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
        log.warn("请求方法不支持: {}", e.getMessage());
        return ResponseEntity.status(ErrorCode.METHOD_NOT_ALLOWED.getCode())
                .body(Result.fail(ErrorCode.METHOD_NOT_ALLOWED));
    }

    /**
     * 请求体不可读：JSON 语法错误、字段类型不匹配等反序列化失败，
     * 返回 400 与"请求体格式错误"提示，而非兜底 500。
     *
     * @param e 请求体反序列化异常
     * @return HTTP 400，响应体为 Result 形状
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Result<Void>> handleMessageNotReadable(HttpMessageNotReadableException e) {
        log.warn("请求体格式错误: {}", e.getMessage());
        return ResponseEntity.badRequest()
                .body(Result.fail(ErrorCode.BAD_REQUEST, "请求体格式错误"));
    }

    /**
     * 兜底异常处理：未知异常一律返回 500，避免堆栈外泄。
     *
     * @param e 未知异常
     * @return HTTP 500，响应体为 Result 形状
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Result<Void>> handleUnexpected(Exception e) {
        log.error("服务器内部错误", e);
        return ResponseEntity.status(ErrorCode.SERVER_ERROR.getCode())
                .body(Result.fail(ErrorCode.SERVER_ERROR));
    }
}
