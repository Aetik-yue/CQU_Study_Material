package com.cqu.gradecloud.rbac.controller;

import com.cqu.gradecloud.common.PageResult;
import com.cqu.gradecloud.common.Result;
import com.cqu.gradecloud.rbac.dto.AuditPageQuery;
import com.cqu.gradecloud.rbac.service.AuditService;
import com.cqu.gradecloud.rbac.vo.AuditVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RestController;

/**
 * 审计日志查询接口（/api/rbac/audits，M3，权限码 rbac:audit，仅查询无写路径）。
 *
 * <p>URL 级由 PermissionInterceptor RULES（/api/rbac/audits/** → rbac:audit）拦截。
 * 多条件过滤：module 模糊、result 1/0、from/to 时间段、username 模糊，
 * 另支持 today/yesterday/week 预设快捷时段；errorMsg 输出截断 200 字符脱敏。</p>
 *
 * @author 20240395严浩睿
 */
@Tag(name = "rbac", description = "RBAC 管理：审计日志")
@RestController
@RequestMapping("/api/rbac/audits")
public class AuditController {

    /** 审计查询 Service */
    private final AuditService auditService;

    /**
     * 构造注入。
     *
     * @param auditService 审计查询 Service
     */
    public AuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    /**
     * 分页查询审计日志（多条件过滤 + 预设时段，errorMsg 截断 200 字符）。
     *
     * @param query 查询参数
     * @return 审计分页
     */
    @Operation(summary = "审计日志分页（模块/结果/账号过滤）")
    @GetMapping
    public Result<PageResult<AuditVO>> page(AuditPageQuery query) {
        return Result.ok(auditService.page(query));
    }
}
