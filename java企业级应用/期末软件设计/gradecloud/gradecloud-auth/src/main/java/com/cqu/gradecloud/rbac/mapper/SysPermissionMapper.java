package com.cqu.gradecloud.rbac.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cqu.gradecloud.rbac.entity.SysPermission;
import org.apache.ibatis.annotations.Mapper;

/**
 * 系统权限 Mapper（继承 MyBatis-Plus BaseMapper，基础 CRUD 开箱即用）。
 *
 * <p>权限树的父子聚合查询（M2 /auth/me 返回 MENU 树）在 Service 层
 * 用Wrapper 按 parent_id 分批查询后内存组树，复杂排名/统计类 SQL 后续在
 * 对应 Mapper 中以注解 SQL 手写。</p>
 *
 * @author 20240395严浩睿
 */
@Mapper
public interface SysPermissionMapper extends BaseMapper<SysPermission> {
}
