package com.cqu.gradeboot.rbac.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cqu.gradeboot.dashboard.DashboardTrendVO;
import com.cqu.gradeboot.rbac.entity.SysAuditLog;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 审计日志 Mapper（继承 MyBatis-Plus BaseMapper，基础 CRUD 开箱即用）。
 *
 * <p>写入走 Spring Event 异步监听器；多条件分页（模块/结果/时间段）在 M3
 * 的 AuditController/Service 中用 LambdaQueryWrapper 组装。</p>
 *
 * <p>M7.3 新增 {@link #countByDay}：仪表盘近 7 日审计趋势聚合
 * （DashboardService 消费，DATE_FORMAT 直接出 MM-dd 契约标签）。</p>
 *
 * @author 20240395严浩睿
 */
@Mapper
public interface SysAuditLogMapper extends BaseMapper<SysAuditLog> {

    /**
     * 近 7 日审计流水按日计数（仪表盘 trend7d 数据源，M7.3）。
     *
     * <p>口径：{@code created_at >= start}（调用方传今天-6 天的 00:00）按
     * <strong>服务器本地日期</strong>分组建计数（与 Jackson 全局
     * Asia/Shanghai 时区、JDBC serverTimezone 口径一致，坑 14）；
     * DATE_FORMAT 直接产出 "MM-dd" 契约标签；<strong>可能缺空日</strong>
     * （无审计的日期不出现），由 Service 补齐 7 点空位补 0。</p>
     *
     * <p>反引号口径：{@code count} 与 BinVO 的 histogram 别名同款处理
     * （函数名非保留字但保守加反引号，与 BizScoreMapper.selectClassBins 一致）。</p>
     *
     * @param start 统计起始时刻（含，本地时区 00:00）
     * @return 有审计的日期行（date=MM-dd，count=当日条数；按日期升序）
     */
    @Select("SELECT DATE_FORMAT(created_at, '%m-%d') AS date, COUNT(*) AS `count` "
            + "FROM sys_audit_log "
            + "WHERE created_at >= #{start} "
            + "GROUP BY DATE_FORMAT(created_at, '%m-%d') "
            + "ORDER BY MIN(created_at)")
    List<DashboardTrendVO> countByDay(@Param("start") LocalDateTime start);
}
