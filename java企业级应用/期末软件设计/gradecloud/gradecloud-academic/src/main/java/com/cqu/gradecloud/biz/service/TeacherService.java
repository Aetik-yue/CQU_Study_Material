package com.cqu.gradecloud.biz.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cqu.gradecloud.api.client.AuthInternalClient;
import com.cqu.gradecloud.api.dto.BoundAccountCreateReq;
import com.cqu.gradecloud.api.dto.BoundPasswordResetReq;
import com.cqu.gradecloud.api.support.RemoteAuditPublisher;
import com.cqu.gradecloud.biz.dto.ResetPasswordDTO;
import com.cqu.gradecloud.biz.dto.TeacherPageQuery;
import com.cqu.gradecloud.biz.dto.TeacherSaveDTO;
import com.cqu.gradecloud.biz.dto.TeacherUpdateDTO;
import com.cqu.gradecloud.biz.entity.BizClass;
import com.cqu.gradecloud.biz.entity.BizTeacher;
import com.cqu.gradecloud.biz.mapper.BizClassMapper;
import com.cqu.gradecloud.biz.mapper.BizTeacherMapper;
import com.cqu.gradecloud.biz.vo.TeacherVO;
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
 * 教师主数据管理 Service（运行于 {@code gradecloud-academic}）。
 *
 * @author 20240395严浩睿
 */
@Service
public class TeacherService {

    private final BizTeacherMapper bizTeacherMapper;
    private final BizClassMapper bizClassMapper;
    private final AuthInternalClient authInternalClient;
    private final RemoteAuditPublisher auditPublisher;

    public TeacherService(BizTeacherMapper bizTeacherMapper,
                          BizClassMapper bizClassMapper,
                          AuthInternalClient authInternalClient,
                          RemoteAuditPublisher auditPublisher) {
        this.bizTeacherMapper = bizTeacherMapper;
        this.bizClassMapper = bizClassMapper;
        this.authInternalClient = authInternalClient;
        this.auditPublisher = auditPublisher;
    }

