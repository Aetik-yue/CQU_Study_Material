package com.cqu.gradecloud.biz.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cqu.gradecloud.api.client.AuthInternalClient;
import com.cqu.gradecloud.api.client.ScoreInternalClient;
import com.cqu.gradecloud.api.dto.BoundAccountCreateReq;
import com.cqu.gradecloud.api.dto.BoundPasswordResetReq;
import com.cqu.gradecloud.api.support.RemoteAuditPublisher;
import com.cqu.gradecloud.biz.dto.ResetPasswordDTO;
import com.cqu.gradecloud.biz.dto.StudentPageQuery;
import com.cqu.gradecloud.biz.dto.StudentSaveDTO;
import com.cqu.gradecloud.biz.dto.StudentUpdateDTO;
import com.cqu.gradecloud.biz.entity.BizStudent;
import com.cqu.gradecloud.biz.mapper.BizStudentMapper;
import com.cqu.gradecloud.biz.vo.StudentVO;
import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.common.PageResult;
import com.cqu.gradecloud.common.Result;
import com.cqu.gradecloud.security.RequiresPermission;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 学生主数据管理 Service（运行于 {@code gradecloud-academic}）。
 *
 * <p>跨库协同策略：</p>
 * <ul>
 *   <li>创建学生并绑定登录账号时，通过 {@link AuthInternalClient#createBoundAccount} 远程建号；
 *       若本地写库异常，catch 后立即触发补偿接口 {@link AuthInternalClient#deleteBoundAccount}（Saga 补偿模式）；</li>
 *   <li>删除学生前通过 {@link ScoreInternalClient#countByStudent} 跨服务核验成绩库引用完整性，
 *       有成绩记录禁删（409），成绩服务不可用时保守拒绝（503）。</li>
 * </ul>
 *
 * @author 20240395严浩睿
 */
@Service
public class StudentService {

    private final BizStudentMapper bizStudentMapper;
    private final AuthInternalClient authInternalClient;
    private final ScoreInternalClient scoreInternalClient;
    private final RemoteAuditPublisher auditPublisher;

    public StudentService(BizStudentMapper bizStudentMapper,
                          AuthInternalClient authInternalClient,
                          ScoreInternalClient scoreInternalClient,
                          RemoteAuditPublisher auditPublisher) {
        this.bizStudentMapper = bizStudentMapper;
        this.authInternalClient = authInternalClient;
        this.scoreInternalClient = scoreInternalClient;
        this.auditPublisher = auditPublisher;
    }

    public PageResult<StudentVO> page(StudentPageQuery query) {
        LambdaQueryWrapper<BizStudent> wrapper = new LambdaQueryWrapper<>();
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = query.getKeyword().trim();
            wrapper.and(w -> w.like(BizStudent::getSno, kw).or().like(BizStudent::getName, kw));
        }
        if (query.getAdminClass() != null && !query.getAdminClass().isBlank()) {
            wrapper.eq(BizStudent::getAdminClass, query.getAdminClass().trim());
        }
        if (query.getStatus() != null) {
            wrapper.eq(BizStudent::getStatus, query.getStatus());
        }
        wrapper.orderByAsc(BizStudent::getId);
        Page<BizStudent> page =
                bizStudentMapper.selectPage(new Page<>(query.getPage(), query.getSize()), wrapper);

        List<StudentVO> records = page.getRecords().stream()
                .map(s -> toVO(s, s.getUserId() == null ? null : ("uid#" + s.getUserId())))
                .collect(Collectors.toList());
        return PageResult.of(records, page.getTotal(), page.getSize(), page.getCurrent());
    }

    @RequiresPermission("student:create")
    @Transactional
    public StudentVO create(StudentSaveDTO dto) {
        long begin = RemoteAuditPublisher.nowNanos();
        validateGender(dto.getGender());
        validateStatus(dto.getStatus());
        if (countBySno(dto.getSno(), null) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "学号已存在：" + dto.getSno());
        }
        BizStudent student = new BizStudent();
        student.setSno(dto.getSno());
        student.setName(dto.getName());
        student.setGender(dto.getGender() == null ? 1 : dto.getGender());
        student.setMajor(dto.getMajor());
        student.setAdminClass(dto.getAdminClass());
        student.setPhone(dto.getPhone());
        student.setStatus(dto.getStatus() == null ? 1 : dto.getStatus());

        Long createdAccountId = null;
        String boundName = null;
        if (dto.getBindUsername() != null && !dto.getBindUsername().isBlank()) {
            if (dto.getBindPassword() == null || dto.getBindPassword().isBlank()) {
                throw new BizException(ErrorCode.BAD_REQUEST, "绑定账号时 bindPassword 不能为空");
            }
            Result<Long> res = authInternalClient.createBoundAccount(
                    new BoundAccountCreateReq(dto.getBindUsername(), dto.getBindPassword(), dto.getName(), "STUDENT"));
            if (res == null || res.getCode() != 0 || res.getData() == null) {
                throw new BizException(ErrorCode.from(res == null ? 503 : res.getCode()),
                        res == null ? "认证服务不可用" : res.getMessage());
            }
            createdAccountId = res.getData();
            boundName = dto.getBindUsername();
            student.setUserId(createdAccountId);
        }

        try {
            bizStudentMapper.insert(student);
        } catch (RuntimeException ex) {
            if (createdAccountId != null) {
                // Saga 补偿：本地建档失败时撤销远程刚创建的登录账号
                authInternalClient.deleteBoundAccount(createdAccountId);
            }
            throw ex;
        }
        auditPublisher.publishSuccess("biz", "student.create",
                "sno=" + student.getSno() + ",studentId=" + student.getId(), begin);
        return toVO(student, boundName);
    }

    @RequiresPermission("student:update")
    @Transactional
    public StudentVO update(Long id, StudentUpdateDTO dto) {
        long begin = RemoteAuditPublisher.nowNanos();
        BizStudent student = requireStudent(id);
        validateGender(dto.getGender());
        validateStatus(dto.getStatus());
        if (countBySno(dto.getSno(), id) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "学号已存在：" + dto.getSno());
        }
        student.setSno(dto.getSno());
        student.setName(dto.getName());
        if (dto.getGender() != null) {
            student.setGender(dto.getGender());
        }
        if (dto.getMajor() != null) {
            student.setMajor(dto.getMajor());
        }
        if (dto.getAdminClass() != null) {
            student.setAdminClass(dto.getAdminClass());
        }
        if (dto.getPhone() != null) {
            student.setPhone(dto.getPhone());
        }
        if (dto.getStatus() != null) {
            student.setStatus(dto.getStatus());
        }
        bizStudentMapper.updateById(student);
        auditPublisher.publishSuccess("biz", "student.update",
                "sno=" + student.getSno() + ",studentId=" + id, begin);
        return toVO(student, null);
    }

    @RequiresPermission("student:delete")
    @Transactional
    public void delete(Long id) {
        long begin = RemoteAuditPublisher.nowNanos();
        BizStudent student = requireStudent(id);
        Result<Long> refRes = scoreInternalClient.countByStudent(id);
        if (refRes == null || refRes.getCode() != 0 || refRes.getData() == null) {
            throw new BizException(ErrorCode.SERVICE_UNAVAILABLE, "成绩服务校验不可用，暂不允许删除学生");
        }
        if (refRes.getData() > 0) {
            throw new BizException(ErrorCode.CONFLICT,
                    "学生存在 " + refRes.getData() + " 条选课/成绩记录，禁止删除");
        }
        bizStudentMapper.deleteById(id);
        if (student.getUserId() != null) {
            authInternalClient.deleteBoundAccount(student.getUserId());
        }
        auditPublisher.publishSuccess("biz", "student.delete",
                "sno=" + student.getSno() + ",studentId=" + id, begin);
    }

    @RequiresPermission("student:update")
    @Transactional
    public void resetPassword(Long id, ResetPasswordDTO dto) {
        long begin = RemoteAuditPublisher.nowNanos();
        BizStudent student = requireStudent(id);
        if (student.getUserId() == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "该学生未绑定登录账号");
        }
        Result<Void> res = authInternalClient.resetBoundPassword(
                student.getUserId(), new BoundPasswordResetReq(dto.getPassword()));
        if (res == null || res.getCode() != 0) {
            throw new BizException(ErrorCode.SERVICE_UNAVAILABLE,
                    res == null ? "认证服务不可用" : res.getMessage());
        }
        auditPublisher.publishSuccess("biz", "student.reset_password",
                "studentId=" + id + ",userId=" + student.getUserId(), begin);
    }

    private BizStudent requireStudent(Long id) {
        BizStudent student = bizStudentMapper.selectById(id);
        if (student == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "学生不存在：id=" + id);
        }
        return student;
    }

    private long countBySno(String sno, Long excludeId) {
        LambdaQueryWrapper<BizStudent> w = new LambdaQueryWrapper<BizStudent>().eq(BizStudent::getSno, sno);
        if (excludeId != null) {
            w.ne(BizStudent::getId, excludeId);
        }
        return bizStudentMapper.selectCount(w);
    }

    private void validateGender(Integer gender) {
        if (gender != null && gender != 0 && gender != 1) {
            throw new BizException(ErrorCode.BAD_REQUEST, "gender 仅支持 1（男）/0（女）");
        }
    }

    private void validateStatus(Integer status) {
        if (status != null && status != 0 && status != 1) {
            throw new BizException(ErrorCode.BAD_REQUEST, "status 仅支持 1（在册）/0（注销）");
        }
    }

    private StudentVO toVO(BizStudent student, String boundUsername) {
        StudentVO vo = new StudentVO();
        vo.setId(student.getId());
        vo.setSno(student.getSno());
        vo.setName(student.getName());
        vo.setGender(student.getGender());
        vo.setMajor(student.getMajor());
        vo.setAdminClass(student.getAdminClass());
        vo.setPhone(student.getPhone());
        vo.setStatus(student.getStatus());
        vo.setUserId(student.getUserId());
        vo.setUsername(boundUsername);
        vo.setCreatedAt(student.getCreatedAt());
        return vo;
    }
}
