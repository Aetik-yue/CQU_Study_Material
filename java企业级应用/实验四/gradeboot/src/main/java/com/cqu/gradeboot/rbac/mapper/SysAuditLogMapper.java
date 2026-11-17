package com.cqu.gradeboot.rbac.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cqu.gradeboot.rbac.entity.SysAuditLog;
import org.apache.ibatis.annotations.Mapper;

/**
 * 审计日志 Mapper（继承 MyBatis-Plus BaseMapper，基础 CRUD 开箱即用）。
 *
 * <p>写入走 Spring Event 异步监听器；多条件分页（模块/结果/时间段）在 M3
 * 的 AuditController/Service 中用 LambdaQueryWrapper 组装。</p>
 *
 * @author 20240395严浩睿
 */
@Mapper
public interface SysAuditLogMapper extends BaseMapper<SysAuditLog> {
}
