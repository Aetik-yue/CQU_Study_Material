package com.cqu.webgrade.event;

import com.cqu.webgrade.config.AppContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * 站内通知监听者（观察者之一）：
 * 成绩发布 → 通知全班学生；任务完成 → 通知发起人；预警 → WARN 通知学生。
 * <p>
 * 与 AuditListener 并列订阅同一事件总线——"一次发布、多监听者各自响应"
 * 是事件驱动架构（观察者模式）的体系化展示。
 */
public class NotificationListener implements AppEventListener<Object> {

    private static final Logger log = LoggerFactory.getLogger(NotificationListener.class);

    @Override
    public Class<Object> eventType() {
        return Object.class; // 订阅全部事件，在 onEvent 内按类型分派
    }

    @Override
    public void onEvent(Object event) {
        try {
            if (event instanceof ScorePublishEvent e) {
                onScorePublish(e);
            } else if (event instanceof TaskFinishEvent e) {
                onTaskFinish(e);
            } else if (event instanceof WarningRaisedEvent e) {
                onWarning(e);
            }
        } catch (Exception ex) {
            log.error("通知生成失败: {}", event, ex);
        }
    }

    /** 成绩发布 → 给该班全部学生发 INFO 通知 */
    private void onScorePublish(ScorePublishEvent e) {
        var dao = AppContext.get().notificationDao();
        List<Object[]> rows = new ArrayList<>();
        for (Long userId : e.studentUserIds()) {
            rows.add(new Object[]{userId, "成绩已发布",
                    "《" + e.courseName() + "》" + e.className() + " 的成绩已发布，请前往【我的成绩】查看。",
                    "INFO", "SCORE_PUBLISH", e.classId()});
        }
        if (!rows.isEmpty()) {
            dao.batchInsert(rows);
            log.info("成绩发布通知已落库: class={} 通知 {} 人", e.classId(), rows.size());
        }
    }

    /** 任务完成 → 通知发起人 */
    private void onTaskFinish(TaskFinishEvent e) {
        if (e.creatorUserId() == null) {
            return;
        }
        AppContext.get().notificationDao().insert(e.creatorUserId(),
                e.success() ? "导入任务完成" : "导入任务失败",
                "任务【" + e.taskName() + "】已结束：" + e.summary(),
                e.success() ? "SUCCESS" : "WARN", "TASK_FINISH", e.taskId());
    }

    /** 预警 → 给学生发 WARN 通知（7 天防重发） */
    private void onWarning(WarningRaisedEvent e) {
        var dao = AppContext.get().notificationDao();
        for (var s : e.students()) {
            if (s.userId() == null || dao.existsRecent(s.userId(), "WARNING", e.classId())) {
                continue;
            }
            dao.insert(s.userId(), "成绩预警提醒",
                    "您在《" + e.courseName() + "》" + e.className() + " 的综合成绩为 " + s.total()
                            + "（不及格），请及时联系任课教师并加强学习。",
                    "WARN", "WARNING", e.classId());
        }
    }
}
