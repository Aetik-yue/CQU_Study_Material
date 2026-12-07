package com.cqu.webgrade.service;

import com.cqu.webgrade.config.AppContext;
import com.cqu.webgrade.dao.ClassDao;
import com.cqu.webgrade.dao.CourseDao;
import com.cqu.webgrade.dao.ScoreDao;
import com.cqu.webgrade.dao.SelectDao;
import com.cqu.webgrade.domain.dto.LoginUser;
import com.cqu.webgrade.domain.entity.ClassRoom;
import com.cqu.webgrade.domain.entity.Course;
import com.cqu.webgrade.domain.entity.Score;
import com.cqu.webgrade.domain.entity.Student;
import com.cqu.webgrade.event.EventBus;
import com.cqu.webgrade.event.ScorePublishEvent;
import com.cqu.webgrade.exception.BizException;
import com.cqu.webgrade.strategy.ScorePolicy;
import com.cqu.webgrade.strategy.ScorePolicyFactory;
import com.cqu.webgrade.util.RandomUtil;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 成绩服务：分阶段录入、模拟生成（策略）、发布（事件驱动三监听者）。
 * <p>
 * 数据权限：教师只能操作自己任教班级的成绩；总分按课程类型选策略计算。
 */
public class ScoreService {

    private final ScoreDao scoreDao;
    private final ClassDao classDao;
    private final CourseDao courseDao;
    private final SelectDao selectDao;
    private final EventBus bus;

    public ScoreService(ScoreDao scoreDao, ClassDao classDao, CourseDao courseDao,
                        SelectDao selectDao, EventBus bus) {
        this.scoreDao = scoreDao;
        this.classDao = classDao;
        this.courseDao = courseDao;
        this.selectDao = selectDao;
        this.bus = bus;
    }

    /** 我的任教班级（教师）；管理员返回全部班级（只读查看） */
    public List<ClassRoom> myClasses(LoginUser user) {
        if (user.isAdmin()) {
            return classDao.findAll();
        }
        if (user.getTeacherId() == null) {
            return List.of();
        }
        return classDao.findByTeacher(user.getTeacherId());
    }

    /** 班级成绩列表（数据权限校验） */
    public List<Score> listByClass(long classId, LoginUser user) {
        checkTeacherScope(classId, user);
        return scoreDao.listByClass(classId);
    }

    /**
     * 保存一行分项成绩（录入）。
     * 各分项空串=不更新（保留原值）；有值则校验 0~100 并盖时间戳。
     */
    public void saveStage(long classId, long studentId, String ordinary, String mid,
                          String experiment, String finalExam, LoginUser user) {
        checkTeacherScope(classId, user);
        Score old = scoreDao.findByStudentAndClass(studentId, classId);
        if (old == null) {
            old = new Score();
            old.setStudentId(studentId);
            old.setClassId(classId);
        }
        if (notBlank(ordinary)) {
            old.setOrdinary(parseScore(ordinary, "平时成绩"));
            old.setOrdinaryTime(LocalDateTime.now());
        }
        if (notBlank(mid)) {
            old.setMid(parseScore(mid, "期中成绩"));
            old.setMidTime(LocalDateTime.now());
        }
        if (notBlank(experiment)) {
            old.setExperiment(parseScore(experiment, "实验成绩"));
            old.setExperimentTime(LocalDateTime.now());
        }
        if (notBlank(finalExam)) {
            old.setFinalExam(parseScore(finalExam, "期末成绩"));
            old.setFinalTime(LocalDateTime.now());
        }
        // 已发布的成绩锁定（教师需撤回流程才可改——当前版本提示即可）
        if (old.getId() != null && old.getStatus() != null && old.getStatus() == Score.STATUS_PUBLISHED) {
            throw new BizException("该学生成绩已发布，如需修改请先撤销发布（暂不支持）");
        }
        scoreDao.upsert(old);
    }

