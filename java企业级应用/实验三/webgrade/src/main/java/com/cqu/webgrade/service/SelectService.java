package com.cqu.webgrade.service;

import com.cqu.webgrade.dao.ClassDao;
import com.cqu.webgrade.dao.SelectDao;
import com.cqu.webgrade.domain.dto.LoginUser;
import com.cqu.webgrade.domain.entity.ClassRoom;
import com.cqu.webgrade.domain.entity.Score;
import com.cqu.webgrade.exception.BizException;

import java.util.List;

/**
 * 选课服务（学生选课/退课 + 班级名单）。
 * <p>
 * 业务校验：容量已满拒选、重复选课拒选、成绩已发布禁退课；
 * 数据权限：学生只能操作本人选课。
 */
public class SelectService {

    private final SelectDao selectDao;
    private final ClassDao classDao;
    private final com.cqu.webgrade.dao.ScoreDao scoreDao;

    public SelectService(SelectDao selectDao, ClassDao classDao, com.cqu.webgrade.dao.ScoreDao scoreDao) {
        this.selectDao = selectDao;
        this.classDao = classDao;
        this.scoreDao = scoreDao;
    }

    /** 我的选课（学生本人） */
    public java.util.List<SelectDao.SelectRow> myList(LoginUser user) {
        requireStudent(user);
        // studentId 为空（账号未绑定业务身份）时返回空名单而非 NPE
        if (user.getStudentId() == null) {
            return java.util.List.of();
        }
        return selectDao.listByStudent(user.getStudentId());
    }

    /** 班级选课名单（教师限自己班） */
    public List<SelectDao.SelectRow> listByClass(long classId, LoginUser user) {
        ClassRoom c = classDao.findById(classId);
        if (c == null) {
            throw BizException.notFound("教学班不存在");
        }
        if (user.isTeacher() && !c.getTeacherId().equals(user.getTeacherId())) {
            throw BizException.forbidden("您无权查看其他教师班级的选课名单");
        }
        return selectDao.listByClass(classId);
    }

    /** 选课 */
    public void select(long classId, LoginUser user) {
        requireStudent(user);
        ClassRoom c = classDao.findById(classId);
        if (c == null) {
            throw BizException.notFound("教学班不存在");
        }
        if (selectDao.exists(user.getStudentId(), classId)) {
            throw new BizException("您已选择该教学班，请勿重复选课");
        }
        long count = selectDao.countOfClass(classId);
        if (count >= c.getCapacity()) {
            throw new BizException("教学班容量已满（" + count + "/" + c.getCapacity() + "）");
        }
        selectDao.select(user.getStudentId(), classId);
    }

    /** 退课（已发布禁退） */
    public void drop(long classId, LoginUser user) {
        requireStudent(user);
        Score s = scoreDao.findByStudentAndClass(user.getStudentId(), classId);
        if (s == null) {
            throw BizException.notFound("您未选择该教学班");
        }
        if (s.getStatus() != null && s.getStatus() == Score.STATUS_PUBLISHED) {
            throw new BizException("该课程成绩已发布，禁止退课");
        }
        selectDao.drop(user.getStudentId(), classId);
    }

    private void requireStudent(LoginUser user) {
        if (!user.isStudent() || user.getStudentId() == null) {
            throw BizException.forbidden("该操作仅限学生本人");
        }
    }
}
