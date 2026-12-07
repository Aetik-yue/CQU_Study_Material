package com.cqu.gradecloud.rbac.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cqu.gradecloud.rbac.entity.SysRole;
import org.apache.ibatis.annotations.Mapper;

/**
 * 系统角色 Mapper（继承 MyBatis-Plus BaseMapper，基础 CRUD 开箱即用）。
 *
 * @author 20240395严浩睿
 */
@Mapper
public interface SysRoleMapper extends BaseMapper<SysRole> {
}
