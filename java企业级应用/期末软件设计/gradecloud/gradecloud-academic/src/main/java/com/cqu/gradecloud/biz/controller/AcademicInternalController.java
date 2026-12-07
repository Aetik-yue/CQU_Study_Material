package com.cqu.gradecloud.biz.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cqu.gradecloud.api.dto.*;
import com.cqu.gradecloud.biz.entity.BizClass;
import com.cqu.gradecloud.biz.entity.BizCourse;
import com.cqu.gradecloud.biz.entity.BizStudent;
import com.cqu.gradecloud.biz.entity.BizTeacher;
import com.cqu.gradecloud.biz.mapper.BizClassMapper;
import com.cqu.gradecloud.biz.mapper.BizCourseMapper;
import com.cqu.gradecloud.biz.mapper.BizStudentMapper;
import com.cqu.gradecloud.biz.mapper.BizTeacherMapper;
import com.cqu.gradecloud.common.Result;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * {@code gradecloud-academic} 对内主数据批量查询控制器（供 {@code gradecloud-score} OpenFeign 聚合）。
 *
 * @author 20240395严浩睿
 */
@RestController
@RequestMapping("/internal/academic")
public class AcademicInternalController {

    private final BizStudentMapper studentMapper;
    private final BizTeacherMapper teacherMapper;
    private final BizCourseMapper courseMapper;
    private final BizClassMapper classMapper;

    public AcademicInternalController(BizStudentMapper studentMapper,
                                      BizTeacherMapper teacherMapper,
                                      BizCourseMapper courseMapper,
                                      BizClassMapper classMapper) {
        this.studentMapper = studentMapper;
        this.teacherMapper = teacherMapper;
        this.courseMapper = courseMapper;
        this.classMapper = classMapper;
    }

    @GetMapping("/students/by-user/{userId}")
    public Result<StudentMetaDTO> getStudentByUserId(@PathVariable Long userId) {
        BizStudent s = studentMapper.selectOne(
                new LambdaQueryWrapper<BizStudent>().eq(BizStudent::getUserId, userId));
        return Result.ok(s == null ? null : toStudentDTO(s));
    }

    @GetMapping("/students/by-sno/{sno}")
    public Result<StudentMetaDTO> getStudentBySno(@PathVariable String sno) {
        BizStudent s = studentMapper.selectOne(
                new LambdaQueryWrapper<BizStudent>().eq(BizStudent::getSno, sno));
        return Result.ok(s == null ? null : toStudentDTO(s));
    }

    @GetMapping("/students/{id}")
    public Result<StudentMetaDTO> getStudentById(@PathVariable Long id) {
        BizStudent s = studentMapper.selectById(id);
        return Result.ok(s == null ? null : toStudentDTO(s));
    }

