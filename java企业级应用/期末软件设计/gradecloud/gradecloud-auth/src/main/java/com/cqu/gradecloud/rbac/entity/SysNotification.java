package com.cqu.gradecloud.rbac.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 站内通知实体（对应表 sys_notification）。
 *
 * <p>成绩发布/导入完成/预警生成等事件触发落库，并通过 SSE 实时推送；
 * 联合索引 (user_id, is_read) 支撑未读数红点查询。
 * type：SCORE 成绩 / TASK 任务 / WARN 预警 / SYSTEM 系统；
 * is_read：0 未读 1 已读，read_at 记录置 1 时的状态流转时间（未读为 NULL）。</p>
 *
 * <p>分包口径：本表表名以 sys_ 前缀开头，属平台/系统域，实体与 Mapper
 * 留在 rbac 包；biz_* 前缀的业务域实体与 Mapper 归 biz 包
 * （如学业预警 biz_warning 在 biz/entity、biz/mapper）。</p>
 *
 * @author 20240395严浩睿
 */
@TableName("sys_notification")
public class SysNotification {

    /** 主键，数据库自增 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 接收用户 id，逻辑外键 sys_user.id */
    private String eventNo;
    private Long userId;

    /** 通知标题 */
    private String title;

    /** 通知内容 */
    private String content;

    /** 类型：SCORE 成绩 / TASK 任务 / WARN 预警 / SYSTEM 系统 */
    private String type;

    /** 是否已读：0 未读 1 已读 */
    private Integer isRead;

    /** 已读时间（is_read 置 1 时的状态流转时间，未读为 NULL） */
    private LocalDateTime readAt;

    /** 创建时间（插入时自动填充） */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    /**
     * 获取主键。
     *
     * @return 主键 id
     */
    public Long getId() {
        return id;
    }

    /**
     * 设置主键。
     *
     * @param id 主键 id
     */
    public void setId(Long id) {
        this.id = id;
    }

    /**
     * 获取接收用户 id。
     *
     * @return 接收用户 id
     */
    public String getEventNo() { return eventNo; }
    public void setEventNo(String eventNo) { this.eventNo = eventNo; }

    public Long getUserId() {
        return userId;
    }

    /**
     * 设置接收用户 id。
     *
     * @param userId 接收用户 id
     */
    public void setUserId(Long userId) {
        this.userId = userId;
    }

    /**
     * 获取通知标题。
     *
     * @return 通知标题
     */
    public String getTitle() {
        return title;
    }

    /**
     * 设置通知标题。
     *
     * @param title 通知标题
     */
    public void setTitle(String title) {
        this.title = title;
    }

    /**
     * 获取通知内容。
     *
     * @return 通知内容
     */
    public String getContent() {
        return content;
    }

    /**
     * 设置通知内容。
     *
     * @param content 通知内容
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
     * @param type SCORE / TASK / WARN / SYSTEM
     */
    public void setType(String type) {
        this.type = type;
    }

    /**
     * 获取已读标记。
     *
     * @return 0 未读 1 已读
     */
    public Integer getIsRead() {
        return isRead;
    }

    /**
     * 设置已读标记。
     *
     * @param isRead 0 未读 1 已读
     */
    public void setIsRead(Integer isRead) {
        this.isRead = isRead;
    }

    /**
     * 获取已读时间。
     *
     * @return 已读时间，未读为 null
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
