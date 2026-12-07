package com.cqu.gradecloud.notify;

import com.cqu.gradecloud.common.PageResult;
import com.cqu.gradecloud.common.Result;
import com.cqu.gradecloud.security.RequiresPermission;
import com.cqu.gradecloud.security.UserContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;

/**
 * 通知中心接口（/api/notifications/**，M7.2）。
 *
 * <p><strong>双登记纪律（附录A 坑 30）</strong>：</p>
 * <ul>
 *   <li>{@code GET /api/notifications}（列表）与 {@code GET /api/notifications/unread-count}
 *       （未读数）命中 PermissionInterceptor 规则 {@code ^/api/notifications(/.*)?$ GET
 *       → notify:view}，方法级同码 {@code @RequiresPermission("notify:view")} 双登记；
 *       <strong>/stream 子路径同规则同码</strong>（SSE 也是 notify:view）——三角色
 *       种子均授 notify:view，实际语义等同"登录即可"；</li>
 *   <li>{@code PUT /api/notifications/{id}/read} 与 {@code PUT /api/notifications/read-all}
 *       <strong>无 URL 规则</strong>（规则表只登记 GET → notify:view）——按拦截器
 *       语义"无规则命中 = 登录即可"，方法级同样<strong>不挂</strong>
 *       @RequiresPermission（挂任何码都与"登录即可"契约冲突）；本人强制由
 *       {@link NotificationService} 内部 user_id = UserContext 保证；</li>
 *   <li>{@code GET /api/my/warnings} 等 /api/my/** 由既有 {@code ^/api/my(/.*)?$ GET
 *       → my:score} 覆盖（M5 已有，见 RULES 注释）。</li>
 * </ul>
 *
 * <p><strong>SSE 端点（/api/notifications/stream）</strong>：EventSource 不能带
 * 自定义 header（浏览器限制），token 走 {@code ?access_token=} query——
 * {@link com.cqu.gradecloud.security.JwtAuthInterceptor} 已为该精确路径特判
 * （M2 预留口子，仅该端点且无 Authorization 头时生效）。token 用
 * {@code GET /api/auth/sse-token} 签发的 <strong>5 分钟短时 token</strong>
 * （M7 整改：URL 暴露面从常规 access 的 2h 收敛到 5min，见 AuthController.sseToken）。
 * 响应 {@code text/event-stream}，事件 {@code "notify"} payload
 * {@code {title, content, type}}（type 与 sys_notification.type 同字典，
 * 前端按 type 映射 toast 语义色），30s 心跳注释行 {@code ": ping"}，
 * 异常/断开即时从注册表清理（坑 11）；登出/改密经
 * {@link SsePushService#removeByUser} 主动驱逐。
 * <strong>SSE 响应不得压缩/缓冲</strong>：本工程未开 server.compression，
 * 且响应直写 SseEmitter 不经 Result 包装与字符缓冲转换。</p>
 *
 * @author 20240395严浩睿
 */
