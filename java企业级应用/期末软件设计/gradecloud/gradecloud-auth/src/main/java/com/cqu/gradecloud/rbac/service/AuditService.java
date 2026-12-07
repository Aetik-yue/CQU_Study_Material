package com.cqu.gradecloud.rbac.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.common.PageResult;
import com.cqu.gradecloud.rbac.dto.AuditPageQuery;
import com.cqu.gradecloud.rbac.entity.SysAuditLog;
import com.cqu.gradecloud.rbac.mapper.SysAuditLogMapper;
import com.cqu.gradecloud.rbac.vo.AuditVO;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 审计日志查询 Service（M3，/api/rbac/audits，权限码 rbac:audit）。
 *
 * <p>多条件分页过滤：module 模糊、username 模糊、result 精确（1/0）、
 * from/to 时间段（支持 yyyy-MM-dd 与 yyyy-MM-dd HH:mm:ss 两种格式，
 * 纯日期终点按"当天 24 点前"含端点换算）；preset 预设快捷时段
 * （today/yesterday/week）给定时覆盖 from/to。</p>
 *
 * <p>脱敏口径：errorMsg 列表输出截断至 200 字符（implement.md M3 要求），
 * 防止导入失败明细等长文本撑爆列表行。</p>
 *
 * @author 20240395严浩睿
 */
@Service
public class AuditService {

    /** errorMsg 输出截断长度（字符） */
    private static final int ERROR_MSG_MAX_LEN = 200;

    /** 日期时间格式（yyyy-MM-dd HH:mm:ss） */
    private static final DateTimeFormatter DATETIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 日期格式（yyyy-MM-dd） */
    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd");

    /** 审计日志 Mapper */
    private final SysAuditLogMapper sysAuditLogMapper;

    /**
     * 构造注入。
     *
     * @param sysAuditLogMapper 审计日志 Mapper
     */
    public AuditService(SysAuditLogMapper sysAuditLogMapper) {
        this.sysAuditLogMapper = sysAuditLogMapper;
    }

    /**
     * 分页查询审计日志。
     *
     * @param query 查询参数
     * @return 审计分页（errorMsg 已截断）
     * @throws BizException result 非法 / 时间格式非法 / preset 非法（400）
     */
    public PageResult<AuditVO> page(AuditPageQuery query) {
        if (query.getResult() != null && query.getResult() != 0 && query.getResult() != 1) {
            throw new BizException(ErrorCode.BAD_REQUEST, "result 仅支持 1（成功）/0（失败）");
        }
        LambdaQueryWrapper<SysAuditLog> wrapper = new LambdaQueryWrapper<>();
        if (query.getModule() != null && !query.getModule().isBlank()) {
            wrapper.like(SysAuditLog::getModule, query.getModule().trim());
        }
        if (query.getUsername() != null && !query.getUsername().isBlank()) {
            wrapper.like(SysAuditLog::getUsername, query.getUsername().trim());
        }
        if (query.getResult() != null) {
            wrapper.eq(SysAuditLog::getResult, query.getResult());
        }
        // 时间段过滤：preset 优先，其次 from/to
        LocalDateTime[] range = resolveTimeRange(query);
        if (range[0] != null) {
            wrapper.ge(SysAuditLog::getCreatedAt, range[0]);
        }
        if (range[1] != null) {
            wrapper.lt(SysAuditLog::getCreatedAt, range[1]); // 终点开区间：与"日期含端点"语义一致
        }
        wrapper.orderByDesc(SysAuditLog::getId);
        Page<SysAuditLog> page =
                sysAuditLogMapper.selectPage(new Page<>(query.getPage(), query.getSize()), wrapper);
        List<AuditVO> records = page.getRecords().stream().map(this::toVO).collect(Collectors.toList());
        return PageResult.of(records, page.getTotal(), page.getSize(), page.getCurrent());
    }

    /**
     * 解析查询时间区间 [起点, 终点)（preset 优先于 from/to）。
     *
     * @param query 查询参数
     * @return 长度为 2 的数组，元素可为 null（表示该端不过滤）
     * @throws BizException preset/from/to 非法（400）
     */
    private LocalDateTime[] resolveTimeRange(AuditPageQuery query) {
        String preset = query.getPreset() == null ? "" : query.getPreset().trim().toLowerCase();
        if (!preset.isBlank()) {
            LocalDate today = LocalDate.now();
            switch (preset) {
                case "today":
                    return new LocalDateTime[]{today.atStartOfDay(), today.plusDays(1).atStartOfDay()};
                case "yesterday":
                    return new LocalDateTime[]{today.minusDays(1).atStartOfDay(), today.atStartOfDay()};
                case "week":
                    // 近 7 天（含今天），起点 7 天前零点
                    return new LocalDateTime[]{today.minusDays(7).atStartOfDay(),
                            today.plusDays(1).atStartOfDay()};
                default:
                    throw new BizException(ErrorCode.BAD_REQUEST, "preset 仅支持 today/yesterday/week");
            }
        }
        return new LocalDateTime[]{parseTime(query.getFrom(), "from"), parseTime(query.getTo(), "to")};
    }

    /**
     * 解析时间端点字符串：兼容 yyyy-MM-dd 与 yyyy-MM-dd HH:mm:ss 两种格式。
     *
     * <p>纯日期终点按"当天 24 点前"换算为次日零点（开区间），使当天全天数据含端点命中。</p>
     *
     * @param raw   原始字符串（null/空白返回 null）
     * @param field 参数名（错误提示用）
     * @return 时间端点；不过滤返回 null
     * @throws BizException 格式非法（400）
     */
    private LocalDateTime parseTime(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        try {
            if (value.length() == 10) {
                // 纯日期：起点为零点，终点为次日零点（配合开区间 lt 即含当天全天）
                LocalDate date = LocalDate.parse(value, DATE_FORMAT);
                return date.plusDays(1).atStartOfDay();
            }
            return LocalDateTime.parse(value, DATETIME_FORMAT);
        } catch (DateTimeParseException e) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    field + " 时间格式非法，支持 yyyy-MM-dd 与 yyyy-MM-dd HH:mm:ss");
        }
    }

    /**
     * 实体转 VO（errorMsg 截断脱敏）。
     *
     * @param log 审计实体
     * @return 审计 VO
     */
    private AuditVO toVO(SysAuditLog log) {
        AuditVO vo = new AuditVO();
        vo.setId(log.getId());
        vo.setUserId(log.getUserId());
        vo.setUsername(log.getUsername());
        vo.setModule(log.getModule());
        vo.setOperation(log.getOperation());
        vo.setTarget(log.getTarget());
        vo.setResult(log.getResult());
        vo.setErrorMsg(truncate(log.getErrorMsg()));
        vo.setIp(log.getIp());
        vo.setDurationMs(log.getDurationMs());
        vo.setCreatedAt(log.getCreatedAt());
        return vo;
    }

    /**
     * 截断失败原因至 200 字符（脱敏口径，防止长文本撑爆列表）。
     *
     * @param msg 原始失败原因
     * @return 截断后的摘要（null 安全）
     */
    private String truncate(String msg) {
        if (msg == null || msg.length() <= ERROR_MSG_MAX_LEN) {
            return msg;
        }
        return msg.substring(0, ERROR_MSG_MAX_LEN);
    }
}
