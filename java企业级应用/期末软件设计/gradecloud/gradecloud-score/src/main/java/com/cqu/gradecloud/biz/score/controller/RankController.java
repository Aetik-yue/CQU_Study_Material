package com.cqu.gradecloud.biz.score.controller;

import com.cqu.gradecloud.biz.score.service.RankService;
import com.cqu.gradecloud.biz.score.vo.RankVO;
import com.cqu.gradecloud.common.Result;
import com.cqu.gradecloud.security.RequiresPermission;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 班级排名接口（M5.3 用户点名需求，权限码 rank:view，TEACHER/ADMIN）。
 *
 * <p>双登记（坑 30）：URL 级由 PermissionInterceptor 泛规则
 * ^/api/rank(/.*)?$ GET → rank:view 拦截（特例 /api/rank/gpa → my:score
 * 排在泛规则之前），本类方法以 @RequiresPermission("rank:view") 同码登记。
 * STUDENT 不绑定 rank:view（防 URL 级越权），学生本人 GPA 名次走
 * /api/rank/gpa（my:score，见 MyScoreController）。</p>
 *
 * <p>包结构说明：rank 端点归入 biz/score 包（排名是成绩中心的读视角）；
 * 统计端点在独立 stats 包（StatsController），见 StatsController Javadoc。</p>
 *
 * @author 20240395严浩睿
 */
@Tag(name = "score", description = "成绩中心：教师端班级排名")
@RestController
public class RankController {

    /** 排名查询 Service */
    private final RankService rankService;

    /**
     * 构造注入。
     *
     * @param rankService 排名查询 Service
     */
    public RankController(RankService rankService) {
        this.rankService = rankService;
    }

    /**
     * 班级排名列表（RANK() OVER (ORDER BY total DESC) 窗口；仅 status=1；
     * 并列总分同名次、后跳号）。
     *
     * @param id 教学班 id
     * @return 排名列表 {studentId, studentName, sno, total, rank, totalCount}
     */
    @Operation(summary = "班级排名（RANK() 窗口；并列同名次后跳号）")
    @GetMapping("/api/rank/class/{id}")
    @RequiresPermission("rank:view")
    public Result<List<RankVO>> classRank(@PathVariable Long id) {
        return Result.ok(rankService.classRank(id));
    }
}
