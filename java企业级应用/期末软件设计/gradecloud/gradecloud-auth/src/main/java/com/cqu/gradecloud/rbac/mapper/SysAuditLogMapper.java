package com.cqu.gradecloud.rbac.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cqu.gradecloud.api.dto.TrendPointDTO;
import com.cqu.gradecloud.rbac.entity.SysAuditLog;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 审计日志 Mapper（集中式分布式审计存储）。
 *
 * @author 20240395严浩睿
 */
@Mapper
public interface SysAuditLogMapper extends BaseMapper<SysAuditLog> {

    @Select("SELECT DATE_FORMAT(created_at, '%m-%d') AS date, COUNT(*) AS `count` "
            + "FROM sys_audit_log "
            + "WHERE created_at >= #{start} "
            + "GROUP BY DATE_FORMAT(created_at, '%m-%d') "
            + "ORDER BY MIN(created_at)")
    List<TrendPointDTO> countByDay(@Param("start") LocalDateTime start);
}
