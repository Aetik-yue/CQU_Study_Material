package com.cqu.gradecloud.api.fallback;

import com.cqu.gradecloud.api.client.ScoreInternalClient;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.common.Result;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

/**
 * {@link ScoreInternalClient} 熔断降级工厂：删除守卫失败时按保守安全策略返回 503，防止误删仍有成绩记录的主数据。
 *
 * @author 20240395严浩睿
 */
@Component
public class ScoreInternalClientFallbackFactory implements FallbackFactory<ScoreInternalClient> {

    private static final Logger log = LoggerFactory.getLogger(ScoreInternalClientFallbackFactory.class);

    @Override
    public ScoreInternalClient create(Throwable cause) {
        log.warn("[Resilience4j Fallback] gradecloud-score 引用守卫降级: {}", cause.getMessage());
        return new ScoreInternalClient() {
            @Override
            public Result<Long> countByStudent(Long studentId) {
                return Result.fail(ErrorCode.SERVICE_UNAVAILABLE, "成绩服务暂不可用，拒绝执行删除校验");
            }

            @Override
            public Result<Long> countByClass(Long classId) {
                return Result.fail(ErrorCode.SERVICE_UNAVAILABLE, "成绩服务暂不可用，拒绝执行删除校验");
            }
        };
    }
}
