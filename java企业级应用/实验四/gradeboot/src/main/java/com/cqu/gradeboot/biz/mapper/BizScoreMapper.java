package com.cqu.gradeboot.biz.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cqu.gradeboot.biz.entity.BizScore;
import org.apache.ibatis.annotations.Mapper;

/**
 * 成绩 Mapper（继承 MyBatis-Plus BaseMapper，基础 CRUD 开箱即用）。
 *
 * <p>M5 的复杂排名 SQL（RANK() OVER 窗口函数、班级直方图分箱、GPA 加权）
 * 将在本 Mapper 以注解 SQL 手写；列表/详情查询走 Wrapper。
 * 排名只统计 status=1 的已发布成绩。</p>
 *
 * @author 20240395严浩睿
 */
@Mapper
public interface BizScoreMapper extends BaseMapper<BizScore> {
}
