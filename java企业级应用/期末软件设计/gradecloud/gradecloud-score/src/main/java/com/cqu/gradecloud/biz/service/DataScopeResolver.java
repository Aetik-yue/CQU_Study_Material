package com.cqu.gradecloud.biz.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cqu.gradecloud.api.dto.ClassMetaDTO;
import com.cqu.gradecloud.api.dto.StudentMetaDTO;
import com.cqu.gradecloud.api.dto.TeacherMetaDTO;
import com.cqu.gradecloud.biz.entity.BizScore;
import com.cqu.gradecloud.biz.mapper.BizScoreMapper;
import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.common.RoleCode;
import com.cqu.gradecloud.security.DataScope;
import com.cqu.gradecloud.security.LoginUser;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 分布式数据权限判定组件（通过 {@link AcademicMetaFacade} 跨服务解析师生档案）。
 *
 * @author 20240395严浩睿
 */
@Service
public class DataScopeResolver {

    private final AcademicMetaFacade metaFacade;
    private final BizScoreMapper bizScoreMapper;

    public DataScopeResolver(AcademicMetaFacade metaFacade, BizScoreMapper bizScoreMapper) {
        this.metaFacade = metaFacade;
        this.bizScoreMapper = bizScoreMapper;
    }

    public Long findStudentIdByUserId(Long userId) {
        StudentMetaDTO s = metaFacade.getStudentByUserId(userId);
        return s == null ? null : s.getId();
    }

    public Long findTeacherIdByUserId(Long userId) {
        TeacherMetaDTO t = metaFacade.getTeacherByUserId(userId);
        return t == null ? null : t.getId();
    }

    public List<Long> findTaughtClassIdsByUserId(Long userId) {
        Long teacherId = findTeacherIdByUserId(userId);
        if (teacherId == null) {
            return Collections.emptyList();
        }
        return metaFacade.listClassesByTeacherId(teacherId).stream()
                .map(ClassMetaDTO::getId)
                .filter(id -> id != null && id != 0L)
                .collect(Collectors.toList());
    }

    public void assertClassReadable(LoginUser user, Long classId) {
        if (user.getDataScope() == DataScope.ALL) {
            return;
        }
        if (user.getRoles().contains(RoleCode.TEACHER)) {
            List<Long> taught = findTaughtClassIdsByUserId(user.getUserId());
            if (taught.contains(classId)) {
                return;
            }
            throw new BizException(ErrorCode.FORBIDDEN, "只能查看本人任教的教学班");
        }
        if (user.getRoles().contains(RoleCode.STUDENT)) {
            Long sid = findStudentIdByUserId(user.getUserId());
            if (sid != null) {
                long selected = bizScoreMapper.selectCount(new LambdaQueryWrapper<BizScore>()
                        .eq(BizScore::getStudentId, sid)
                        .eq(BizScore::getClassId, classId));
                if (selected > 0) {
                    return;
                }
            }
            throw new BizException(ErrorCode.FORBIDDEN, "只能查看本人已选的教学班");
        }
        throw new BizException(ErrorCode.FORBIDDEN, "没有查看该教学班的权限");
    }

    public void assertStudentSelf(LoginUser user, Long studentId) {
        if (user.getDataScope() == DataScope.ALL) {
            return;
        }
        Long selfId = findStudentIdByUserId(user.getUserId());
        if (selfId == null || !selfId.equals(studentId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能查看本人相关数据");
        }
    }
}
