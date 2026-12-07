package com.cqu.webgrade.ws;

import jakarta.websocket.Session;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;

/**
 * WebSocket 会话管理器（单例）：userId → 在线连接集合。
 * <p>
 * 推送失败自动清理死连接；发送 JSON 文本帧。
 */
public class WsSessionManager {

    private static final Logger log = LoggerFactory.getLogger(WsSessionManager.class);

    private static final WsSessionManager INSTANCE = new WsSessionManager();
    private static final Map<Long, Set<Session>> SESSIONS = new ConcurrentHashMap<>();

    private WsSessionManager() {}

    public static WsSessionManager get() {
        return INSTANCE;
    }

    public void register(long userId, Session session) {
        SESSIONS.computeIfAbsent(userId, k -> new CopyOnWriteArraySet<>()).add(session);
        log.debug("WS 注册: userId={} 总连接={}", userId, SESSIONS.size());
    }

    public void remove(long userId, Session session) {
        Set<Session> set = SESSIONS.get(userId);
        if (set != null) {
            set.remove(session);
            if (set.isEmpty()) {
                SESSIONS.remove(userId);
            }
        }
    }

    /** 向指定用户推送 JSON（全部在线连接；失败清理） */
    public void sendTo(long userId, String json) {
        Set<Session> set = SESSIONS.get(userId);
        if (set == null) {
            return;
        }
        for (Session s : set) {
            try {
                if (s.isOpen()) {
                    s.getBasicRemote().sendText(json);
                } else {
                    set.remove(s);
                }
            } catch (IOException e) {
                set.remove(s);
            }
        }
    }

    /** 当前在线用户数（监控页） */
    public int onlineUsers() {
        return SESSIONS.size();
    }

    /** 当前连接总数 */
    public int totalConnections() {
        return SESSIONS.values().stream().mapToInt(Set::size).sum();
    }
}
