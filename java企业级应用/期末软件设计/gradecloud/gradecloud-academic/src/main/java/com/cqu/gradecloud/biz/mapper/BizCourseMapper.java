package com.cqu.gradecloud.biz.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cqu.gradecloud.biz.entity.BizCourse;
import org.apache.ibatis.annotations.Mapper;

/**
 * 课程 Mapper（继承 MyBatis-Plus BaseMapper，基础 CRUD 开箱即用）。
 *
 * @author 20240395严浩睿
 */
@Mapper
public interface BizCourseMapper extends BaseMapper<BizCourse> {
}
