package com.cqu.webgrade.listener;

import com.cqu.webgrade.config.AppConstants;
import com.cqu.webgrade.domain.dto.LoginUser;
import jakarta.servlet.annotation.WebListener;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpSessionAttributeListener;
import jakarta.servlet.http.HttpSessionBindingEvent;
import jakarta.servlet.http.HttpSessionEvent;
import jakarta.servlet.http.HttpSessionListener;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 在线会话监听器（Listener 技术落点之二，特色 #23）：
 * 维护"会话 id → 登录用户"并发安全表，支撑在线人数/在线用户列表
 * 与 WebSocket 握手票据校验。
 */
@WebListener
public class OnlineSessionListener implements HttpSessionListener, HttpSessionAttributeListener {

    /** sessionId → 已登录用户（未登录会话不进入） */
    private static final Map<String, LoginUser> LOGINED = new ConcurrentHashMap<>();
    /** 全部活跃会话（含未登录，供 WebSocket 票据校验） */
    private static final Map<String, Boolean> ALL = new ConcurrentHashMap<>();

    @Override
    public void sessionCreated(HttpSessionEvent se) {
        ALL.put(se.getSession().getId(), Boolean.TRUE);
    }

    @Override
    public void sessionDestroyed(HttpSessionEvent se) {
        ALL.remove(se.getSession().getId());
        LOGINED.remove(se.getSession().getId());
    }

    @Override
    public void attributeAdded(HttpSessionBindingEvent event) {
        if (AppConstants.SESSION_USER.equals(event.getName())
                && event.getValue() instanceof LoginUser lu) {
            LOGINED.put(event.getSession().getId(), lu);
        }
    }

    @Override
    public void attributeRemoved(HttpSessionBindingEvent event) {
        if (AppConstants.SESSION_USER.equals(event.getName())) {
            LOGINED.remove(event.getSession().getId());
        }
    }

    @Override
    public void attributeReplaced(HttpSessionBindingEvent event) {
        attributeAdded(event);
    }

    /** WebSocket 票据校验：HTTP 会话是否存活 */
    public static boolean httpSessionExists(String sessionId) {
        return sessionId != null && ALL.containsKey(sessionId);
    }

    /** 在线（已登录）人数 */
    public static int onlineCount() {
        return LOGINED.size();
    }

    /** 在线用户快照（管理页列表） */
    public static List<Map.Entry<String, LoginUser>> onlineUsers() {
        return List.copyOf(LOGINED.entrySet());
    }
}
