package com.cqu.gradecloud.biz.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cqu.gradecloud.api.client.ScoreInternalClient;
import com.cqu.gradecloud.api.support.RemoteAuditPublisher;
import com.cqu.gradecloud.biz.dto.ClassPageQuery;
import com.cqu.gradecloud.biz.dto.ClassSaveDTO;
import com.cqu.gradecloud.biz.entity.BizClass;
import com.cqu.gradecloud.biz.entity.BizCourse;
import com.cqu.gradecloud.biz.entity.BizTeacher;
import com.cqu.gradecloud.biz.mapper.BizClassMapper;
import com.cqu.gradecloud.biz.mapper.BizCourseMapper;
import com.cqu.gradecloud.biz.mapper.BizTeacherMapper;
import com.cqu.gradecloud.biz.vo.ClassVO;
import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.common.PageResult;
import com.cqu.gradecloud.common.Result;
import com.cqu.gradecloud.common.RoleCode;
import com.cqu.gradecloud.security.DataScope;
import com.cqu.gradecloud.security.LoginUser;
import com.cqu.gradecloud.security.RequiresPermission;
import com.cqu.gradecloud.security.UserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 教学班管理 Service（运行于 {@code gradecloud-academic}）。
 *
 * @author 20240395严浩睿
 */
@Service
public class ClassService {

    private final BizClassMapper bizClassMapper;
    private final BizCourseMapper bizCourseMapper;
    private final BizTeacherMapper bizTeacherMapper;
    private final ScoreInternalClient scoreInternalClient;
    private final RemoteAuditPublisher auditPublisher;

    public ClassService(BizClassMapper bizClassMapper,
                        BizCourseMapper bizCourseMapper,
                        BizTeacherMapper bizTeacherMapper,
                        ScoreInternalClient scoreInternalClient,
                        RemoteAuditPublisher auditPublisher) {
        this.bizClassMapper = bizClassMapper;
        this.bizCourseMapper = bizCourseMapper;
        this.bizTeacherMapper = bizTeacherMapper;
        this.scoreInternalClient = scoreInternalClient;
        this.auditPublisher = auditPublisher;
    }

