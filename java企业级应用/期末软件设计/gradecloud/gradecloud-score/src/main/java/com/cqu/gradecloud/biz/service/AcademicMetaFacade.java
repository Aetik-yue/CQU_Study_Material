package com.cqu.gradecloud.biz.service;

import com.cqu.gradecloud.api.client.AcademicInternalClient;
import com.cqu.gradecloud.api.dto.*;
import com.cqu.gradecloud.common.Result;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 教务元数据远程聚合门面（封装 {@link AcademicInternalClient} 批量查询与空集合容错）。
 *
 * @author 20240395严浩睿
 */
@Service
public class AcademicMetaFacade {

    private final AcademicInternalClient academicClient;

    public AcademicMetaFacade(AcademicInternalClient academicClient) {
        this.academicClient = academicClient;
    }

    public StudentMetaDTO getStudentByUserId(Long userId) {
        Result<StudentMetaDTO> r = academicClient.getStudentByUserId(userId);
        return r != null && r.getCode() == 0 ? r.getData() : null;
    }

    public StudentMetaDTO getStudentBySno(String sno) {
        Result<StudentMetaDTO> r = academicClient.getStudentBySno(sno);
        return r != null && r.getCode() == 0 ? r.getData() : null;
    }

    public StudentMetaDTO getStudentById(Long id) {
        Result<StudentMetaDTO> r = academicClient.getStudentById(id);
        return r != null && r.getCode() == 0 ? r.getData() : null;
    }

    public Map<Long, StudentMetaDTO> mapStudents(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) return Map.of();
        Result<List<StudentMetaDTO>> r = academicClient.getStudentsByIds(new ArrayList<>(new LinkedHashSet<>(ids)));
        if (r == null || r.getCode() != 0 || r.getData() == null) return Map.of();
        return r.getData().stream().collect(Collectors.toMap(StudentMetaDTO::getId, Function.identity(), (a, b) -> a));
    }

    public List<StudentMetaDTO> listStudentsByAdminClass(String adminClass) {
        Result<List<StudentMetaDTO>> r = academicClient.getStudentsByAdminClass(adminClass);
        return r != null && r.getCode() == 0 && r.getData() != null ? r.getData() : List.of();
    }

    public TeacherMetaDTO getTeacherByUserId(Long userId) {
        Result<TeacherMetaDTO> r = academicClient.getTeacherByUserId(userId);
        return r != null && r.getCode() == 0 ? r.getData() : null;
    }

    public List<ClassMetaDTO> listClassesByTeacherId(Long teacherId) {
        Result<List<ClassMetaDTO>> r = academicClient.getClassesByTeacherId(teacherId);
        return r != null && r.getCode() == 0 && r.getData() != null ? r.getData() : List.of();
    }

    public ClassMetaDTO getClassById(Long id) {
        Result<ClassMetaDTO> r = academicClient.getClassById(id);
        return r != null && r.getCode() == 0 ? r.getData() : null;
    }

    public List<ClassMetaDTO> listAllClasses() {
        Result<List<ClassMetaDTO>> r = academicClient.getAllClasses();
        return r != null && r.getCode() == 0 && r.getData() != null ? r.getData() : List.of();
    }

    public Map<Long, ClassMetaDTO> mapClasses(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) return Map.of();
        Result<List<ClassMetaDTO>> r = academicClient.getClassesByIds(new ArrayList<>(new LinkedHashSet<>(ids)));
        if (r == null || r.getCode() != 0 || r.getData() == null) return Map.of();
        return r.getData().stream().collect(Collectors.toMap(ClassMetaDTO::getId, Function.identity(), (a, b) -> a));
    }

    public AcademicCountsDTO getCounts() {
        Result<AcademicCountsDTO> r = academicClient.getCounts();
        return r != null && r.getCode() == 0 && r.getData() != null ? r.getData() : new AcademicCountsDTO();
    }
}