@Tag(name = "notify", description = "通知中心：列表/未读数/已读/SSE 流")
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    /**
     * SSE 首帧下发的重连提示毫秒数（reconnectTime，契约钉死 3000）。
     *
     * <p>语义：浏览器 EventSource 断线后按该值节流重连（前端 store 另有
     * 3s 重连定时器 + 10 次上限的双保险，两侧口径一致）；与前端
     * {@code stores/notify.js} 的 SSE_RECONNECT_DELAY_MS 对齐。</p>
     */
    private static final long RECONNECT_HINT_MS = 3000L;

    /** 通知 Service（查询/已读侧，本人强制） */
    private final NotificationService notificationService;

    /** SSE 推送服务（注册表 + 推送 + 心跳） */
    private final SsePushService ssePushService;

    /** Jackson 序列化器（SSE 首帧 payload 序列化，复用容器单例口径） */
    private final ObjectMapper objectMapper;

    /**
     * 构造注入。
     *
     * @param notificationService 通知 Service
     * @param ssePushService      SSE 推送服务
     * @param objectMapper        Jackson 序列化器（首帧 payload）
     */
    public NotificationController(NotificationService notificationService,
                                  SsePushService ssePushService,
                                  ObjectMapper objectMapper) {
        this.notificationService = notificationService;
        this.ssePushService = ssePushService;
        this.objectMapper = objectMapper;
    }

    /**
     * 分页查询本人通知（最新在前；user_id 由登录态强制）。
     *
     * @param query 分页参数
     * @return 通知分页
     */
    @Operation(summary = "本人通知分页（created_at/id 倒序）")
    @GetMapping
    @RequiresPermission("notify:view")
    public Result<PageResult<NotificationVO>> page(NotificationPageQuery query) {
        return Result.ok(notificationService.page(query));
    }

    /**
     * 查询本人未读数（红点 badge）。
     *
     * <p>载荷类型口径：契约记 {@code Result<Long>}，但坑 25 纪律要求<strong>计数类
     * 数值语义字段保持 JSON 数值</strong>——Long 会被全局 Long→String 策略字符串化
     * （前端徽点 {@code +1} 变字符串拼接 "11"），故与 ScoreController.generate/
     * publish 的计数端点先例一致用 {@code Integer}（未读数恒 &lt; 2^31，无溢出面），
     * JSON 输出为原始数值，语义与契约的 Long 等价。</p>
     *
     * @return 未读条数
     */
    @Operation(summary = "本人未读数（红点 badge 数据源）")
    @GetMapping("/unread-count")
    @RequiresPermission("notify:view")
    public Result<Integer> unreadCount() {
        return Result.ok((int) notificationService.unreadCount());
    }

    /**
     * 单条通知置已读（登录即可；本人强制，越权 403）。
     *
     * @param id 通知 id
     * @return 空载荷成功响应
     */
    @Operation(summary = "单条通知置已读（本人强制；非本人 403）")
    @PutMapping("/{id}/read")
    public Result<Void> markRead(@PathVariable Long id) {
        notificationService.markRead(id);
        return Result.ok();
    }

    /**
     * 本人全部通知置已读（一键已读，红点清零）。
     *
     * @return 空载荷成功响应
     */
    @Operation(summary = "本人全部通知一键已读")
    @PutMapping("/read-all")
    public Result<Void> markAllRead() {
        notificationService.markAllRead();
        return Result.ok();
    }

    /**
     * SSE 通知流（{@code ?access_token=<jwt>} 鉴权，M7.2）。
     *
     * <p>流程：创建 <strong>0L 不超时</strong>的 SseEmitter（生命周期由 30s 心跳
     * 探测回收，见 SsePushService 类 Javadoc 口径）→ 注册进推送表并按当前账号
     * 归档 → 发首帧 {@code "connected"} 事件（客户端据此确认流已建立，附
     * reconnectTime {@link #RECONNECT_HINT_MS} 供断线重连节流）→ 返回 emitter
     * 交 Spring MVC 异步保持。</p>
     *
     * <p><strong>首帧 payload 序列化口径（M7 评审整改）</strong>：旧实现手拼
     * JSON 字符串（{@code "{\"accountId\":" + accountId + "}"}）——accountId 是
     * long 裸拼理论上安全，但手拼口径与全局 Jackson 策略不一致（Long→String
     * 序列化在 Result 信封外不生效，但未来若加字段极易漏转义），改为
     * {@link ObjectMapper} 序列化 Map，与 notify 事件 payload 同一出口。</p>
     *
     * <p><strong>UserContext 清理（坑 4 的异步变体）</strong>：SSE 是异步长连接，
     * {@code JwtAuthInterceptor.afterCompletion} 会延迟到连接关闭才执行
     * （Spring 异步语义），注册完成后立即 {@link UserContext#clear()}，
     * 防 ThreadLocal 在工作线程归还 Tomcat 池后长期滞留造成身份串用。</p>
     *
     * @return 已注册的 SseEmitter（Spring 负责异步写出）
     */
    @Operation(summary = "SSE 通知流（?access_token= 短时 token 鉴权）")
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @RequiresPermission("notify:view")
    public SseEmitter stream() throws Exception {
        SseEmitter emitter = new SseEmitter(0L); // 0L = 不超时；死连接由 30s 心跳 IOException 回收
        // 先取账号 id（首帧数据用），再注册（register 内部同样取登录态，同源）
        Long accountId = UserContext.getRequired().getUserId();
        SsePushService.Connection conn = ssePushService.register(emitter);
        // 坑 4 异步变体：注册完成即清理 ThreadLocal（afterCompletion 延迟到连接关闭）
        UserContext.clear();
        try {
            String firstFrame = objectMapper.writeValueAsString(
                    Map.of("accountId", accountId));
            emitter.send(SseEmitter.event()
                    .name("connected")
                    .reconnectTime(RECONNECT_HINT_MS)
                    .data(firstFrame));
        } catch (IOException e) {
            // 首帧即失败：客户端秒断，摘除连接（不影响返回，异常路径留痕）
            ssePushService.remove(accountId, conn);
        }
        return emitter;
    }
}
