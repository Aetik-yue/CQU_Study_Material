package com.cqu.gradecloud.api.client;

import com.cqu.gradecloud.api.fallback.ScoreInternalClientFallbackFactory;
import com.cqu.gradecloud.common.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * 成绩计算服务（{@code gradecloud-score}）OpenFeign 内部调用契约（供 academic 删除前校验引用完整性）。
 *
 * @author 20240395严浩睿
 */
@FeignClient(name = "gradecloud-score", contextId = "scoreInternalClient",
        fallbackFactory = ScoreInternalClientFallbackFactory.class)
public interface ScoreInternalClient {

    /** 统计学生在成绩库中的选课/成绩记录数（删除学生前守卫） */
    @GetMapping("/internal/scores/count-by-student/{studentId}")
    Result<Long> countByStudent(@PathVariable("studentId") Long studentId);

    /** 统计教学班在成绩库中的选课/成绩记录数（删除教学班前守卫） */
    @GetMapping("/internal/scores/count-by-class/{classId}")
    Result<Long> countByClass(@PathVariable("classId") Long classId);
}
