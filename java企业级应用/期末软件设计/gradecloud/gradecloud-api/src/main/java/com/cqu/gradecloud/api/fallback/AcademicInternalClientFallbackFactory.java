package com.cqu.gradecloud.api.fallback;

import com.cqu.gradecloud.api.client.AcademicInternalClient;
import com.cqu.gradecloud.api.dto.*;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.common.Result;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;

/**
 * {@link AcademicInternalClient} Resilience4j 熔断降级工厂。
 *
 * @author 20240395严浩睿
 */
@Component
public class AcademicInternalClientFallbackFactory implements FallbackFactory<AcademicInternalClient> {

    private static final Logger log = LoggerFactory.getLogger(AcademicInternalClientFallbackFactory.class);

    @Override
    public AcademicInternalClient create(Throwable cause) {
        log.warn("[Resilience4j Fallback] gradecloud-academic 调用触发降级: {}", cause.getMessage());
        return new AcademicInternalClient() {
            @Override
            public Result<StudentMetaDTO> getStudentByUserId(Long userId) {
                return Result.fail(ErrorCode.SERVICE_UNAVAILABLE, "教务服务不可用（熔断降级）");
            }
            @Override
            public Result<StudentMetaDTO> getStudentBySno(String sno) {
                return Result.fail(ErrorCode.SERVICE_UNAVAILABLE, "教务服务不可用（熔断降级）");
            }
            @Override
            public Result<StudentMetaDTO> getStudentById(Long id) {
                return Result.fail(ErrorCode.SERVICE_UNAVAILABLE, "教务服务不可用（熔断降级）");
            }
            @Override
            public Result<List<StudentMetaDTO>> getStudentsByIds(List<Long> ids) {
                return Result.ok("教务服务降级空集合", Collections.emptyList());
            }
            @Override
            public Result<List<StudentMetaDTO>> getStudentsByAdminClass(String adminClass) {
                return Result.ok("教务服务降级空集合", Collections.emptyList());
            }
            @Override
            public Result<TeacherMetaDTO> getTeacherByUserId(Long userId) {
                return Result.fail(ErrorCode.SERVICE_UNAVAILABLE, "教务服务不可用（熔断降级）");
            }
            @Override
            public Result<List<ClassMetaDTO>> getClassesByTeacherId(Long teacherId) {
                return Result.ok("教务服务降级空集合", Collections.emptyList());
            }
            @Override
            public Result<ClassMetaDTO> getClassById(Long id) {
                return Result.fail(ErrorCode.SERVICE_UNAVAILABLE, "教务服务不可用（熔断降级）");
            }
            @Override
            public Result<List<ClassMetaDTO>> getAllClasses() {
                return Result.ok("教务服务降级空集合", Collections.emptyList());
            }
            @Override
            public Result<List<ClassMetaDTO>> getClassesByIds(List<Long> ids) {
                return Result.ok("教务服务降级空集合", Collections.emptyList());
            }
            @Override
            public Result<AcademicCountsDTO> getCounts() {
                return Result.ok("教务统计已降级", new AcademicCountsDTO());
            }
        };
    }
}
