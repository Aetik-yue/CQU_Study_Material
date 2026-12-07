package com.cqu.gradecloud.biz.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cqu.gradecloud.api.dto.ClassMetaDTO;
import com.cqu.gradecloud.api.dto.StudentMetaDTO;
import com.cqu.gradecloud.api.support.RemoteAuditPublisher;
import com.cqu.gradecloud.biz.ScoreStatus;
import com.cqu.gradecloud.biz.dto.SelectPageQuery;
import com.cqu.gradecloud.biz.entity.BizScore;
import com.cqu.gradecloud.biz.mapper.BizScoreMapper;
import com.cqu.gradecloud.biz.vo.AvailableClassVO;
import com.cqu.gradecloud.biz.vo.SelectVO;
import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.common.PageResult;
import com.cqu.gradecloud.common.RoleCode;
import com.cqu.gradecloud.security.DataScope;
import com.cqu.gradecloud.security.LoginUser;
import com.cqu.gradecloud.security.RequiresPermission;
import com.cqu.gradecloud.security.UserContext;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 选课管理 Service（运行于 {@code gradecloud-score}，跨服务聚合 {@code gradecloud-academic} 主数据）。
 *
 * @author 20240395严浩睿
 */
@Service
public class SelectService {

    private final BizScoreMapper bizScoreMapper;
    private final AcademicMetaFacade metaFacade;
    private final DataScopeResolver dataScopeResolver;
    private final RemoteAuditPublisher auditPublisher;

    public SelectService(BizScoreMapper bizScoreMapper,
                         AcademicMetaFacade metaFacade,
                         DataScopeResolver dataScopeResolver,
                         RemoteAuditPublisher auditPublisher) {
        this.bizScoreMapper = bizScoreMapper;
        this.metaFacade = metaFacade;
        this.dataScopeResolver = dataScopeResolver;
        this.auditPublisher = auditPublisher;
    }

