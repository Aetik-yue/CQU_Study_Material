package com.cqu.webgrade.service;

import com.cqu.webgrade.dao.ClassDao;
import com.cqu.webgrade.dao.SelectDao;
import com.cqu.webgrade.domain.dto.LoginUser;
import com.cqu.webgrade.domain.dto.PageVO;
import com.cqu.webgrade.domain.entity.ClassRoom;
import com.cqu.webgrade.exception.BizException;

import java.util.List;

/**
 * 教学班管理服务：CRUD + 数据权限（教师只看自己任教班级）。
 */
public class ClassService {

    private final ClassDao classDao;
    private final SelectDao selectDao;

    public ClassService(ClassDao classDao, SelectDao selectDao) {
        this.classDao = classDao;
        this.selectDao = selectDao;
    }

    /**
     * 分页查询（数据权限：TEACHER 强制只查自己任教班）。
     */
    public PageVO<ClassRoom> page(String keyword, LoginUser user, int pageNo, int pageSize) {
        Long teacherId = user.isTeacher() ? user.getTeacherId() : null;
        long total = classDao.count(keyword, teacherId);
        List<ClassRoom> rows = classDao.page(keyword, teacherId, (pageNo - 1) * pageSize, pageSize);
        return new PageVO<>(pageNo, pageSize, total, rows);
    }

    /** 全部班级（下拉框；教师限自己） */
    public List<ClassRoom> listFor(LoginUser user) {
        if (user.isTeacher()) {
            return classDao.findByTeacher(user.getTeacherId());
        }
        return classDao.findAll();
    }

    /** 详情（含数据权限校验） */
    public ClassRoom getChecked(long id, LoginUser user) {
        ClassRoom c = classDao.findById(id);
        if (c == null) {
            throw BizException.notFound("教学班不存在或已删除");
        }
        checkDataScope(c, user);
        return c;
    }

    public void create(ClassRoom c) {
        if (c.getClassNo() == null || c.getClassNo().isBlank()) {
            throw new BizException("教学班号不能为空");
        }
        if (classDao.findByClassNo(c.getClassNo()) != null) {
            throw new BizException("教学班号已存在：" + c.getClassNo());
        }
        classDao.insert(c);
    }

    public void update(ClassRoom c, LoginUser user) {
        getChecked(c.getId(), user);
        ClassRoom dup = classDao.findByClassNo(c.getClassNo());
        if (dup != null && dup.getId() != c.getId()) {
            throw new BizException("教学班号已被使用");
        }
        classDao.update(c);
    }

    public void delete(long id, LoginUser user) {
        getChecked(id, user);
        classDao.delete(id);
    }

    /** 数据权限：教师只能操作自己任教的教学班 */
    private void checkDataScope(ClassRoom c, LoginUser user) {
        if (user.isAdmin() || user.isStudent()) {
            return; // 管理员全量；学生经 SelectService 校验本人
        }
        if (user.isTeacher() && !c.getTeacherId().equals(user.getTeacherId())) {
            throw BizException.forbidden("您无权访问其他教师的教学班");
        }
    }
}