    public PageResult<ClassVO> page(ClassPageQuery query) {
        LoginUser user = UserContext.getRequired();
        LambdaQueryWrapper<BizClass> wrapper = new LambdaQueryWrapper<>();
        if (user.getDataScope() != DataScope.ALL) {
            BizTeacher self = bizTeacherMapper.selectOne(
                    new LambdaQueryWrapper<BizTeacher>().eq(BizTeacher::getUserId, user.getUserId()));
            if (self == null) {
                return PageResult.of(Collections.emptyList(), 0, query.getSize(), query.getPage());
            }
            wrapper.eq(BizClass::getTeacherId, self.getId());
        }
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = query.getKeyword().trim();
            wrapper.and(w -> w.like(BizClass::getClassNo, kw).or().like(BizClass::getName, kw));
        }
        if (query.getTerm() != null && !query.getTerm().isBlank()) {
            wrapper.eq(BizClass::getTerm, query.getTerm().trim());
        }
        if (query.getStatus() != null) {
            wrapper.eq(BizClass::getStatus, query.getStatus());
        }
        wrapper.orderByAsc(BizClass::getId);
        Page<BizClass> page =
                bizClassMapper.selectPage(new Page<>(query.getPage(), query.getSize()), wrapper);
        return PageResult.of(assembleVOs(page.getRecords()), page.getTotal(), page.getSize(), page.getCurrent());
    }

    public ClassVO get(Long id) {
        LoginUser user = UserContext.getRequired();
        BizClass clazz = bizClassMapper.selectById(id);
        if (clazz == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "教学班不存在：id=" + id);
        }
        if (user.getDataScope() != DataScope.ALL && user.getRoles().contains(RoleCode.TEACHER)) {
            BizTeacher self = bizTeacherMapper.selectOne(
                    new LambdaQueryWrapper<BizTeacher>().eq(BizTeacher::getUserId, user.getUserId()));
            if (self == null || !self.getId().equals(clazz.getTeacherId())) {
                throw new BizException(ErrorCode.FORBIDDEN, "只能查看本人任教的教学班");
            }
        }
        return assembleVOs(List.of(clazz)).get(0);
    }

    @RequiresPermission("class:create")
    @Transactional
    public ClassVO create(ClassSaveDTO dto) {
        long begin = RemoteAuditPublisher.nowNanos();
        validateStatus(dto.getStatus());
        if (countByClassNo(dto.getClassNo(), null) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "教学班编号已存在：" + dto.getClassNo());
        }
        if (bizCourseMapper.selectById(dto.getCourseId()) == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "课程不存在：id=" + dto.getCourseId());
        }
        if (bizTeacherMapper.selectById(dto.getTeacherId()) == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "教师不存在：id=" + dto.getTeacherId());
        }
        BizClass clazz = new BizClass();
        clazz.setClassNo(dto.getClassNo());
        clazz.setName(dto.getName());
        clazz.setCourseId(dto.getCourseId());
        clazz.setTeacherId(dto.getTeacherId());
        clazz.setTerm(dto.getTerm());
        clazz.setCapacity(dto.getCapacity());
        clazz.setStatus(dto.getStatus() == null ? 1 : dto.getStatus());
        bizClassMapper.insert(clazz);
        auditPublisher.publishSuccess("biz", "class.create",
                "classNo=" + clazz.getClassNo() + ",classId=" + clazz.getId(), begin);
        return assembleVOs(List.of(clazz)).get(0);
    }

    @RequiresPermission("class:update")
    @Transactional
    public ClassVO update(Long id, ClassSaveDTO dto) {
        long begin = RemoteAuditPublisher.nowNanos();
        BizClass clazz = bizClassMapper.selectById(id);
        if (clazz == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "教学班不存在：id=" + id);
        }
        validateStatus(dto.getStatus());
        if (countByClassNo(dto.getClassNo(), id) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "教学班编号已存在：" + dto.getClassNo());
        }
        if (bizCourseMapper.selectById(dto.getCourseId()) == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "课程不存在：id=" + dto.getCourseId());
        }
        if (bizTeacherMapper.selectById(dto.getTeacherId()) == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "教师不存在：id=" + dto.getTeacherId());
        }
        clazz.setClassNo(dto.getClassNo());
        clazz.setName(dto.getName());
        clazz.setCourseId(dto.getCourseId());
        clazz.setTeacherId(dto.getTeacherId());
        clazz.setTerm(dto.getTerm());
        clazz.setCapacity(dto.getCapacity());
        if (dto.getStatus() != null) {
            clazz.setStatus(dto.getStatus());
        }
        bizClassMapper.updateById(clazz);
        auditPublisher.publishSuccess("biz", "class.update",
                "classNo=" + clazz.getClassNo() + ",classId=" + id, begin);
        return assembleVOs(List.of(clazz)).get(0);
    }

    @RequiresPermission("class:delete")
    @Transactional
    public void delete(Long id) {
        long begin = RemoteAuditPublisher.nowNanos();
        BizClass clazz = bizClassMapper.selectById(id);
        if (clazz == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "教学班不存在：id=" + id);
        }
        Result<Long> refRes = scoreInternalClient.countByClass(id);
        if (refRes == null || refRes.getCode() != 0 || refRes.getData() == null) {
            throw new BizException(ErrorCode.SERVICE_UNAVAILABLE, "成绩服务校验不可用，暂不允许删除教学班");
        }
        if (refRes.getData() > 0) {
            throw new BizException(ErrorCode.CONFLICT,
                    "教学班存在 " + refRes.getData() + " 条选课/成绩记录，禁止删除");
        }
        bizClassMapper.deleteById(id);
        auditPublisher.publishSuccess("biz", "class.delete",
                "classNo=" + clazz.getClassNo() + ",classId=" + id, begin);
    }

    private List<ClassVO> assembleVOs(List<BizClass> classes) {
        if (classes.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> courseIds = classes.stream().map(BizClass::getCourseId).collect(Collectors.toSet());
        Set<Long> teacherIds = classes.stream().map(BizClass::getTeacherId).collect(Collectors.toSet());
        Map<Long, BizCourse> courseMap = bizCourseMapper.selectBatchIds(courseIds).stream()
                .collect(Collectors.toMap(BizCourse::getId, Function.identity(), (a, b) -> a));
        Map<Long, BizTeacher> teacherMap = bizTeacherMapper.selectBatchIds(teacherIds).stream()
                .collect(Collectors.toMap(BizTeacher::getId, Function.identity(), (a, b) -> a));

        List<ClassVO> result = new ArrayList<>(classes.size());
        for (BizClass c : classes) {
            ClassVO vo = new ClassVO();
            vo.setId(c.getId());
            vo.setClassNo(c.getClassNo());
            vo.setName(c.getName());
            vo.setCourseId(c.getCourseId());
            BizCourse co = courseMap.get(c.getCourseId());
            vo.setCourseName(co == null ? null : co.getName());
            vo.setTeacherId(c.getTeacherId());
            BizTeacher te = teacherMap.get(c.getTeacherId());
            vo.setTeacherName(te == null ? null : te.getName());
            vo.setTerm(c.getTerm());
            vo.setCapacity(c.getCapacity());
            vo.setEnrolledCount(0L);
            vo.setStatus(c.getStatus());
            vo.setCreatedAt(c.getCreatedAt());
            result.add(vo);
        }
        return result;
    }

    private long countByClassNo(String classNo, Long excludeId) {
        LambdaQueryWrapper<BizClass> w = new LambdaQueryWrapper<BizClass>().eq(BizClass::getClassNo, classNo);
        if (excludeId != null) {
            w.ne(BizClass::getId, excludeId);
        }
        return bizClassMapper.selectCount(w);
    }

    private void validateStatus(Integer status) {
        if (status != null && status != 0 && status != 1) {
            throw new BizException(ErrorCode.BAD_REQUEST, "status 仅支持 1（开课中）/0（已结课）");
        }
    }
}
