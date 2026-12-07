package com.cqu.gradecloud.dashboard;

import com.cqu.gradecloud.common.Result;
import com.cqu.gradecloud.security.RequiresPermission;
import org.springframework.web.bind.annotation.GetMapping;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RestController;

/**
 * 仪表盘接口（GET /api/dashboard/stats，M7.3）。
 *
 * <p><strong>双登记纪律（附录A 坑 30）</strong>：RULES 既有规则
 * {@code ^/api/dashboard(/.*)?$ GET → dashboard:view}（M5 期已登记）+
 * 方法级同码 {@code @RequiresPermission("dashboard:view")}。三角色种子均授
 * dashboard:view（data.sql 角色绑定 2000），实际语义等同"登录即可、数据按角色裁剪"。</p>
 *
 * <p>卡片裁剪与 trend7d 口径见 {@link DashboardService} 类 Javadoc。</p>
 *
 * @author 20240395严浩睿
 */
@Tag(name = "dashboard", description = "仪表盘：按角色裁剪的统计卡片")
@RestController
public class DashboardController {

    /** 仪表盘 Service */
    private final DashboardService dashboardService;

    /**
     * 构造注入。
     *
     * @param dashboardService 仪表盘 Service
     */
    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    /**
     * 查询仪表盘统计（按角色裁剪 cards；trend7d 三角色同口径）。
     *
     * @return 仪表盘 VO
     */
    @Operation(summary = "仪表盘统计卡片（按角色裁剪：ADMIN/TEACHER/STUDENT）")
    @GetMapping("/api/dashboard/stats")
    @RequiresPermission("dashboard:view")
    public Result<DashboardVO> stats() {
        return Result.ok(dashboardService.stats());
    }
}
