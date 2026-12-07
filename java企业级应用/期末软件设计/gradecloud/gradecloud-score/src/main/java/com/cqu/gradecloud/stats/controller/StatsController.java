package com.cqu.gradecloud.stats.controller;

import com.cqu.gradecloud.common.Result;
import com.cqu.gradecloud.security.RequiresPermission;
import com.cqu.gradecloud.stats.service.StatsService;
import com.cqu.gradecloud.stats.vo.ClassCompareVO;
import com.cqu.gradecloud.stats.vo.ClassStatsVO;
import com.cqu.gradecloud.stats.vo.RadarVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 统计分析接口（M5.4，权限码 stats:view，TEACHER/ADMIN）。
 *
 * <p>双登记（坑 30）：URL 级由 PermissionInterceptor 泛规则
 * ^/api/stats(/.*)?$ GET → stats:view 拦截，本类方法以同码
 * @RequiresPermission 登记。统计是只读聚合，不审计。</p>
 *
 * <p>包结构说明（契约交付物允许分设）：stats+rank 分设——本包收全部统计端点
 * （radar 四项对比/班级直方图/大屏对比，聚合只读视角），rank 端点在
 * biz/score 包（RankController 班级排名、MyScoreController 学生本人成绩单与
 * GPA 名次），二者权限码不同（stats:view vs rank:view vs my:score），
 * 分包使 URL 规则表各条泛规则与包结构一一对应。</p>
 *
 * @author 20240395严浩睿
 */
@Tag(name = "stats", description = "成绩分析统计：班级统计/雷达/大屏")
@RestController
public class StatsController {

    /** 统计分析 Service */
    private final StatsService statsService;

    /**
     * 构造注入。
     *
     * @param statsService 统计分析 Service
     */
    public StatsController(StatsService statsService) {
        this.statsService = statsService;
    }

    /**
     * 雷达图数据对（学生四分项 vs 班级均值；student 某项全缺失为 null 容错）。
     *
     * @param studentId 学生档案 id（TEACHER 限任教班学生 / ADMIN 放行）
     * @return 雷达数据 VO
     */
    @Operation(summary = "指定学生四分项雷达（教师端，stats:view）")
    @GetMapping("/api/stats/radar/{studentId}")
    @RequiresPermission("stats:view")
    public Result<RadarVO> radar(@PathVariable Long studentId) {
        return Result.ok(statsService.radar(studentId));
    }

    /**
     * 班级成绩统计（直方图五段分箱 + 平均分/及格率/优秀率；仅 status=1；
     * rate 百分数两位小数）。
     *
     * @param id 教学班 id
     * @return 班级统计 VO
     */
    @Operation(summary = "班级成绩统计（avg/max/min/及格率/优秀率）")
    @GetMapping("/api/stats/class/{id}")
    @RequiresPermission("stats:view")
    public Result<ClassStatsVO> classStats(@PathVariable Long id) {
        return Result.ok(statsService.classStats(id));
    }

    /**
     * 全部教学班已发布成绩对比（大屏深色主题数据源；含每班 Top10）。
     *
     * @return 班级对比列表
     */
    @Operation(summary = "大屏对比聚合（全部教学班 + 每班 Top10）")
    @GetMapping("/api/stats/bigscreen")
    @RequiresPermission("stats:view")
    public Result<List<ClassCompareVO>> bigscreen() {
        return Result.ok(statsService.bigscreen());
    }
}
