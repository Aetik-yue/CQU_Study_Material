package com.cqu.gradecloud.rbac.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cqu.gradecloud.rbac.entity.SysUser;
import org.apache.ibatis.annotations.Mapper;

/**
 * 系统用户 Mapper（继承 MyBatis-Plus BaseMapper，基础 CRUD 开箱即用）。
 *
 * <p>@MapperScan 已覆盖 com.cqu.gradecloud.**.mapper 包，
 * 此处再加 @Mapper 注解双保险，保证单独扫描时也能被发现。</p>
 *
 * @author 20240395严浩睿
 */
@Mapper
public interface SysUserMapper extends BaseMapper<SysUser> {
}
