package com.cqu.gradecloud.biz.warn;

import com.cqu.gradecloud.common.PageResult;
import com.cqu.gradecloud.common.Result;
import com.cqu.gradecloud.security.RequiresPermission;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 学业预警接口（/api/warnings + /api/my/warnings，M7.1）。
 *
 * <p><strong>双登记纪律（附录A 坑 30）</strong>：</p>
 * <ul>
 *   <li>{@code GET /api/warnings} → RULES {@code ^/api/warnings(/.*)?$ GET → warn:view}
 *       + 方法级同码 {@code @RequiresPermission("warn:view")}；</li>
 *   <li>{@code PUT /api/warnings/{id}/handle} → RULES <strong>具体子路径规则</strong>
 *       {@code ^/api/warnings/[^/]+/handle$ PUT → warn:handle}（M7 新增，排在泛
 *       warnings 规则之前，坑 30 顺序纪律）+ 方法级同码双登记；数据权限（教师仅
 *       任教班）在 Service 内 {@code assertHandable} 逐行校验；</li>
 *   <li>{@code GET /api/my/warnings} → 由既有 RULES {@code ^/api/my(/.*)?$ GET →
 *       my:score} 覆盖（M5 已有规则，STUDENT 全量授码）+ 方法级同码双登记。</li>
 * </ul>
 *
 * <p>数据权限口径见 {@link WarningService} 类 Javadoc；handle 记审计
 * （module=warn、operation=warn.handle）。</p>
 *
 * @author 20240395严浩睿
 */
@Tag(name = "warn", description = "学业预警：管理端列表/处理 + 学生本人预警")
@RestController
public class WarningController {

    /** 学业预警 Service */
    private final WarningService warningService;

    /**
     * 构造注入。
     *
     * @param warningService 学业预警 Service
     */
    public WarningController(WarningService warningService) {
        this.warningService = warningService;
    }

    /**
     * 分页查询预警（ADMIN 全部 / TEACHER 任教班；level/type/status 过滤）。
     *
     * @param query 分页 + 过滤参数
     * @return 预警分页
     */
    @Operation(summary = "预警分页（ADMIN 全部 / TEACHER 任教班）")
    @GetMapping("/api/warnings")
    @RequiresPermission("warn:view")
    public Result<PageResult<WarningVO>> page(WarningPageQuery query) {
        return Result.ok(warningService.page(query));
    }

    /**
     * 处理预警（状态流转 NEW → READ → RESOLVED；教师仅任教班，越权 403）。
     *
     * @param id  预警 id
     * @param dto 处理请求（status = READ / RESOLVED）
     * @return 空载荷成功响应
     */
    @Operation(summary = "处理预警（NEW→READ→RESOLVED；终态不回退）")
    @PutMapping("/api/warnings/{id}/handle")
    @RequiresPermission("warn:handle")
    public Result<Void> handle(@PathVariable Long id,
                               @Valid @RequestBody WarningHandleDTO dto) {
        warningService.handle(id, dto);
        return Result.ok();
    }

    /**
     * 学生本人预警列表（my:score，仅本人；未绑定档案 403）。
     *
     * @return 本人全部预警（最新在前）
     */
    @Operation(summary = "学生本人预警列表（my:score，只读本人）")
    @GetMapping("/api/my/warnings")
    @RequiresPermission("my:score")
    public Result<List<WarningVO>> myWarnings() {
        return Result.ok(warningService.myWarnings());
    }
}
