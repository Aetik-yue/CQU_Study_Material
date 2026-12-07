package com.cqu.gradecloud.notify;

import java.time.LocalDateTime;

/**
 * 站内通知视图对象（GET /api/notifications 分页列表元素，M7.2 契约字段）。
 *
 * <p>契约：{@code {id, title, content, type, isRead, readAt, createdAt}}——
 * id 是 sys_notification 主键（Long 全局序列化为字符串，防 JS 精度丢失）；
 * type：SCORE 成绩 / TASK 任务 / WARN 预警 / SYSTEM 系统；isRead 用 Boolean
 * （0/1 的语义化映射，前端模板判断更直观）；readAt 未读为 null。</p>
 *
 * <p>列表查询本人强制（Service 内 user_id = UserContext 当前账号），
 * 不信任任何请求参数中的用户标识。</p>
 *
 * @author 20240395严浩睿
 */
public class NotificationVO {

    /** 通知主键（Long 全局序列化为字符串） */
    private Long id;

    /** 通知标题 */
    private String title;

    /** 通知内容 */
    private String content;

    /** 类型：SCORE / TASK / WARN / SYSTEM */
    private String type;

    /** 是否已读（0 未读 1 已读的布尔语义映射） */
    private Boolean isRead;

    /** 已读时间（未读为 null） */
    private LocalDateTime readAt;

    /** 创建时间 */
    private LocalDateTime createdAt;

    /**
     * 获取通知主键。
     *
     * @return 主键 id
     */
    public Long getId() {
        return id;
    }

    /**
     * 设置通知主键。
     *
     * @param id 主键 id
     */
    public void setId(Long id) {
        this.id = id;
    }

    /**
     * 获取通知标题。
     *
     * @return 标题
     */
    public String getTitle() {
        return title;
    }

    /**
     * 设置通知标题。
     *
     * @param title 标题
     */
    public void setTitle(String title) {
        this.title = title;
    }

    /**
     * 获取通知内容。
     *
     * @return 内容
     */
    public String getContent() {
        return content;
    }

    /**
     * 设置通知内容。
     *
     * @param content 内容
     */
    public void setContent(String content) {
        this.content = content;
    }

    /**
     * 获取通知类型。
     *
     * @return SCORE / TASK / WARN / SYSTEM
     */
    public String getType() {
        return type;
    }

    /**
     * 设置通知类型。
     *
     * @param type 通知类型
     */
    public void setType(String type) {
        this.type = type;
    }

    /**
     * 获取已读标记。
     *
     * @return true 已读；false 未读
     */
    public Boolean getIsRead() {
        return isRead;
    }

    /**
     * 设置已读标记。
     *
     * @param isRead 已读标记
     */
    public void setIsRead(Boolean isRead) {
        this.isRead = isRead;
    }

    /**
     * 获取已读时间。
     *
     * @return 已读时间；未读为 null
     */
    public LocalDateTime getReadAt() {
        return readAt;
    }

    /**
     * 设置已读时间。
     *
     * @param readAt 已读时间
     */
    public void setReadAt(LocalDateTime readAt) {
        this.readAt = readAt;
    }

    /**
     * 获取创建时间。
     *
     * @return 创建时间
     */
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    /**
     * 设置创建时间。
     *
     * @param createdAt 创建时间
     */
    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
