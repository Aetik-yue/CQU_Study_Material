package com.cqu.rbac.common.enums;

/**
 * 业务任务状态（异步长时任务）。
 */
public enum BizTaskStatus {

    PENDING("排队中"),
    RUNNING("执行中"),
    SUCCESS("成功"),
    FAILED("失败"),
    CANCELLED("已取消");

    private final String description;

    BizTaskStatus(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }

    /** 是否已进入终态（终态不可再取消/更新进度） */
    public boolean isTerminal() {
        return this == SUCCESS || this == FAILED || this == CANCELLED;
    }

    /** 宽松解析：未知值回退 PENDING，避免历史/文件数据导致启动失败 */
    public static BizTaskStatus of(String name) {
        if (name != null) {
            for (BizTaskStatus status : values()) {
                if (status.name().equalsIgnoreCase(name.trim())) {
                    return status;
                }
            }
        }
        return PENDING;
    }
}
