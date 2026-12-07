package com.cqu.webgrade.service;

import com.cqu.webgrade.dao.StudentDao;
import com.cqu.webgrade.domain.dto.PageVO;
import com.cqu.webgrade.domain.entity.Student;
import com.cqu.webgrade.exception.BizException;

import java.util.List;

/**
 * 学生管理服务：分页/CRUD/学号唯一性校验。
 */
public class StudentService {

    private final StudentDao studentDao;

    public StudentService(StudentDao studentDao) {
        this.studentDao = studentDao;
    }

    public PageVO<Student> page(String keyword, String adminClass, int pageNo, int pageSize) {
        long total = studentDao.count(keyword, adminClass);
        List<Student> rows = studentDao.page(keyword, adminClass, (pageNo - 1) * pageSize, pageSize);
        return new PageVO<>(pageNo, pageSize, total, rows);
    }

    public Student get(long id) {
        Student s = studentDao.findById(id);
        if (s == null) {
            throw BizException.notFound("学生不存在或已删除");
        }
        return s;
    }

    public void create(Student s) {
        if (s.getSno() == null || s.getSno().isBlank()) {
            throw new BizException("学号不能为空");
        }
        if (studentDao.findBySno(s.getSno()) != null) {
            throw new BizException("学号已存在：" + s.getSno());
        }
        studentDao.insert(s);
    }

    public void update(Student s) {
        Student old = get(s.getId());
        Student dup = studentDao.findBySno(s.getSno());
        if (dup != null && dup.getId() != old.getId()) {
            throw new BizException("学号已被其他学生使用");
        }
        old.setName(s.getName());
        old.setGender(s.getGender());
        old.setMajor(s.getMajor());
        old.setAdminClass(s.getAdminClass());
        old.setPhone(s.getPhone());
        studentDao.update(old);
    }

    public void delete(long id) {
        get(id);
        studentDao.delete(id);
    }
}
