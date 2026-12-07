package com.cqu.gradecloud.notify;

import com.cqu.gradecloud.security.LoginUser;
import com.cqu.gradecloud.security.UserContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * SSE 实时推送服务（通知中心数据面，M7.2）。
 *
 * <p>职责（implement.md M7.2 + 附录A 坑 11）：</p>
 * <ul>
 *   <li><strong>注册表</strong>：{@code accountId -> CopyOnWriteArraySet<Connection>}——
 *       key 是<strong>登录账号 id</strong>（sys_user.id，与 sys_notification.user_id
 *       同源，不是学生档案 id），value 是连接集合：同一账号多标签页/多浏览器
 *       打开通知流时各持一个连接，广播推送全员送达（CopyOnWrite 支撑并发注册/移除
 *       与无锁遍历）；</li>
 *   <li><strong>推送</strong>：{@link #push(Long, String, String, String)} 序列化
 *       {@code {"title":..,"content":..,"type":..}} JSON，以事件名 {@code "notify"} 发送
 *       （前端 EventSource.addEventListener('notify') 或 onmessage 兜底）——
 *       发送前<strong>完成标志检查</strong> + {@code IOException} 即从注册表移除
 *       （坑 11：连接已断开时 send 抛 IOException，必须清理否则注册表泄漏）；</li>
 *   <li><strong>心跳</strong>：{@link #heartbeat()} 每 30 秒向全部连接发
 *       <strong>注释行</strong> {@code ": ping"}（SSE 注释以冒号开头，浏览器
 *       EventSource 静默忽略、不触发业务事件），防代理/负载均衡器因空闲超时掐断
 *       长连接（坑 11）；IOException 同样即时清理；</li>
 *   <li><strong>生命周期</strong>：注册时给 emitter 挂 onCompletion/onError/onTimeout
 *       三回调统一置完成标志并走 {@link #remove}——客户端主动断开、容器异常、超时
 *       三条路径都保证注册表不残留（回调是 IOException 清理之外的第二道防线）；</li>
 *   <li><strong>登出/吊销驱逐</strong>：{@link #removeByUser(Long)} 关闭该账号
 *       <strong>全部</strong>连接并清理注册表——refresh 吊销只终结续期能力，无状态
 *       的 SSE 长连接不显式驱逐就会"登出后仍收到推送"（坑 16 的服务端半边），
 *       由 AuthController.logout / ProfileService 改密两个会话终结点调用。</li>
 * </ul>
 *
 * <p><strong>为什么用 {@link Connection} 包装而不是裸 SseEmitter</strong>：
 * 坑 11 要求"发送前 {@code isComplete()} 检查"，但 Spring 6 的
 * {@link SseEmitter} <strong>不暴露</strong> {@code isComplete()} 公开方法
 * （编译期不存在，M7 实测）。本类用 {@code volatile boolean done} 自维护完成标志：
 * 三个终态回调（onCompletion/onError/onTimeout）置位，发送前检查——
 * 语义等价于"连接已终结则不再发送"，且顺带覆盖"回调尚未执行但连接已断"的
 * 竞态窗口（此时 send 抛 IOException/IllegalStateException，同样走清理路径）。</p>
 *
 * <p><strong>emitter 超时口径（契约二选一，此处选定 0L）</strong>：构造
 * {@link SseEmitter} 传 {@code 0L} = <strong>永不超时</strong>。理由：通知流是
 * 长连接（用户整个登录会话期间在线），30 分钟超时对挂机用户会频繁触发
 * onTimeout-重连（前端需处理重连风暴）；死连接的发现与回收交给 30 秒心跳——
 * 心跳 send 对已断连接必抛 IOException，最多 30 秒即从注册表摘除。即：
 * <strong>"0L 不超时 + 30s 心跳探测回收"</strong>共同构成连接生命周期管理。</p>
 *
 * <p><strong>为什么 {@code @EnableScheduling} 落在本类</strong>：心跳
 * {@code @Scheduled} 需要调度基础设施，本类是唯一使用者，就近开启
 * （Spring 全局单例语义，不影响其他组件）。</p>
 *
 * <p><strong>线程安全</strong>：注册表 {@link ConcurrentHashMap} + 值
 * {@link CopyOnWriteArraySet}；心跳线程与业务推送线程（notify-/warn- 池）
 * 并发 send 同一 emitter——SseEmitter.send 内部同步，且 complete 后 send 抛
 * IllegalStateException/IOException 均被清理路径覆盖。</p>
 *
 * @author 20240395严浩睿
 */
@Component
@EnableScheduling
public class SsePushService {

    /** 日志记录器 */
    private static final Logger log = LoggerFactory.getLogger(SsePushService.class);

    /** SSE 事件名（契约钉死：事件 "notify"，payload {title, content}） */
    private static final String EVENT_NOTIFY = "notify";

    /** 心跳间隔毫秒（30s，implement.md M7.2 / 坑 11） */
    private static final long HEARTBEAT_MS = 30_000L;

    /** Jackson 序列化器（payload JSON 组装，复用容器单例口径） */
    private final ObjectMapper objectMapper;

    /**
     * 连接注册表：账号 id -> 该账号全部在线连接（多标签页多连接）。
     *
     * <p>CHM：注册/注销并发安全；CopyOnWriteArraySet：心跳/推送的无锁遍历 +
     * 注册/注销不抛 ConcurrentModificationException。</p>
     */
    private final Map<Long, CopyOnWriteArraySet<Connection>> registry = new ConcurrentHashMap<>();

    /**
     * 构造注入。
     *
     * @param objectMapper Jackson 序列化器（容器单例）
     */
    public SsePushService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 注册一个 SSE 连接并按当前登录账号入注册表（由 NotificationController.stream 调用）。
     *
     * <p>身份来源：{@link UserContext#getRequired()}（JwtAuthInterceptor 已注入，
     * SSE 端点的 {@code ?access_token=} 口子在 M2 已特判）。注册后挂三回调
     * （onCompletion/onError/onTimeout 均置完成标志并移除本连接）。</p>
     *
     * @param emitter 已创建的 SseEmitter（超时口径见类 Javadoc：0L 不超时）
     * @return 连接包装（含完成标志；调用方可持之做首帧失败清理）
     */
    public Connection register(SseEmitter emitter) {
        LoginUser user = UserContext.getRequired();
        Long accountId = user.getUserId();
        Connection conn = new Connection(emitter);
        CopyOnWriteArraySet<Connection> set = registry.computeIfAbsent(
                accountId, k -> new CopyOnWriteArraySet<>());
        set.add(conn);
        emitter.onCompletion(() -> remove(accountId, conn));
        emitter.onError(e -> remove(accountId, conn));
        emitter.onTimeout(() -> remove(accountId, conn));
        log.info("[sse] stream registered: accountId={} connections={}", accountId, set.size());
        return conn;
    }

    /**
     * 驱逐某账号全部 SSE 连接（登出/改密吊销会话时调用，M7 评审整改）。
     *
     * <p>语义：关闭该账号在注册表中的<strong>全部</strong> emitter（多标签页/
     * 多浏览器连接一并关闭）并摘除 key。关闭动作让客户端 EventSource 触发
     * onerror/onclose，前端走既有重连逻辑——重连时重新 {@code GET /api/auth/sse-token}
     * 取短 token，已登出账号取不到 token（401），自然停止重连，形成闭环。</p>
     *
     * <p>与 {@link #remove(Long, Connection)} 的分工：remove 是单连接粒度
     * （断开/异常/超时/发送失败），本方法是账号粒度（会话终结），内部复用
     * remove 的单连接清理逻辑，幂等（账号不在线时静默返回）。</p>
     *
     * @param accountId 登录账号 id（sys_user.id）
     */
    public void removeByUser(Long accountId) {
        if (accountId == null) {
            return;
        }
        CopyOnWriteArraySet<Connection> set = registry.get(accountId);
        if (set == null || set.isEmpty()) {
            return; // 账号不在线：无连接可驱逐
        }
        int count = set.size();
        // 先快照再遍历：remove 内部会改集（CopyOnWrite 安全，但快照语义更直白）
        for (Connection conn : set) {
            remove(accountId, conn);
            try {
                // 主动关闭 emitter：客户端立即收到连接结束，不等心跳探测
                conn.emitter.complete();
            } catch (RuntimeException e) {
                // 连接已终结时 complete 抛 IllegalStateException：清理路径已覆盖，忽略
                log.debug("[sse] complete on finished emitter ignored: accountId={}", accountId);
            }
        }
        log.info("[sse] connections evicted by user: accountId={} closed={}", accountId, count);
    }

    /**
     * 从注册表移除连接（断开/异常/超时/发送失败统一出口，幂等）。
     *
     * @param accountId 账号 id
     * @param conn      待移除的连接
     */
    public void remove(Long accountId, Connection conn) {
        if (conn != null) {
            conn.done = true; // 终态置位：并发 send 路径据此跳过
        }
        CopyOnWriteArraySet<Connection> set = registry.get(accountId);
        if (set == null) {
            return;
        }
        set.remove(conn);
        if (set.isEmpty()) {
            // 无剩余连接时摘除 key，防 Map 无限增长（CAS 语义 remove(k,v)）
            registry.remove(accountId, set);
        }
        log.info("[sse] stream removed: accountId={} remaining={}",
                accountId, set.size());
    }

    /**
     * 向单账号全部在线连接推送通知（事件 "notify"，payload {title, content, type}）。
     *
     * <p>失败语义：单连接 send 失败（完成标志已置 / IOException 连接已断 /
     * IllegalStateException 已终结）<strong>只清理该连接、继续推送其余连接</strong>，
     * 不向外抛异常——推送失败不阻断调用方（监听器的通知落库才是业务承诺，
     * SSE 是尽力而为的实时增强：断线用户下次进通知中心仍能看到已落库通知）。</p>
     *
     * <p><strong>type 字段（M7 评审整改）</strong>：payload 契约钉死
     * {@code {title, content, type}}（前端 store 的 NOTIFY_TYPE_MAP 按 type
     * 映射 toast 语义色，SCORE/TASK/WARN/SYSTEM）——旧版只发 title/content，
     * 前端只能拿 info 兜底色，类型语义丢失。三个调用方分别传
     * SCORE / TASK / WARN（各监听器/评估器的通知类型常量，与 sys_notification.type
     * 同字典）。</p>
     *
     * @param accountId 接收者登录账号 id（sys_user.id）
     * @param title     通知标题
     * @param content   通知内容
     * @param type      通知类型（SCORE/TASK/WARN/SYSTEM，与落库 type 同字典）
     */
    public void push(Long accountId, String title, String content, String type) {
        if (accountId == null) {
            return;
        }
        CopyOnWriteArraySet<Connection> set = registry.get(accountId);
        if (set == null || set.isEmpty()) {
            return; // 账号不在线：无连接可推（通知已落库，前端刷新可见）
        }
        String payload;
        try {
            // Jackson 序列化防特殊字符转义问题（content 含引号/换行时手拼 JSON 会坏）
            payload = objectMapper.writeValueAsString(new NotifyPayload(title, content, type));
        } catch (Exception e) {
            log.error("[sse] payload serialize failed: accountId={}", accountId, e);
            return;
        }
        for (Connection conn : set) {
            if (conn.done) {
                remove(accountId, conn); // 已终结连接：顺手清理（坑 11 发送前完成检查）
                continue;
            }
            try {
                conn.emitter.send(SseEmitter.event().name(EVENT_NOTIFY).data(payload));
                log.info("[sse] notify pushed: accountId={} title={} type={}", accountId, title, type);
            } catch (IOException | IllegalStateException e) {
                // 连接已断开/已终结：清理并继续其余连接（坑 11：IOException 即移除）
                log.info("[sse] send failed, dropping connection: accountId={} reason={}",
                        accountId, e.getMessage());
                remove(accountId, conn);
            }
        }
    }

    /**
     * 批量推送（成绩发布逐生通知 / 预警通知等一对多场景）。
     *
     * @param accountIds 接收者账号 id 集合（null/空直接返回；内部逐个单推）
     * @param title      通知标题
     * @param content    通知内容
     * @param type       通知类型（SCORE/TASK/WARN/SYSTEM，与落库 type 同字典）
     */
    public void pushToAccounts(Iterable<Long> accountIds, String title, String content, String type) {
        if (accountIds == null) {
            return;
        }
        for (Long accountId : accountIds) {
            push(accountId, title, content, type);
        }
    }

    /**
     * 心跳：每 30 秒向全部在线连接发 SSE 注释行 {@code ": ping"}（fixedDelay，
     * 上次结束后再计时——推送慢时不会叠加发送）。
     *
     * <p>口径（坑 11）：注释行以冒号开头，浏览器 EventSource 收到后静默忽略
     * （不触发 onmessage/addEventListener），仅维持 TCP 活性防代理空闲超时断连；
     * send 抛 IOException 的连接即时清理（死连接最多滞留 30 秒）。</p>
     *
     * <p>无连接时零开销（Map 为空直接返回）；单连接失败不影响其余连接。</p>
     */
    @Scheduled(fixedDelay = HEARTBEAT_MS)
    public void heartbeat() {
        if (registry.isEmpty()) {
            return;
        }
        int alive = 0;
        for (Map.Entry<Long, CopyOnWriteArraySet<Connection>> entry : registry.entrySet()) {
            Long accountId = entry.getKey();
            for (Connection conn : entry.getValue()) {
                if (conn.done) {
                    remove(accountId, conn);
                    continue;
                }
                try {
                    conn.emitter.send(SseEmitter.event().comment("ping"));
                    alive++;
                } catch (IOException | IllegalStateException e) {
                    log.info("[sse] heartbeat send failed, dropping connection: accountId={}",
                            accountId);
                    remove(accountId, conn);
                }
            }
        }
        log.debug("[sse] heartbeat done: accounts={} aliveConnections={}",
                registry.size(), alive);
    }

    /**
     * SSE 连接包装（SseEmitter + 自维护完成标志）。
     *
     * <p>存在理由：Spring 6 的 SseEmitter 不公开 isComplete()，坑 11 的
     * "发送前完成检查"由本类的 {@code done} 标志承载——三个终态回调
     * （onCompletion/onError/onTimeout）与 {@link #remove} 统一置位，
     * 推送/心跳发送前检查。volatile 保证业务线程（notify-/warn- 池）与
     * 容器回调线程间的可见性。</p>
     */
    static final class Connection {

        /** 底层 emitter（Spring 负责异步写出） */
        final SseEmitter emitter;

        /** 完成标志：true = 已终结/已摘除，不再发送（volatile 跨线程可见） */
        volatile boolean done;

        /**
         * 构造连接（初始未完成）。
         *
         * @param emitter 底层 SseEmitter
         */
        Connection(SseEmitter emitter) {
            this.emitter = emitter;
        }
    }

    /**
     * SSE 推送载荷（契约钉死 {title, content, type}，M7.2）。
     *
     * <p>不可变 record：异步线程构造后即刻序列化，无可变状态。type 与
     * sys_notification.type 同字典（SCORE/TASK/WARN/SYSTEM），前端按 type
     * 映射 toast 语义色（M7 评审整改：旧版缺 type，前端只能 info 兜底）。</p>
     *
     * @param title   通知标题
     * @param content 通知内容
     * @param type    通知类型（SCORE/TASK/WARN/SYSTEM）
     */
    private record NotifyPayload(String title, String content, String type) {
    }
}
