package com.cqu.webgrade.event;

import com.cqu.webgrade.config.AppContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * 成绩预警监听者：发布成绩后重算该班不及格名单 → 发 WarningRaisedEvent。
 * <p>
 * 事件链：ScorePublishEvent → [NotificationListener / NotifyPushListener /
 * WarningListener] → WarningRaisedEvent → NotificationListener 发 WARN 通知。
 * 预警本身不落表（实时计算型指标），状态由数据推导。
 */
public class WarningListener implements AppEventListener<ScorePublishEvent> {

    private static final Logger log = LoggerFactory.getLogger(WarningListener.class);

    @Override
    public Class<ScorePublishEvent> eventType() {
        return ScorePublishEvent.class;
    }

    @Override
    public void onEvent(ScorePublishEvent event) {
        try {
            var ctx = AppContext.get();
            var warnings = ctx.scoreDao().listWarnings(null).stream()
                    .filter(s -> s.getClassId() == event.classId())
                    .toList();
            if (warnings.isEmpty()) {
                return;
            }
            List<WarningRaisedEvent.WarningStudent> students = new ArrayList<>();
            var studentDao = ctx.studentDao();
            for (var s : warnings) {
                var stu = studentDao.findById(s.getStudentId());
                students.add(new WarningRaisedEvent.WarningStudent(
                        stu == null ? null : stu.getUserId(), s.getStudentName(), s.getTotal()));
            }
            ctx.eventBus().post(new WarningRaisedEvent(event.classId(), event.className(),
                    event.courseName(), students));
            log.info("预警重算完成: class={} 预警 {} 人", event.classId(), students.size());
        } catch (Exception e) {
            log.error("预警计算失败: {}", event, e);
        }
    }
}
