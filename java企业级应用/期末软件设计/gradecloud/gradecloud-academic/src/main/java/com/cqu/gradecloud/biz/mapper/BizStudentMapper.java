package com.cqu.gradecloud.biz.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cqu.gradecloud.biz.entity.BizStudent;
import org.apache.ibatis.annotations.Mapper;

/**
 * 学生 Mapper（继承 MyBatis-Plus BaseMapper，基础 CRUD 开箱即用）。
 *
 * @author 20240395严浩睿
 */
@Mapper
public interface BizStudentMapper extends BaseMapper<BizStudent> {
}