    @PostMapping("/students/batch")
    public Result<List<StudentMetaDTO>> getStudentsByIds(@RequestBody List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Result.ok(Collections.emptyList());
        }
        return Result.ok(studentMapper.selectBatchIds(ids).stream()
                .map(this::toStudentDTO).collect(Collectors.toList()));
    }

    @GetMapping("/students/admin-class")
    public Result<List<StudentMetaDTO>> getStudentsByAdminClass(@RequestParam String adminClass) {
        List<BizStudent> list = studentMapper.selectList(
                new LambdaQueryWrapper<BizStudent>().eq(BizStudent::getAdminClass, adminClass));
        return Result.ok(list.stream().map(this::toStudentDTO).collect(Collectors.toList()));
    }

    @GetMapping("/teachers/by-user/{userId}")
    public Result<TeacherMetaDTO> getTeacherByUserId(@PathVariable Long userId) {
        BizTeacher t = teacherMapper.selectOne(
                new LambdaQueryWrapper<BizTeacher>().eq(BizTeacher::getUserId, userId));
        return Result.ok(t == null ? null : toTeacherDTO(t));
    }

    @GetMapping("/classes/by-teacher/{teacherId}")
    public Result<List<ClassMetaDTO>> getClassesByTeacherId(@PathVariable Long teacherId) {
        List<BizClass> classes = classMapper.selectList(
                new LambdaQueryWrapper<BizClass>().eq(BizClass::getTeacherId, teacherId).orderByAsc(BizClass::getId));
        return Result.ok(toClassDTOs(classes));
    }

    @GetMapping("/classes/{id}")
    public Result<ClassMetaDTO> getClassById(@PathVariable Long id) {
        BizClass c = classMapper.selectById(id);
        if (c == null) {
            return Result.ok(null);
        }
        return Result.ok(toClassDTOs(List.of(c)).get(0));
    }

    @GetMapping("/classes/all")
    public Result<List<ClassMetaDTO>> getAllClasses() {
        List<BizClass> classes = classMapper.selectList(
                new LambdaQueryWrapper<BizClass>().orderByAsc(BizClass::getId));
        return Result.ok(toClassDTOs(classes));
    }

    @PostMapping("/classes/batch")
    public Result<List<ClassMetaDTO>> getClassesByIds(@RequestBody List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Result.ok(Collections.emptyList());
        }
        return Result.ok(toClassDTOs(classMapper.selectBatchIds(ids)));
    }

    @GetMapping("/counts")
    public Result<AcademicCountsDTO> getCounts() {
        AcademicCountsDTO dto = new AcademicCountsDTO();
        dto.setStudentCount(studentMapper.selectCount(null));
        dto.setTeacherCount(teacherMapper.selectCount(null));
        dto.setCourseCount(courseMapper.selectCount(null));
        dto.setClassCount(classMapper.selectCount(null));
        return Result.ok(dto);
    }

    private StudentMetaDTO toStudentDTO(BizStudent s) {
        StudentMetaDTO d = new StudentMetaDTO();
        d.setId(s.getId());
        d.setSno(s.getSno());
        d.setName(s.getName());
        d.setMajor(s.getMajor());
        d.setAdminClass(s.getAdminClass());
        d.setUserId(s.getUserId());
        return d;
    }

    private TeacherMetaDTO toTeacherDTO(BizTeacher t) {
        TeacherMetaDTO d = new TeacherMetaDTO();
        d.setId(t.getId());
        d.setTno(t.getTno());
        d.setName(t.getName());
        d.setTitle(t.getTitle());
        d.setDept(t.getDept());
        d.setUserId(t.getUserId());
        return d;
    }

    private List<ClassMetaDTO> toClassDTOs(List<BizClass> classes) {
        if (classes.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> courseIds = classes.stream().map(BizClass::getCourseId).collect(Collectors.toSet());
        Set<Long> teacherIds = classes.stream().map(BizClass::getTeacherId).collect(Collectors.toSet());
        Map<Long, BizCourse> cmap = courseMapper.selectBatchIds(courseIds).stream()
                .collect(Collectors.toMap(BizCourse::getId, Function.identity(), (a, b) -> a));
        Map<Long, BizTeacher> tmap = teacherMapper.selectBatchIds(teacherIds).stream()
                .collect(Collectors.toMap(BizTeacher::getId, Function.identity(), (a, b) -> a));
        List<ClassMetaDTO> out = new ArrayList<>(classes.size());
        for (BizClass c : classes) {
            ClassMetaDTO d = new ClassMetaDTO();
            d.setId(c.getId());
            d.setClassNo(c.getClassNo());
            d.setName(c.getName());
            d.setCourseId(c.getCourseId());
            BizCourse co = cmap.get(c.getCourseId());
            if (co != null) {
                d.setCourseName(co.getName());
                d.setCno(co.getCno());
                d.setCredit(co.getCredit());
                d.setCourseType(co.getCourseType());
            }
            d.setTeacherId(c.getTeacherId());
            BizTeacher te = tmap.get(c.getTeacherId());
            if (te != null) {
                d.setTeacherName(te.getName());
            }
            d.setTerm(c.getTerm());
            d.setCapacity(c.getCapacity());
            d.setStatus(c.getStatus());
            out.add(d);
        }
        return out;
    }
}
