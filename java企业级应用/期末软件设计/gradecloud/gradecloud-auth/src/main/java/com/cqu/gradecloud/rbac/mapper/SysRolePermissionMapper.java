package com.cqu.gradecloud.rbac.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cqu.gradecloud.rbac.entity.SysRolePermission;
import org.apache.ibatis.annotations.Mapper;

/**
 * 角色-权限关联 Mapper（复合主键表，仅插入/条件查询/条件删除，不用 updateById）。
 *
 * <p>角色授权变更后的 userPerms 缓存失效在 M2 的 AuthorizationFacade 收口，
 * 不散落在 Controller/Service 各处（附录A 坑 7）。</p>
 *
 * @author 20240395严浩睿
 */
@Mapper
public interface SysRolePermissionMapper extends BaseMapper<SysRolePermission> {
}
