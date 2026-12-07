package com.cqu.gradecloud.biz.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cqu.gradecloud.biz.entity.BizClass;
import org.apache.ibatis.annotations.Mapper;

/**
 * 教学班 Mapper（继承 MyBatis-Plus BaseMapper，基础 CRUD 开箱即用）。
 *
 * <p>列表页的"课程/教师/人数/容量"关联列（VO 组装，禁止前端循环请求）在 M4
 * 的 Service 层完成；选课人数统计可用 Wrapper count 或注解 SQL。</p>
 *
 * @author 20240395严浩睿
 */
@Mapper
public interface BizClassMapper extends BaseMapper<BizClass> {
}
