package com.cqu.gradeboot.rbac.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/**
 * 登录令牌实体（对应表 sys_login_token）。
 *
 * <p>refresh token 持久化：只存 SHA-256 哈希（CHAR(64) 定长，唯一索引），
 * 绝不存 token 原文；轮换时旧行 revoked 置 1 并换新（旧 token 重放检测依据）；
 * 登出时吊销全部有效令牌。revoked：0 有效 1 已吊销；该表只有创建时间。</p>
 *
 * <p>分包口径：本表表名以 sys_ 前缀开头，属平台/系统域，实体与 Mapper
 * 留在 rbac 包；biz_* 前缀的业务域实体与 Mapper 归 biz 包
 * （如学业预警 biz_warning 在 biz/entity、biz/mapper）。</p>
 *
 * @author 20240395严浩睿
 */
@TableName("sys_login_token")
public class SysLoginToken {

    /** 主键，数据库自增 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 用户 id，逻辑外键 sys_user.id */
    private Long userId;

    /** refresh token 的 SHA-256 十六进制哈希（64 位定长），唯一 */
    private String tokenHash;

    /** 过期时间 */
    private LocalDateTime expiresAt;

    /** 是否吊销：0 有效 1 已吊销 */
    private Integer revoked;

    /** 签发时间（插入时自动填充） */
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
     * 获取用户 id。
     *
     * @return 用户 id
     */
    public Long getUserId() {
        return userId;
    }

    /**
     * 设置用户 id。
     *
     * @param userId 用户 id
     */
    public void setUserId(Long userId) {
        this.userId = userId;
    }

    /**
     * 获取令牌哈希。
     *
     * @return SHA-256 十六进制哈希
     */
    public String getTokenHash() {
        return tokenHash;
    }

    /**
     * 设置令牌哈希。
     *
     * @param tokenHash SHA-256 十六进制哈希
     */
    public void setTokenHash(String tokenHash) {
        this.tokenHash = tokenHash;
    }

    /**
     * 获取过期时间。
     *
     * @return 过期时间
     */
    public LocalDateTime getExpiresAt() {
        return expiresAt;
    }

    /**
     * 设置过期时间。
     *
     * @param expiresAt 过期时间
     */
    public void setExpiresAt(LocalDateTime expiresAt) {
        this.expiresAt = expiresAt;
    }

    /**
     * 获取吊销标记。
     *
     * @return 0 有效 1 已吊销
     */
    public Integer getRevoked() {
        return revoked;
    }

    /**
     * 设置吊销标记。
     *
     * @param revoked 0 有效 1 已吊销
     */
    public void setRevoked(Integer revoked) {
        this.revoked = revoked;
    }

    /**
     * 获取签发时间。
     *
     * @return 签发时间
     */
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    /**
     * 设置签发时间。
     *
     * @param createdAt 签发时间
     */
    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
