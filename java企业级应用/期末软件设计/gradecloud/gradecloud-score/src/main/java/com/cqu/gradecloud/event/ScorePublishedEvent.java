package com.cqu.gradecloud.event;

import java.util.List;

/**
 * 成绩发布事件（Spring Event 载荷，M5.2）。
 *
 * <p><strong>独立事件类，禁止复用 RemoteAuditPublisher</strong>（implement.md M5.2 /
 * 坑 27 语义区分）：审计事件允许静默失败（旁路），而发布通知是业务承诺——
 * 失败必须 log.error 暴露问题，二者失败语义不同，事件载荷与监听器均独立。</p>
 *
 * <p>由 ScoreService.publish 在发布落库后于<strong>发布事务内</strong>发布；
 * 监听器 {@link ScorePublishedListener} 以
 * {@code @TransactionalEventListener(phase = AFTER_COMMIT)} +
 * {@code @Async("notifyExecutor")} 在事务<strong>提交后</strong>逐生写
 * sys_notification（type=SCORE）——回滚则事件丢弃、通知不写（M5.2 评审整改
 * 时序口径），后续 M7 在监听器内追加 SSE 实时推送（接入点见监听器 Javadoc）。</p>
 *
 * <p>不可变载荷（全 final + 构造注入）：监听器在异步线程消费，
 * 不再回读 biz_score——studentIds 在发布线程一次性收集齐全，天然规避
 * "事务未提交异步读库"竞态。</p>
 *
 * @author 20240395严浩睿
 */
public class ScorePublishedEvent {

    /** 发布的教学班 id */
    private final Long classId;

    /** 该班全部成绩行覆盖的学生档案 id 列表（发布线程快照） */
    private final List<Long> studentIds;

    /** 课程名（通知 content 组装用，冗余进事件防监听器二次查库） */
    private final String courseName;

    /** 班级名（通知 content 组装用） */
    private final String className;

    /** 发布人登录名（UserContext 快照） */
    private final String publisher;

    /**
     * 构造不可变事件。
     *
     * @param classId     教学班 id
     * @param studentIds  学生档案 id 列表
     * @param courseName  课程名
     * @param className   班级名
     * @param publisher   发布人登录名
     */
    public ScorePublishedEvent(Long classId, List<Long> studentIds,
                               String courseName, String className, String publisher) {
        this.classId = classId;
        this.studentIds = studentIds == null ? List.of() : List.copyOf(studentIds);
        this.courseName = courseName;
        this.className = className;
        this.publisher = publisher;
    }

    /**
     * 获取教学班 id。
     *
     * @return 教学班 id
     */
    public Long getClassId() {
        return classId;
    }

    /**
     * 获取学生档案 id 列表。
     *
     * @return 学生 id 列表（不可变）
     */
    public List<Long> getStudentIds() {
        return studentIds;
    }

    /**
     * 获取课程名。
     *
     * @return 课程名
     */
    public String getCourseName() {
        return courseName;
    }

    /**
     * 获取班级名。
     *
     * @return 班级名
     */
    public String getClassName() {
        return className;
    }

    /**
     * 获取发布人登录名。
     *
     * @return 发布人登录名
     */
    public String getPublisher() {
        return publisher;
    }
}