    public PageResult<SelectVO> page(SelectPageQuery query) {
        LoginUser user = UserContext.getRequired();
        LambdaQueryWrapper<BizScore> wrapper = new LambdaQueryWrapper<>();
        if (user.getDataScope() != DataScope.ALL) {
            if (user.getRoles().contains(RoleCode.STUDENT)) {
                Long sid = dataScopeResolver.findStudentIdByUserId(user.getUserId());
                if (sid == null) return PageResult.of(Collections.emptyList(), 0, query.getSize(), query.getPage());
                wrapper.eq(BizScore::getStudentId, sid);
            } else if (user.getRoles().contains(RoleCode.TEACHER)) {
                List<Long> taught = dataScopeResolver.findTaughtClassIdsByUserId(user.getUserId());
                if (taught.isEmpty()) return PageResult.of(Collections.emptyList(), 0, query.getSize(), query.getPage());
                wrapper.in(BizScore::getClassId, taught);
            } else {
                return PageResult.of(Collections.emptyList(), 0, query.getSize(), query.getPage());
            }
        }
        if (query.getClassId() != null) {
            wrapper.eq(BizScore::getClassId, query.getClassId());
        }
        wrapper.orderByDesc(BizScore::getId);
        Page<BizScore> page = bizScoreMapper.selectPage(new Page<>(query.getPage(), query.getSize()), wrapper);
        List<SelectVO> vos = assembleVOs(page.getRecords());
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = query.getKeyword().trim().toLowerCase();
            vos = vos.stream().filter(v ->
                    (v.getStudentName() != null && v.getStudentName().toLowerCase().contains(kw))
                            || (v.getStudentSno() != null && v.getStudentSno().toLowerCase().contains(kw)))
                    .collect(Collectors.toList());
        }
        return PageResult.of(vos, page.getTotal(), page.getSize(), page.getCurrent());
    }

    @RequiresPermission("select:list")
    public List<SelectVO> listMine() {
        StudentMetaDTO self = requireCurrentStudent();
        List<BizScore> rows = bizScoreMapper.selectList(
                new LambdaQueryWrapper<BizScore>().eq(BizScore::getStudentId, self.getId()).orderByDesc(BizScore::getId));
        return assembleVOs(rows);
    }

    @RequiresPermission("select:list")
    public List<AvailableClassVO> listAvailable() {
        StudentMetaDTO self = requireCurrentStudent();
        Set<Long> myClassIds = bizScoreMapper.selectList(
                new LambdaQueryWrapper<BizScore>().eq(BizScore::getStudentId, self.getId()).select(BizScore::getClassId))
                .stream().map(BizScore::getClassId).collect(Collectors.toSet());

        List<ClassMetaDTO> allOpen = metaFacade.listAllClasses().stream()
                .filter(c -> c.getStatus() != null && c.getStatus() == 1)
                .filter(c -> !myClassIds.contains(c.getId()))
                .collect(Collectors.toList());
        if (allOpen.isEmpty()) return Collections.emptyList();

        Map<Long, Integer> enrolledMap = countEnrolledByClassIds(
                allOpen.stream().map(ClassMetaDTO::getId).collect(Collectors.toList()));
        List<AvailableClassVO> out = new ArrayList<>();
        for (ClassMetaDTO c : allOpen) {
            int enrolled = enrolledMap.getOrDefault(c.getId(), 0);
            int cap = c.getCapacity() == null ? 0 : c.getCapacity();
            if (cap > 0 && enrolled >= cap) continue;
            AvailableClassVO vo = new AvailableClassVO();
            vo.setId(c.getId());
            vo.setClassNo(c.getClassNo());
            vo.setName(c.getName());
            vo.setCourseId(c.getCourseId());
            vo.setCourseName(c.getCourseName());
            vo.setTeacherId(c.getTeacherId());
            vo.setTeacherName(c.getTeacherName());
            vo.setTerm(c.getTerm());
            vo.setCapacity(c.getCapacity());
            vo.setEnrolledCount((long) enrolled);
            out.add(vo);
        }
        return out;
    }

    @RequiresPermission("select:select")
    @Transactional
    public SelectVO select(Long classId) {
        long begin = RemoteAuditPublisher.nowNanos();
        StudentMetaDTO self = requireCurrentStudent();
        ClassMetaDTO clazz = metaFacade.getClassById(classId);
        if (clazz == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "教学班不存在：id=" + classId);
        }
        if (clazz.getStatus() == null || clazz.getStatus() != 1) {
            throw new BizException(ErrorCode.BAD_REQUEST, "该教学班已结课，不可选课");
        }
        long dup = bizScoreMapper.selectCount(new LambdaQueryWrapper<BizScore>()
                .eq(BizScore::getStudentId, self.getId()).eq(BizScore::getClassId, classId));
        if (dup > 0) {
            throw new BizException(ErrorCode.CONFLICT, "不可重复选课");
        }
        long enrolled = bizScoreMapper.selectCount(new LambdaQueryWrapper<BizScore>().eq(BizScore::getClassId, classId));
        if (clazz.getCapacity() != null && enrolled >= clazz.getCapacity()) {
            throw new BizException(ErrorCode.CONFLICT, "教学班容量已满");
        }
        BizScore row = new BizScore();
        row.setStudentId(self.getId());
        row.setClassId(classId);
        row.setStatus(ScoreStatus.DRAFT.getCode());
        try {
            bizScoreMapper.insert(row);
        } catch (DuplicateKeyException e) {
            throw new BizException(ErrorCode.CONFLICT, "不可重复选课");
        }
        auditPublisher.publishSuccess("biz", "select.create",
                "studentId=" + self.getId() + ",classId=" + classId, begin);
        return assembleVOs(List.of(row)).get(0);
    }

    @RequiresPermission("select:drop")
    @Transactional
    public void drop(Long scoreId) {
        long begin = RemoteAuditPublisher.nowNanos();
        LoginUser user = UserContext.getRequired();
        BizScore row = bizScoreMapper.selectById(scoreId);
        if (row == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "选课记录不存在：id=" + scoreId);
        }
        if (user.getDataScope() != DataScope.ALL) {
            StudentMetaDTO self = requireCurrentStudent();
            if (!self.getId().equals(row.getStudentId())) {
                throw new BizException(ErrorCode.FORBIDDEN, "只能退选本人选课记录");
            }
        }
        if (row.getStatus() != null && row.getStatus() == ScoreStatus.PUBLISHED.getCode()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "成绩已发布，禁止退课");
        }
        bizScoreMapper.deleteById(scoreId);
        auditPublisher.publishSuccess("biz", "select.drop",
                "scoreId=" + scoreId + ",classId=" + row.getClassId(), begin);
    }

    private StudentMetaDTO requireCurrentStudent() {
        LoginUser user = UserContext.getRequired();
        if (!user.getRoles().contains(RoleCode.STUDENT)) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅学生角色可执行本人选课操作");
        }
        StudentMetaDTO self = metaFacade.getStudentByUserId(user.getUserId());
        if (self == null) {
            throw new BizException(ErrorCode.FORBIDDEN, "当前登录账号未绑定学生档案");
        }
        return self;
    }

    private Map<Long, Integer> countEnrolledByClassIds(List<Long> classIds) {
        if (classIds.isEmpty()) return Map.of();
        QueryWrapper<BizScore> qw = new QueryWrapper<>();
        qw.select("class_id AS classId", "COUNT(*) AS cnt").in("class_id", classIds).groupBy("class_id");
        Map<Long, Integer> map = new HashMap<>();
        for (Map<String, Object> m : bizScoreMapper.selectMaps(qw)) {
            Number cid = (Number) m.get("classId");
            Number cnt = (Number) m.get("cnt");
            if (cid != null && cnt != null) map.put(cid.longValue(), cnt.intValue());
        }
        return map;
    }

    private List<SelectVO> assembleVOs(List<BizScore> rows) {
        if (rows.isEmpty()) return Collections.emptyList();
        Set<Long> studentIds = rows.stream().map(BizScore::getStudentId).collect(Collectors.toSet());
        Set<Long> classIds = rows.stream().map(BizScore::getClassId).collect(Collectors.toSet());
        Map<Long, StudentMetaDTO> smap = metaFacade.mapStudents(studentIds);
        Map<Long, ClassMetaDTO> cmap = metaFacade.mapClasses(classIds);

        List<SelectVO> out = new ArrayList<>(rows.size());
        for (BizScore r : rows) {
            SelectVO vo = new SelectVO();
            vo.setId(r.getId());
            vo.setStudentId(r.getStudentId());
            StudentMetaDTO st = smap.get(r.getStudentId());
            if (st != null) {
                vo.setStudentSno(st.getSno());
                vo.setStudentName(st.getName());
            }
            vo.setClassId(r.getClassId());
            ClassMetaDTO cl = cmap.get(r.getClassId());
            if (cl != null) {
                vo.setClassNo(cl.getClassNo());
                vo.setClassName(cl.getName());
                vo.setCourseId(cl.getCourseId());
                vo.setCourseName(cl.getCourseName());
                vo.setTeacherName(cl.getTeacherName());
                vo.setTerm(cl.getTerm());
            }
            vo.setStatus(r.getStatus());
            vo.setPublishedAt(r.getPublishedAt());
            vo.setCreatedAt(r.getCreatedAt());
            out.add(vo);
        }
        return out;
    }
}
