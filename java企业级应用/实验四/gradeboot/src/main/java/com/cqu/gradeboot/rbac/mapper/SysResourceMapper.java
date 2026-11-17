package com.cqu.gradeboot.rbac.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cqu.gradeboot.rbac.entity.SysResource;
import org.apache.ibatis.annotations.Mapper;

/**
 * 系统接口资源 Mapper（继承 MyBatis-Plus BaseMapper，基础 CRUD 开箱即用）。
 *
 * @author 20240395严浩睿
 */
@Mapper
public interface SysResourceMapper extends BaseMapper<SysResource> {
}
