package com.cqu.webgrade.event;

import com.cqu.webgrade.ws.WsSessionManager;

/**
 * WebSocket 推送监听者：通知事件发生时向在线用户实时推 JSON。
 * <p>
 * 双通道设计：站内通知落库保证可靠（离线可补看），
 * WebSocket 保证即时（在线秒达），前端 30s 轮询兜底。
 */
public class NotifyPushListener implements AppEventListener<Object> {

    @Override
    public Class<Object> eventType() {
        return Object.class;
    }

    @Override
    public void onEvent(Object event) {
        try {
            if (event instanceof ScorePublishEvent e) {
                String json = "{\"type\":\"notification\",\"title\":\"成绩已发布\",\"msg\":\"《"
                        + esc(e.courseName()) + "》" + esc(e.className()) + " 的成绩已发布\"}";
                for (Long userId : e.studentUserIds()) {
                    WsSessionManager.get().sendTo(userId, json);
                }
            } else if (event instanceof TaskFinishEvent e && e.creatorUserId() != null) {
                WsSessionManager.get().sendTo(e.creatorUserId(),
                        "{\"type\":\"notification\",\"title\":\"" + (e.success() ? "任务完成" : "任务失败")
                                + "\",\"msg\":\"" + esc(e.summary()) + "\"}");
            } else if (event instanceof WarningRaisedEvent e) {
                String json = "{\"type\":\"notification\",\"title\":\"成绩预警\",\"msg\":\"《"
                        + esc(e.courseName()) + "》" + esc(e.className())
                        + " 存在不及格成绩，请注意查收通知\"}";
                for (var s : e.students()) {
                    if (s.userId() != null) {
                        WsSessionManager.get().sendTo(s.userId(), json);
                    }
                }
            }
        } catch (Exception ignore) {
            // 推送失败不影响主流程（轮询兜底）
        }
    }

    private static String esc(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
