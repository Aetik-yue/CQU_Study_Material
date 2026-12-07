package com.cqu.webgrade.event;

import java.util.List;

/**
 * 成绩发布事件：教师发布某班成绩后发布。
 * 触发：①给学生发站内通知 ②WebSocket 实时推送 ③重算成绩预警。
 */
public record ScorePublishEvent(long classId, String className, String courseName,
                                String publisher, List<Long> studentUserIds) {}
