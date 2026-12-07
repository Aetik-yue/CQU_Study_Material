package com.cqu.gradecloud.biz.warn;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cqu.gradecloud.api.dto.ClassMetaDTO;
import com.cqu.gradecloud.api.dto.StudentMetaDTO;
import com.cqu.gradecloud.api.support.RemoteAuditPublisher;
import com.cqu.gradecloud.biz.entity.BizWarning;
import com.cqu.gradecloud.biz.mapper.BizWarningMapper;
import com.cqu.gradecloud.biz.service.AcademicMetaFacade;
import com.cqu.gradecloud.biz.service.DataScopeResolver;
import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.common.PageResult;
import com.cqu.gradecloud.common.RoleCode;
import com.cqu.gradecloud.security.DataScope;
import com.cqu.gradecloud.security.LoginUser;
import com.cqu.gradecloud.security.UserContext;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;

/**
 * 学业预警查询与处理 Service（运行于 {@code gradecloud-score}）。
 *
 * <p>基于单库 {@code biz_warning} 分页与状态流转，学生姓名、学号、教学班名称与课程名称
 * 统一通过 {@link AcademicMetaFacade} 批量 OpenFeign 组装，消除跨库 JOIN 与 N+1 调用。</p>
 *
 * @author 20240395严浩睿
 */
@Service
public class WarningService {

    private static final String STATUS_READ = "READ";
    private static final String STATUS_RESOLVED = "RESOLVED";

    private final BizWarningMapper bizWarningMapper;
    private final AcademicMetaFacade metaFacade;
    private final DataScopeResolver dataScopeResolver;
    private final RemoteAuditPublisher auditPublisher;

    public WarningService(BizWarningMapper bizWarningMapper,
                          AcademicMetaFacade metaFacade,
                          DataScopeResolver dataScopeResolver,
                          RemoteAuditPublisher auditPublisher) {
        this.bizWarningMapper = bizWarningMapper;
        this.metaFacade = metaFacade;
        this.dataScopeResolver = dataScopeResolver;
        this.auditPublisher = auditPublisher;
    }

    /**
     * 分页查询学业预警（ADMIN 全部 / TEACHER 仅任教教学班）。
     */
    public PageResult<WarningVO> page(WarningPageQuery query) {
        LoginUser user = UserContext.getRequired();
        Page<BizWarning> page = new Page<>(query.getPage(), query.getSize());
        LambdaQueryWrapper<BizWarning> wrapper = new LambdaQueryWrapper<>();
        if (user.getDataScope() == DataScope.ALL) {
            // ADMIN：不限制教学班
        } else if (user.getRoles().contains(RoleCode.TEACHER)) {
            List<Long> taught = dataScopeResolver.findTaughtClassIdsByUserId(user.getUserId());
            if (taught.isEmpty()) {
                return PageResult.of(Collections.emptyList(), 0, query.getSize(), query.getPage());
            }
            wrapper.in(BizWarning::getClassId, taught);
        } else {
            return PageResult.of(Collections.emptyList(), 0, query.getSize(), query.getPage());
        }
        if (query.getLevel() != null && !query.getLevel().isBlank()) {
            wrapper.eq(BizWarning::getLevel, query.getLevel().trim());
        }
        if (query.getType() != null && !query.getType().isBlank()) {
            wrapper.eq(BizWarning::getWarningType, query.getType().trim());
        }
        if (query.getStatus() != null && !query.getStatus().isBlank()) {
            wrapper.eq(BizWarning::getStatus, query.getStatus().trim());
        }
        wrapper.orderByDesc(BizWarning::getCreatedAt).orderByDesc(BizWarning::getId);
        Page<BizWarning> result = bizWarningMapper.selectPage(page, wrapper);
        List<WarningVO> records = assembleVOs(result.getRecords());
        return PageResult.of(records, result.getTotal(), result.getSize(), result.getCurrent());
    }

