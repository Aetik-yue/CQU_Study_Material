package com.cqu.gradecloud.api.client;

import com.cqu.gradecloud.api.dto.*;
import com.cqu.gradecloud.api.fallback.AcademicInternalClientFallbackFactory;
import com.cqu.gradecloud.common.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 教务基础数据微服务（{@code gradecloud-academic}）OpenFeign 内部调用契约。
 *
 * @author 20240395严浩睿
 */
@FeignClient(name = "gradecloud-academic", contextId = "academicInternalClient",
        fallbackFactory = AcademicInternalClientFallbackFactory.class)
public interface AcademicInternalClient {

    @GetMapping("/internal/academic/students/by-user/{userId}")
    Result<StudentMetaDTO> getStudentByUserId(@PathVariable("userId") Long userId);

    @GetMapping("/internal/academic/students/by-sno/{sno}")
    Result<StudentMetaDTO> getStudentBySno(@PathVariable("sno") String sno);

    @GetMapping("/internal/academic/students/{id}")
    Result<StudentMetaDTO> getStudentById(@PathVariable("id") Long id);

    @PostMapping("/internal/academic/students/batch")
    Result<List<StudentMetaDTO>> getStudentsByIds(@RequestBody List<Long> ids);

    @GetMapping("/internal/academic/students/admin-class")
    Result<List<StudentMetaDTO>> getStudentsByAdminClass(@RequestParam("adminClass") String adminClass);

    @GetMapping("/internal/academic/teachers/by-user/{userId}")
    Result<TeacherMetaDTO> getTeacherByUserId(@PathVariable("userId") Long userId);

    @GetMapping("/internal/academic/classes/by-teacher/{teacherId}")
    Result<List<ClassMetaDTO>> getClassesByTeacherId(@PathVariable("teacherId") Long teacherId);

    @GetMapping("/internal/academic/classes/{id}")
    Result<ClassMetaDTO> getClassById(@PathVariable("id") Long id);

    @GetMapping("/internal/academic/classes/all")
    Result<List<ClassMetaDTO>> getAllClasses();

    @PostMapping("/internal/academic/classes/batch")
    Result<List<ClassMetaDTO>> getClassesByIds(@RequestBody List<Long> ids);

    @GetMapping("/internal/academic/counts")
    Result<AcademicCountsDTO> getCounts();
}