    /**
     * 一键模拟生成该班缺失分项（演示特色：策略模式随机生成）。
     * 全班范围内，每个学生的每个未录分项随机生成 50~95。
     * 已发布（status=1）的行锁定不动（评审：模拟生成曾对已发布行随机改分项且不重算总分，
     * 造成分项与总分/等级自相矛盾、预警页误报）。
     */
    public int generateMissing(long classId, LoginUser user) {
        checkTeacherScope(classId, user);
        List<Score> rows = scoreDao.listByClass(classId);
        int generated = 0;
        for (Score s : rows) {
            // 已发布成绩锁定：跳过，不改动分项也不重算总分
            if (s.getStatus() != null && s.getStatus() == Score.STATUS_PUBLISHED) {
                continue;
            }
            boolean changed = false;
            if (s.getOrdinary() == null) { s.setOrdinary(RandomUtil.randomScore(50, 95)); s.setOrdinaryTime(LocalDateTime.now()); changed = true; }
            if (s.getMid() == null) { s.setMid(RandomUtil.randomScore(50, 95)); s.setMidTime(LocalDateTime.now()); changed = true; }
            if (s.getExperiment() == null) { s.setExperiment(RandomUtil.randomScore(50, 95)); s.setExperimentTime(LocalDateTime.now()); changed = true; }
            if (s.getFinalExam() == null) { s.setFinalExam(RandomUtil.randomScore(50, 95)); s.setFinalTime(LocalDateTime.now()); changed = true; }
            if (changed) {
                scoreDao.upsert(s);
                generated++;
            }
        }
        return generated;
    }

    /**
     * 发布该班成绩：全部分项齐 → 按策略算总分/定级 → 置已发布 →
     * 发 ScorePublishEvent（通知/推送/预警三个监听者异步响应）。
     *
     * @return 发布人数
     */
    public int publish(long classId, LoginUser user) {
        checkTeacherScope(classId, user);
        ClassRoom c = classDao.findById(classId);
        Course course = courseDao.findById(c.getCourseId());
        ScorePolicy policy = ScorePolicyFactory.of(course);

        List<Score> rows = scoreDao.listByClass(classId);
        if (rows.isEmpty()) {
            throw new BizException("该班暂无学生，无法发布");
        }
        int published = 0;
        List<Long> studentUserIds = new ArrayList<>();
        var studentDao = AppContext.get().studentDao();
        for (Score s : rows) {
            if (!s.isComplete()) {
                throw new BizException("存在未录齐的分项成绩（" + s.getStudentName()
                        + "），请先完成全部录入或使用模拟生成");
            }
            s.calcTotal(new BigDecimal[]{
                    weight(policy, 0), weight(policy, 1), weight(policy, 2), weight(policy, 3)});
            scoreDao.upsert(s);
            published++;
            Student stu = studentDao.findById(s.getStudentId());
            if (stu != null && stu.getUserId() != null) {
                studentUserIds.add(stu.getUserId());
            }
        }
        scoreDao.publish(classId);

        bus.post(new ScorePublishEvent(classId, c.getClassName(),
                course == null ? "" : course.getCourseName(), user.getUsername(), studentUserIds));
        return published;
    }

    private static BigDecimal weight(ScorePolicy p, int i) {
        if (p instanceof com.cqu.webgrade.strategy.AbstractScorePolicy asp) {
            return asp.weightAt(i);
        }
        return new BigDecimal[]{new BigDecimal("0.2"), new BigDecimal("0.2"),
                new BigDecimal("0.2"), new BigDecimal("0.4")}[i];
    }

    /** 数据权限：教师仅可操作自己任教班级 */
    private void checkTeacherScope(long classId, LoginUser user) {
        if (user.isAdmin()) {
            return;
        }
        ClassRoom c = classDao.findById(classId);
        if (c == null) {
            throw BizException.notFound("教学班不存在");
        }
        if (!user.isTeacher() || !c.getTeacherId().equals(user.getTeacherId())) {
            throw BizException.forbidden("您无权操作其他教师班级的成绩");
        }
    }

    /** 我的成绩（学生端，仅已发布） */
    public List<Score> myScores(LoginUser user) {
        if (!user.isStudent() || user.getStudentId() == null) {
            throw BizException.forbidden("该功能仅限学生");
        }
        return scoreDao.listPublishedByStudent(user.getStudentId());
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static BigDecimal parseScore(String v, String label) {
        try {
            BigDecimal d = new BigDecimal(v.trim());
            if (d.doubleValue() < 0 || d.doubleValue() > 100) {
                throw new BizException(label + "必须在 0~100 之间");
            }
            return d;
        } catch (NumberFormatException e) {
            throw new BizException(label + "格式不正确：" + v);
        }
    }
}
