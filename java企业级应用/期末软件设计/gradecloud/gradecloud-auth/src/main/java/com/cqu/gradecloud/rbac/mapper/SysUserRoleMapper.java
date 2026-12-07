package com.cqu.gradecloud.rbac.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cqu.gradecloud.rbac.entity.SysUserRole;
import org.apache.ibatis.annotations.Mapper;

/**
 * 用户-角色关联 Mapper（复合主键表，仅插入/条件查询/条件删除，不用 updateById）。
 *
 * @author 20240395严浩睿
 */
@Mapper
public interface SysUserRoleMapper extends BaseMapper<SysUserRole> {
}
