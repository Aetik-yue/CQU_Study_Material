package com.cqu.webgrade.service;

import com.cqu.webgrade.dao.TeacherDao;
import com.cqu.webgrade.domain.dto.PageVO;
import com.cqu.webgrade.domain.entity.Teacher;
import com.cqu.webgrade.exception.BizException;

import java.util.List;

/**
 * 教师管理服务。
 */
public class TeacherService {

    private final TeacherDao teacherDao;

    public TeacherService(TeacherDao teacherDao) {
        this.teacherDao = teacherDao;
    }

    public PageVO<Teacher> page(String keyword, int pageNo, int pageSize) {
        long total = teacherDao.count(keyword);
        List<Teacher> rows = teacherDao.page(keyword, (pageNo - 1) * pageSize, pageSize);
        return new PageVO<>(pageNo, pageSize, total, rows);
    }

    public Teacher get(long id) {
        Teacher t = teacherDao.findById(id);
        if (t == null) {
            throw BizException.notFound("教师不存在或已删除");
        }
        return t;
    }

    public void create(Teacher t) {
        if (t.getTno() == null || t.getTno().isBlank()) {
            throw new BizException("工号不能为空");
        }
        if (teacherDao.findByTno(t.getTno()) != null) {
            throw new BizException("工号已存在：" + t.getTno());
        }
        teacherDao.insert(t);
    }

    public void update(Teacher t) {
        Teacher old = get(t.getId());
        Teacher dup = teacherDao.findByTno(t.getTno());
        if (dup != null && dup.getId() != old.getId()) {
            throw new BizException("工号已被其他教师使用");
        }
        old.setName(t.getName());
        old.setTitle(t.getTitle());
        old.setDept(t.getDept());
        teacherDao.update(old);
    }

    public void delete(long id) {
        get(id);
        teacherDao.delete(id);
    }
}
