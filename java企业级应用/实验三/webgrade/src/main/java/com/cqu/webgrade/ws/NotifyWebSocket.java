package com.cqu.webgrade.ws;

import com.cqu.webgrade.config.AppConstants;
import com.cqu.webgrade.domain.dto.LoginUser;
import jakarta.websocket.OnClose;
import jakarta.websocket.OnError;
import jakarta.websocket.OnMessage;
import jakarta.websocket.OnOpen;
import jakarta.websocket.server.PathParam;
import jakarta.websocket.server.ServerEndpoint;
import jakarta.websocket.Session;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 通知推送 WebSocket 端点（原生 Jakarta WebSocket，Tomcat 内置实现）。
 * <p>
 * 路径 /ws/notify/{userId}；连接后第一条消息必须携带登录票据
 * （前端发送 csrf token），服务端校验 session 登录态——@ServerEndpoint
 * 无 Filter 链，登录态必须自校验。校验失败立即关闭连接。
 */
@ServerEndpoint("/ws/notify/{userId}")
public class NotifyWebSocket {

    /** 端点实例与 HTTP session 票据的映射（每连接一个端点实例） */
    private static final Map<Session, Long> AUTHED = new ConcurrentHashMap<>();

    private final WsSessionManager manager = WsSessionManager.get();

    @OnOpen
    public void onOpen(Session session, @PathParam("userId") long userId) {
        // 延迟鉴权：等第一条消息带票据
        AUTHED.put(session, userId);
        session.getUserProperties().put("userId", userId);
    }

    @OnMessage
    public void onMessage(Session session, String message) {
        Long userId = (Long) session.getUserProperties().get("userId");
        if (userId == null) {
            return;
        }
        // 第一条消息 = 票据（csrf token + username），校验登录态
        if (session.getUserProperties().get("authed") == null) {
            String httpSessionId = message; // 前端发 HTTP session id 作为票据
            // 从 HTTP 会话表校验（OnlineSessionListener 维护）——简化：校验该会话存在
            if (com.cqu.webgrade.listener.OnlineSessionListener.httpSessionExists(httpSessionId)) {
                session.getUserProperties().put("authed", Boolean.TRUE);
                manager.register(userId, session);
                try {
                    session.getBasicRemote().sendText("{\"type\":\"welcome\"}");
                } catch (Exception ignore) {
                    // 首帧失败无碍
                }
                return;
            }
            try {
                session.close();
            } catch (Exception ignore) {
                // 关闭失败无碍
            }
            AUTHED.remove(session);
        }
    }

    @OnClose
    public void onClose(Session session) {
        Long userId = (Long) session.getUserProperties().get("userId");
        if (userId != null) {
            manager.remove(userId, session);
        }
        AUTHED.remove(session);
    }

    @OnError
    public void onError(Session session, Throwable t) {
        onClose(session);
    }
}
