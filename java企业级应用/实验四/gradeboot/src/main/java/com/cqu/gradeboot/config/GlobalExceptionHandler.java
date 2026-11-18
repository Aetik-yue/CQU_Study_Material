package com.cqu.gradeboot.config;

import com.cqu.gradeboot.common.BizException;
import com.cqu.gradeboot.common.ErrorCode;
import com.cqu.gradeboot.common.Result;
import com.cqu.gradeboot.event.AuditEvent;
import com.cqu.gradeboot.event.AuditPublisher;
import com.cqu.gradeboot.security.LoginUser;
import com.cqu.gradeboot.security.UserContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 全局异常处理器（@RestControllerAdvice）。
 *
 * <p>把各类异常统一转换为 {@link Result} 形状的 JSON 响应，
 * HTTP 状态码与响应体 code 保持一致：</p>
 * <ul>
 *   <li>业务异常 {@link BizException} —— 按携带的错误码返回，并做失败审计兜底
 *       （module=error；401/403 语义已由认证/鉴权专职层留痕故跳过，避免双写）；</li>
 *   <li>参数校验失败 {@link MethodArgumentNotValidException} —— 400 + 字段级明细；</li>
 *   <li>数据库唯一约束/完整性冲突（评审整改 B7）—— 409"数据重复或已被引用"，
 *       并发撞唯一约束不再 500；</li>
 *   <li>框架 4xx 异常（404/405/400，见下方各专用 handler）—— 返回正确状态码，
 *       避免 Spring Boot 3.2+ 的 {@link NoResourceFoundException} 等被兜底吞成 500；</li>
 *   <li>其余未知异常 —— 500 兜底（完整堆栈只进日志文件，不外泄给前端）。</li>
 * </ul>
 *
 * <p><strong>审计盲区说明（评审整改 C5，教学口径接受）</strong>：以下失败不落
 * sys_audit_log——(1) 禁用用户被 JwtAuthInterceptor 以 401 拒绝；(2) 业务级
 * 数据权限 403（Service 内抛 BizException(FORBIDDEN)，如越权查他人班级）。
 * 两类失败按 {@link #handleBizException} 的统一 401/403 跳过逻辑不重复留痕
 * （URL 级越权 403 已由 PermissionInterceptor、权限码不足 403 已由
 * PermissionAspect 留痕，双写会造成审计噪音）；上述盲区仅剩
 * "登录即达、无权限码语义"的少量数据范围判定场景，教学演示环境接受，
 * 生产化时应补 Service 级 FORBIDDEN 审计钩子。</p>
 *
 * @author 20240395严浩睿
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 日志记录器 */
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** 审计事件发布器（业务失败审计兜底，M3 起由容器注入） */
    private final AuditPublisher auditPublisher;

    /**
     * 构造注入（M3：业务失败审计兜底需要发布器）。
     *
     * @param auditPublisher 审计事件发布器
     */
    public GlobalExceptionHandler(AuditPublisher auditPublisher) {
        this.auditPublisher = auditPublisher;
    }

    /**
     * 业务异常：转换为对应错误码的失败响应 + 失败审计兜底。
     *
     * <p>审计兜底口径（M3 implement.md：成功由 Service publishSuccess、
     * 失败由全局异常处理兜底）：<strong>401/403 语义的失败不在此处发布</strong>
     * ——它们已由专职层留痕（认证失败：JwtAuthInterceptor/AuthController；
     * 越权失败：PermissionInterceptor/PermissionAspect），重复发布会造成双份记录；
     * 其余业务规则失败（400/404/409/423/500 语义）统一以 module=error 留痕，
     * target 取"HTTP 方法 + 请求 URI"。</p>
     *
     * @param e 业务异常（携带 ErrorCode 与自定义消息）
     * @return HTTP 状态码 = 错误码，响应体为 Result 形状
     */
    @ExceptionHandler(BizException.class)
    public ResponseEntity<Result<Void>> handleBizException(BizException e) {
        publishBizFailAudit(e);
        return ResponseEntity.status(e.getErrorCode().getCode())
                .body(Result.fail(e.getErrorCode(), e.getMessage()));
    }

    /**
     * 发布业务失败审计兜底事件（module=error，401/403 语义跳过避免与专职层双写）。
     *
     * @param e 业务异常
     */
    private void publishBizFailAudit(BizException e) {
        ErrorCode code = e.getErrorCode();
        if (code == ErrorCode.UNAUTHORIZED || code == ErrorCode.FORBIDDEN) {
            // 认证失败（module=auth）与越权失败（module=authz）已由专职层留痕
            return;
        }
        LoginUser user = UserContext.get(); // 未登录容错为 null
        auditPublisher.publish(AuditEvent.fail(
                user == null ? null : user.getUserId(),
                user == null ? null : user.getUsername(),
                "error", code.name(), currentRequestTarget(), e.getMessage(),
                auditPublisher.currentIp(), 0L));
    }

    /**
     * 取当前请求的 "METHOD URI" 作为审计 target（无请求上下文返回空串）。
     *
     * @return 如 "POST /api/students"；不可得时为空串
     */
    private String currentRequestTarget() {
        try {
            ServletRequestAttributes attrs =
                    (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes();
            return attrs.getRequest().getMethod() + " " + attrs.getRequest().getRequestURI();
        } catch (IllegalStateException e) {
            return "";
        }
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
     * 上传文件超限 / 表单格式错误（M6 导入等 multipart 端点）：Spring 在文件超过
     * {@code spring.servlet.multipart.max-file-size}（application.yml 配 10MB）或
     * multipart 解析失败时抛 {@link MaxUploadSizeExceededException}（后者之子类），
     * 一律转 400 + 友好文案，而非兜底 500。
     *
     * <p>方法入参声明为父类 {@link MultipartException}：既能接住超限子类，也能接住
     * "表单格式错误"（缺少 boundary / 非 multipart Content-Type 等）——两类都是客户端
     * 请求问题，语义统一为 400。审计口径：与 400 校验失败一致不单独落审计
     * （客户端输入问题，非高危业务操作）。</p>
     *
     * @param e 上传/表单异常（MaxUploadSizeExceededException 或其父类 MultipartException）
     * @return HTTP 400，响应体为 Result 形状
     */
    @ExceptionHandler({MaxUploadSizeExceededException.class, MultipartException.class})
    public ResponseEntity<Result<Void>> handleMultipart(MultipartException e) {
        log.warn("文件上传异常: {}", e.getMessage());
        return ResponseEntity.badRequest()
                .body(Result.fail(ErrorCode.BAD_REQUEST, "文件大小超出限制（最大 10MB）或表单格式错误"));
    }

    /**
     * 唯一约束冲突（评审整改 B7）：并发提交撞 uk 唯一键（如并发选课、并发建号）
     * 抛 {@link DuplicateKeyException}，不加专用 handler 会被兜底吞成 500。
     *
     * <p>统一返回 409"数据重复或已被引用"；Service 层已自带更精确文案的
     * 重复校验（先查后插），本 handler 是并发窗口的兜底，不在此处拼装
     * 具体业务语义。审计口径：与 404/405 框架异常一致不落审计
     * （唯一键冲突多为幂等重试/并发竞态，非高危操作）。</p>
     *
     * @param e 唯一约束冲突异常
     * @return HTTP 409，响应体为 Result 形状
     */
    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<Result<Void>> handleDuplicateKey(DuplicateKeyException e) {
        log.warn("唯一约束冲突: {}", e.getMessage());
        return ResponseEntity.status(ErrorCode.CONFLICT.getCode())
                .body(Result.fail(ErrorCode.CONFLICT, "数据重复或已被引用"));
    }

    /**
     * 数据完整性冲突（评审整改 B7）：外键级引用约束、非空列写 null 等
     * {@link DataIntegrityViolationException}（含其子类 {@link DuplicateKeyException}
     * ——子类 handler 优先命中，此处承接其余完整性冲突），返回 409 而非兜底 500。
     *
     * @param e 数据完整性冲突异常
     * @return HTTP 409，响应体为 Result 形状
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Result<Void>> handleDataIntegrity(DataIntegrityViolationException e) {
        log.warn("数据完整性冲突: {}", e.getMessage());
        return ResponseEntity.status(ErrorCode.CONFLICT.getCode())
                .body(Result.fail(ErrorCode.CONFLICT, "数据重复或已被引用"));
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
