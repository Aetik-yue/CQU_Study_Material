package com.cqu.gradecloud.api.dto;

/**
 * 跨服务站内通知与 SSE 推送 DTO（score -> auth，支持 eventNo 幂等去重）。
 *
 * @author 20240395严浩睿
 */
public class NotificationPushReq {
    private String eventNo;
    private Long userId;
    private String title;
    private String content;
    private String type;

    public String getEventNo() { return eventNo; }
    public void setEventNo(String eventNo) { this.eventNo = eventNo; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
}
