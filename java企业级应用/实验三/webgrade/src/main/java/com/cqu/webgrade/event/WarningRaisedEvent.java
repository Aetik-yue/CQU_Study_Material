package com.cqu.webgrade.event;

/**
 * 成绩预警事件：发布成绩后重算出不及格学生时发布，触发 WARN 通知。
 */
public record WarningRaisedEvent(long classId, String className, String courseName,
                                 java.util.List<WarningStudent> students) {

    /** 预警学生（业务用户 id + 姓名 + 总分） */
    public record WarningStudent(Long userId, String name, java.math.BigDecimal total) {}
}