    public PageResult<TeacherVO> page(TeacherPageQuery query) {
        LambdaQueryWrapper<BizTeacher> wrapper = new LambdaQueryWrapper<>();
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = query.getKeyword().trim();
            wrapper.and(w -> w.like(BizTeacher::getTno, kw).or().like(BizTeacher::getName, kw));
        }
        if (query.getDept() != null && !query.getDept().isBlank()) {
            wrapper.eq(BizTeacher::getDept, query.getDept().trim());
        }
        wrapper.orderByAsc(BizTeacher::getId);
        Page<BizTeacher> page =
                bizTeacherMapper.selectPage(new Page<>(query.getPage(), query.getSize()), wrapper);
        List<TeacherVO> records = page.getRecords().stream()
                .map(t -> toVO(t, t.getUserId() == null ? null : ("uid#" + t.getUserId())))
                .collect(Collectors.toList());
        return PageResult.of(records, page.getTotal(), page.getSize(), page.getCurrent());
    }

    @RequiresPermission("teacher:create")
    @Transactional
    public TeacherVO create(TeacherSaveDTO dto) {
        long begin = RemoteAuditPublisher.nowNanos();
        if (countByTno(dto.getTno(), null) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "工号已存在：" + dto.getTno());
        }
        BizTeacher teacher = new BizTeacher();
        teacher.setTno(dto.getTno());
        teacher.setName(dto.getName());
        teacher.setTitle(dto.getTitle());
        teacher.setDept(dto.getDept());

        Long createdAccountId = null;
        String boundName = null;
        if (dto.getBindUsername() != null && !dto.getBindUsername().isBlank()) {
            if (dto.getBindPassword() == null || dto.getBindPassword().isBlank()) {
                throw new BizException(ErrorCode.BAD_REQUEST, "绑定账号时 bindPassword 不能为空");
            }
            Result<Long> res = authInternalClient.createBoundAccount(
                    new BoundAccountCreateReq(dto.getBindUsername(), dto.getBindPassword(), dto.getName(), "TEACHER"));
            if (res == null || res.getCode() != 0 || res.getData() == null) {
                throw new BizException(ErrorCode.SERVICE_UNAVAILABLE,
                        res == null ? "认证服务不可用" : res.getMessage());
            }
            createdAccountId = res.getData();
            boundName = dto.getBindUsername();
            teacher.setUserId(createdAccountId);
        }
        try {
            bizTeacherMapper.insert(teacher);
        } catch (RuntimeException ex) {
            if (createdAccountId != null) {
                authInternalClient.deleteBoundAccount(createdAccountId);
            }
            throw ex;
        }
        auditPublisher.publishSuccess("biz", "teacher.create",
                "tno=" + teacher.getTno() + ",teacherId=" + teacher.getId(), begin);
        return toVO(teacher, boundName);
    }

    @RequiresPermission("teacher:update")
    @Transactional
    public TeacherVO update(Long id, TeacherUpdateDTO dto) {
        long begin = RemoteAuditPublisher.nowNanos();
        BizTeacher teacher = requireTeacher(id);
        if (countByTno(dto.getTno(), id) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "工号已存在：" + dto.getTno());
        }
        teacher.setTno(dto.getTno());
        teacher.setName(dto.getName());
        if (dto.getTitle() != null) {
            teacher.setTitle(dto.getTitle());
        }
        if (dto.getDept() != null) {
            teacher.setDept(dto.getDept());
        }
        bizTeacherMapper.updateById(teacher);
        auditPublisher.publishSuccess("biz", "teacher.update",
                "tno=" + teacher.getTno() + ",teacherId=" + id, begin);
        return toVO(teacher, null);
    }

    @RequiresPermission("teacher:delete")
    @Transactional
    public void delete(Long id) {
        long begin = RemoteAuditPublisher.nowNanos();
        BizTeacher teacher = requireTeacher(id);
        long classRefs = bizClassMapper.selectCount(
                new LambdaQueryWrapper<BizClass>().eq(BizClass::getTeacherId, id));
        if (classRefs > 0) {
            throw new BizException(ErrorCode.CONFLICT,
                    "教师已关联 " + classRefs + " 个教学班，禁止删除");
        }
        bizTeacherMapper.deleteById(id);
        if (teacher.getUserId() != null) {
            authInternalClient.deleteBoundAccount(teacher.getUserId());
        }
        auditPublisher.publishSuccess("biz", "teacher.delete",
                "tno=" + teacher.getTno() + ",teacherId=" + id, begin);
    }

    @RequiresPermission("teacher:update")
    @Transactional
    public void resetPassword(Long id, ResetPasswordDTO dto) {
        long begin = RemoteAuditPublisher.nowNanos();
        BizTeacher teacher = requireTeacher(id);
        if (teacher.getUserId() == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "该教师未绑定登录账号");
        }
        Result<Void> res = authInternalClient.resetBoundPassword(
                teacher.getUserId(), new BoundPasswordResetReq(dto.getPassword()));
        if (res == null || res.getCode() != 0) {
            throw new BizException(ErrorCode.SERVICE_UNAVAILABLE,
                    res == null ? "认证服务不可用" : res.getMessage());
        }
        auditPublisher.publishSuccess("biz", "teacher.reset_password",
                "teacherId=" + id + ",userId=" + teacher.getUserId(), begin);
    }

    private BizTeacher requireTeacher(Long id) {
        BizTeacher teacher = bizTeacherMapper.selectById(id);
        if (teacher == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "教师不存在：id=" + id);
        }
        return teacher;
    }

    private long countByTno(String tno, Long excludeId) {
        LambdaQueryWrapper<BizTeacher> w = new LambdaQueryWrapper<BizTeacher>().eq(BizTeacher::getTno, tno);
        if (excludeId != null) {
            w.ne(BizTeacher::getId, excludeId);
        }
        return bizTeacherMapper.selectCount(w);
    }

    private TeacherVO toVO(BizTeacher teacher, String boundUsername) {
        TeacherVO vo = new TeacherVO();
        vo.setId(teacher.getId());
        vo.setTno(teacher.getTno());
        vo.setName(teacher.getName());
        vo.setTitle(teacher.getTitle());
        vo.setDept(teacher.getDept());
        vo.setUserId(teacher.getUserId());
        vo.setUsername(boundUsername);
        vo.setCreatedAt(teacher.getCreatedAt());
        return vo;
    }
}