    /**
     * 处理学业预警（NEW -> READ -> RESOLVED，终态不可回退）。
     */
    public void handle(Long id, WarningHandleDTO dto) {
        long begin = RemoteAuditPublisher.nowNanos();
        LoginUser user = UserContext.getRequired();
        BizWarning warning = bizWarningMapper.selectById(id);
        if (warning == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "预警不存在：id=" + id);
        }
        assertHandable(user, warning);
        String target = dto.getStatus() == null ? "" : dto.getStatus().trim();
        if (!STATUS_READ.equals(target) && !STATUS_RESOLVED.equals(target)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "处理状态只能是 READ 或 RESOLVED");
        }
        if (STATUS_RESOLVED.equals(warning.getStatus()) && !STATUS_RESOLVED.equals(target)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "已解决的预警不能回退状态");
        }
        bizWarningMapper.update(null, new LambdaUpdateWrapper<BizWarning>()
                .eq(BizWarning::getId, id)
                .set(BizWarning::getStatus, target)
                .set(BizWarning::getHandledAt, LocalDateTime.now()));
        auditPublisher.publishSuccess("warn", "warn.handle",
                "warningId=" + id + ",studentId=" + warning.getStudentId() + ",status=" + target, begin);
    }

    /**
     * 查询当前登录学生本人的学业预警列表。
     */
    public List<WarningVO> myWarnings() {
        LoginUser user = UserContext.getRequired();
        Long studentId = dataScopeResolver.findStudentIdByUserId(user.getUserId());
        if (studentId == null) {
            throw new BizException(ErrorCode.FORBIDDEN, "当前账号未绑定学生档案");
        }
        List<BizWarning> rows = bizWarningMapper.selectList(
                new LambdaQueryWrapper<BizWarning>()
                        .eq(BizWarning::getStudentId, studentId)
                        .orderByDesc(BizWarning::getCreatedAt)
                        .orderByDesc(BizWarning::getId));
        return assembleVOs(rows);
    }

    private void assertHandable(LoginUser user, BizWarning warning) {
        if (user.getDataScope() == DataScope.ALL) {
            return;
        }
        if (user.getRoles().contains(RoleCode.TEACHER) && warning.getClassId() != null) {
            List<Long> taught = dataScopeResolver.findTaughtClassIdsByUserId(user.getUserId());
            if (taught.contains(warning.getClassId())) {
                return;
            }
        }
        throw new BizException(ErrorCode.FORBIDDEN, "只能处理本人任教班的预警");
    }

    private List<WarningVO> assembleVOs(List<BizWarning> rows) {
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> studentIds = new LinkedHashSet<>();
        Set<Long> classIds = new LinkedHashSet<>();
        for (BizWarning w : rows) {
            if (w.getStudentId() != null) studentIds.add(w.getStudentId());
            if (w.getClassId() != null) classIds.add(w.getClassId());
        }
        Map<Long, StudentMetaDTO> studentMap = metaFacade.mapStudents(studentIds);
        Map<Long, ClassMetaDTO> classMap = metaFacade.mapClasses(classIds);

        List<WarningVO> vos = new ArrayList<>(rows.size());
        for (BizWarning row : rows) {
            WarningVO vo = new WarningVO();
            vo.setId(row.getId());
            vo.setStudentId(row.getStudentId());
            StudentMetaDTO st = studentMap.get(row.getStudentId());
            if (st != null) {
                vo.setStudentName(st.getName());
                vo.setSno(st.getSno());
            }
            ClassMetaDTO cl = row.getClassId() == null ? null : classMap.get(row.getClassId());
            if (cl != null) {
                vo.setClassName(cl.getName());
                vo.setCourseName(cl.getCourseName());
            }
            vo.setWarningType(row.getWarningType());
            vo.setLevel(row.getLevel());
            vo.setContent(row.getContent());
            vo.setStatus(row.getStatus());
            vo.setHandledAt(row.getHandledAt());
            vo.setCreatedAt(row.getCreatedAt());
            vos.add(vo);
        }
        return vos;
    }
}
