package com.cqu.gradecloud.biz.score.controller;

import com.cqu.gradecloud.biz.score.service.RankService;
import com.cqu.gradecloud.biz.score.vo.GpaRankVO;
import com.cqu.gradecloud.biz.score.vo.MyScoreVO;
import com.cqu.gradecloud.common.Result;
import com.cqu.gradecloud.security.RequiresPermission;
import com.cqu.gradecloud.stats.vo.RadarVO;
import org.springframework.web.bind.annotation.GetMapping;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 学生端本人成绩接口（M5.3，权限码 my:score，STUDENT）。
 *
 * <p>双登记（坑 30）：URL 级 ^/api/my(/.*)?$ GET → my:score 与
 * ^/api/rank/gpa$ GET → my:score（特例，排在 rank 泛规则之前——学生 GPA
 * 名次走 my:score，rank:view 仅 TEACHER/ADMIN），本类方法同码登记；
 * M5 契约补齐新增 ^/api/my/radar$ GET → my:score 特例（排在 my 泛规则
 * 之前，行为与泛规则等价，显式登记防泛规则未来改码时漏覆盖学生雷达）。</p>
 *
 * <p>隐私口径（契约钉死）：my/scores 的 rank/totalCount 仅 status=1 时计算
 * 返回，草稿恒 null——学生看不到未发布课程的名次；my/radar 的 studentId
 * 一律取登录态本人档案 id，不信任任何请求参数。</p>
 *
 * @author 20240395严浩睿
 */
@Tag(name = "profile", description = "学生端我的数据：我的成绩/GPA 名次/本人雷达")
@RestController
public class MyScoreController {

    /** 排名查询 Service（本人成绩单 + GPA 排名同源） */
    private final RankService rankService;

    /**
     * 构造注入。
     *
     * @param rankService 排名查询 Service
     */
    public MyScoreController(RankService rankService) {
        this.rankService = rankService;
    }

    /**
     * 本人成绩单（studentId 由登录账号反查，不信任请求参数；
     * 含草稿行，草稿 rank/totalCount 为 null）。
     *
     * @return 本人全部选课成绩行
     */
    @Operation(summary = "本人成绩单（草稿 rank 恒 null；隐私口径）")
    @GetMapping("/api/my/scores")
    @RequiresPermission("my:score")
    public Result<List<MyScoreVO>> myScores() {
        return Result.ok(rankService.myScores());
    }

    /**
     * 本人行政班 GPA 排名（GPA = Sigma(绩点 x 学分) / Sigma(学分)，仅 status=1；
     * neighbors 前后各 1 人姓名脱敏首字 + *）。
     *
     * @return GPA 排名 VO
     */
    @Operation(summary = "本人行政班 GPA 排名（邻居姓名脱敏）")
    @GetMapping("/api/rank/gpa")
    @RequiresPermission("my:score")
    public Result<GpaRankVO> gpaRank() {
        return Result.ok(rankService.gpaRank());
    }

    /**
     * 学生本人四分项雷达（M5 契约补齐新增；GET /api/my/radar）。
     *
     * <p>与 GET /api/stats/radar/{studentId}（stats:view，教师 analysis 页查
     * 指定学生）不同：本端点面向 STUDENT 本人，studentId 由后端从登录态反查
     * 本人档案解析（不信任请求参数），返回同一 RadarVO 契约
     * {indicators, student, classAvg}。</p>
     *
     * @return 本人雷达数据 VO
     */
    @Operation(summary = "本人四分项雷达（studentId 取登录态，不信任参数）")
    @GetMapping("/api/my/radar")
    @RequiresPermission("my:score")
    public Result<RadarVO> myRadar() {
        return Result.ok(rankService.myRadar());
    }
}
