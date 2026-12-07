package com.cqu.webgrade.service;

import com.cqu.webgrade.dao.CourseDao;
import com.cqu.webgrade.domain.dto.PageVO;
import com.cqu.webgrade.domain.entity.Course;
import com.cqu.webgrade.exception.BizException;

import java.util.List;

/**
 * 课程管理服务。
 */
public class CourseService {

    private final CourseDao courseDao;

    public CourseService(CourseDao courseDao) {
        this.courseDao = courseDao;
    }

    public PageVO<Course> page(String keyword, int pageNo, int pageSize) {
        long total = courseDao.count(keyword);
        List<Course> rows = courseDao.page(keyword, (pageNo - 1) * pageSize, pageSize);
        return new PageVO<>(pageNo, pageSize, total, rows);
    }

    public Course get(long id) {
        Course c = courseDao.findById(id);
        if (c == null) {
            throw BizException.notFound("课程不存在或已删除");
        }
        return c;
    }

    public void create(Course c) {
        if (c.getCourseNo() == null || c.getCourseNo().isBlank()) {
            throw new BizException("课程号不能为空");
        }
        courseDao.insert(c);
    }

    public void update(Course c) {
        get(c.getId());
        courseDao.update(c);
    }

    public void delete(long id) {
        get(id);
        courseDao.delete(id);
    }
}
