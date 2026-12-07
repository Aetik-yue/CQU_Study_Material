package com.cqu.webgrade.event;

/**
 * 异步任务完成事件：CSV 导入等任务终态时发布，触发通知发起人。
 */
public record TaskFinishEvent(long taskId, String taskName, boolean success,
                              String creatorUsername, Long creatorUserId, String summary) {}
