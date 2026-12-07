package com.cqu.gradecloud.biz.score.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cqu.gradecloud.biz.entity.BizScore;
import com.cqu.gradecloud.biz.mapper.BizScoreMapper;
import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.common.Result;
import org.springframework.web.bind.annotation.*;

/**
 * {@code gradecloud-score} 对内服务接口（引用完整性守卫 + 网关熔断演练探针）。
 *
 * @author 20240395严浩睿
 */
@RestController
@RequestMapping("/internal/scores")
public class ScoreInternalController {

    private final BizScoreMapper bizScoreMapper;

    public ScoreInternalController(BizScoreMapper bizScoreMapper) {
        this.bizScoreMapper = bizScoreMapper;
    }

    /**
     * 统计指定学生在成绩库中的选课/成绩记录数（供 academic 删除前守卫）。
     */
    @GetMapping("/count-by-student/{studentId}")
    public Result<Long> countByStudent(@PathVariable Long studentId) {
        long cnt = bizScoreMapper.selectCount(
                new LambdaQueryWrapper<BizScore>().eq(BizScore::getStudentId, studentId));
        return Result.ok(cnt);
    }

    /**
     * 统计指定教学班在成绩库中的选课/成绩记录数（供 academic 删除前守卫）。
     */
    @GetMapping("/count-by-class/{classId}")
    public Result<Long> countByClass(@PathVariable Long classId) {
        long cnt = bizScoreMapper.selectCount(
                new LambdaQueryWrapper<BizScore>().eq(BizScore::getClassId, classId));
        return Result.ok(cnt);
    }

    /**
     * 网关 Resilience4j 熔断演练探针（支持模拟下游 503 故障注入）。
     */
    @GetMapping("/health-probe")
    public Result<String> healthProbe(@RequestParam(defaultValue = "false") boolean simulateFailure) {
        if (simulateFailure) {
            throw new BizException(ErrorCode.SERVICE_UNAVAILABLE, "模拟成绩服务故障注入（触发网关熔断）");
        }
        return Result.ok("gradecloud-score healthy", "OK");
    }
}
