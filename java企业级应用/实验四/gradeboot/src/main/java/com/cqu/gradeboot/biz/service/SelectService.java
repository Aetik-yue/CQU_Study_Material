package com.cqu.gradeboot.biz.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cqu.gradeboot.biz.ScoreStatus;
import com.cqu.gradeboot.biz.dto.SelectPageQuery;
import com.cqu.gradeboot.biz.entity.BizClass;
import com.cqu.gradeboot.biz.entity.BizCourse;
import com.cqu.gradeboot.biz.entity.BizScore;
import com.cqu.gradeboot.biz.entity.BizStudent;
import com.cqu.gradeboot.biz.entity.BizTeacher;
import com.cqu.gradeboot.biz.mapper.BizClassMapper;
import com.cqu.gradeboot.biz.mapper.BizCourseMapper;
import com.cqu.gradeboot.biz.mapper.BizScoreMapper;
import com.cqu.gradeboot.biz.mapper.BizStudentMapper;
import com.cqu.gradeboot.biz.mapper.BizTeacherMapper;
import com.cqu.gradeboot.biz.vo.AvailableClassVO;
import com.cqu.gradeboot.biz.vo.SelectVO;
import com.cqu.gradeboot.common.BizException;
import com.cqu.gradeboot.common.ErrorCode;
import com.cqu.gradeboot.common.RoleCode;
import com.cqu.gradeboot.common.PageResult;
import com.cqu.gradeboot.event.AuditPublisher;
import com.cqu.gradeboot.security.DataScope;
import com.cqu.gradeboot.security.LoginUser;
import com.cqu.gradeboot.security.RequiresPermission;
import com.cqu.gradeboot.security.UserContext;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 选课管理 Service（M4，/api/selects，权限码 select:*）。
 *
 * <p>数据权限（plan §5.1：ADMIN 全部、STUDENT 本人、TEACHER 任教班）：
 * 列表查询按 LoginUser 角色强制过滤——STUDENT 强制 student_id=本人、
 * TEACHER 强制 class_id IN 本人<strong>任教班 id 集合</strong>（biz_teacher.user_id
 * → 教师档案 id → biz_class.teacher_id 反查，评审整改 A1：不得把教师档案 id
 * 直接当 class_id 用）、ADMIN 放行；档案/维度解析统一走
 * {@link DataScopeResolver}（评审整改 B2 收口）；越权场景由过滤条件天然隔离。</p>
 *
 * <p>选课与成绩共用 biz_score 行（实体 Javadoc 已注明）：选课即建草稿行
 * （四分项全 NULL、status=0），M5 录分 / M6 导入 upsert 该行；
 * 退课 = 删除本人 biz_score 行（仅限未发布成绩：status=1 禁退）。</p>
 *
 * <p>学生端查询子路径（评审整改 A2）：</p>
 * <ul>
 *   <li>GET /api/selects/mine：本人已选列表（SelectVO 全量 list）；</li>
 *   <li>GET /api/selects/available：可选教学班卡片（status=1、本人未选、
 *       余量 = capacity - enrolledCount &gt; 0）。</li>
 * </ul>
 * 两端点均<strong>仅 STUDENT 语义</strong>：TEACHER/ADMIN 调用返回 403——
 * 教师无"本人选课"语义（plan §5.1 /api/selects 可见角色口径 ADMIN、STUDENT(本人)；
 * 管理视图走 GET /api/selects 分页列表，数据权限由 {@link #page} 按角色裁剪）。
 *
 * @author 20240395严浩睿
 */
@Service
public class SelectService {

    /** 学生 Mapper（VO 组装） */
    private final BizStudentMapper bizStudentMapper;

    /** 教师 Mapper（VO 组装） */
    private final BizTeacherMapper bizTeacherMapper;

    /** 教学班 Mapper（选课目标校验） */
    private final BizClassMapper bizClassMapper;

    /** 课程 Mapper（VO 组装） */
    private final BizCourseMapper bizCourseMapper;

    /** 成绩/选课 Mapper（选退课主体表） */
    private final BizScoreMapper bizScoreMapper;

    /** 数据权限判定公共组件（档案/任教班解析收口，评审整改 B2） */
    private final DataScopeResolver dataScopeResolver;

    /** 审计事件发布器 */
    private final AuditPublisher auditPublisher;

    /**
     * 构造注入全部依赖。
     *
     * @param bizStudentMapper 学生 Mapper
     * @param bizTeacherMapper 教师 Mapper
     * @param bizClassMapper   教学班 Mapper
     * @param bizCourseMapper  课程 Mapper
     * @param bizScoreMapper   成绩/选课 Mapper
     * @param dataScopeResolver 数据权限判定组件
     * @param auditPublisher   审计事件发布器
     */
    public SelectService(BizStudentMapper bizStudentMapper,
                         BizTeacherMapper bizTeacherMapper,
                         BizClassMapper bizClassMapper,
                         BizCourseMapper bizCourseMapper,
                         BizScoreMapper bizScoreMapper,
                         DataScopeResolver dataScopeResolver,
                         AuditPublisher auditPublisher) {
        this.bizStudentMapper = bizStudentMapper;
        this.bizTeacherMapper = bizTeacherMapper;
        this.bizClassMapper = bizClassMapper;
        this.bizCourseMapper = bizCourseMapper;
        this.bizScoreMapper = bizScoreMapper;
        this.dataScopeResolver = dataScopeResolver;
        this.auditPublisher = auditPublisher;
    }

    /**
     * 分页查询选课记录（数据权限：STUDENT 仅本人、TEACHER 仅本人任教班、ADMIN 全部）。
     *
     * <p>keyword 对学生姓名/学号模糊匹配（先解析匹配学生 id 集合再过滤）；
     * classId 精确过滤（教师按班查看选课名单）。</p>
     *
     * @param query 查询参数
     * @return 选课记录分页（VO 带学生/课程/班级展示字段）
     */
    public PageResult<SelectVO> page(SelectPageQuery query) {
        LoginUser user = UserContext.getRequired();
        LambdaQueryWrapper<BizScore> wrapper = new LambdaQueryWrapper<>();
        // 数据权限强制过滤（按角色分派，ADMIN 放行）
        applyDataScope(user, wrapper);
        if (query.getClassId() != null) {
            wrapper.eq(BizScore::getClassId, query.getClassId());
        }
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            // keyword 先解析学生 id 集合（姓名/学号模糊），无匹配直接返回空页
            String kw = query.getKeyword().trim();
            List<Long> matchedStudentIds = bizStudentMapper.selectList(
                    new LambdaQueryWrapper<BizStudent>()
                            .like(BizStudent::getName, kw)
                            .or().like(BizStudent::getSno, kw))
                    .stream().map(BizStudent::getId).collect(Collectors.toList());
            if (matchedStudentIds.isEmpty()) {
                return PageResult.of(Collections.emptyList(), 0, query.getSize(), query.getPage());
            }
            wrapper.in(BizScore::getStudentId, matchedStudentIds);
        }
        wrapper.orderByDesc(BizScore::getId);
        Page<BizScore> page =
                bizScoreMapper.selectPage(new Page<>(query.getPage(), query.getSize()), wrapper);
        List<SelectVO> records = assembleVOs(page.getRecords());
        return PageResult.of(records, page.getTotal(), page.getSize(), page.getCurrent());
    }

    /**
     * 学生本人已选列表（GET /api/selects/mine，评审整改 A2）。
     *
     * <p>复用学生数据权限语义（student_id=本人档案 id，经
     * {@link DataScopeResolver} 解析），返回 {@link SelectVO} 全量 list
     * （与前端 api/biz.js 的 mySelects 消费口径对齐：courseName/classNo/
     * className/teacherName/createdAt 等展示字段已在 VO 批量组装）。</p>
     *
     * @return 本人已选课程列表（含草稿与已发布行）
     * @throws BizException 非学生角色或未绑定学生档案（403）
     */
    @RequiresPermission("select:list")
    public List<SelectVO> listMine() {
        BizStudent self = requireCurrentStudent();
        List<BizScore> rows = bizScoreMapper.selectList(new LambdaQueryWrapper<BizScore>()
                .eq(BizScore::getStudentId, self.getId())
                .orderByDesc(BizScore::getId));
        return assembleVOs(rows);
    }

    /**
     * 学生可选教学班卡片列表（GET /api/selects/available，评审整改 A2）。
     *
     * <p>过滤条件：班级开课中（status=1）、本人未选（biz_score 无本人行）、
     * 余量 = capacity - enrolledCount &gt; 0（capacity 为空视作不限容）；
     * VO 字段与前端学生卡片消费字段逐一对齐（{@link AvailableClassVO}）。
     * 已选班级不在卡片列表出现（"我的已选课程"列表由 {@link #listMine()} 提供）。</p>
     *
     * @return 可选教学班卡片列表
     * @throws BizException 非学生角色或未绑定学生档案（403）
     */
    @RequiresPermission("select:list")
    public List<AvailableClassVO> listAvailable() {
        BizStudent self = requireCurrentStudent();
        // 1) 全部开课中的教学班
        List<BizClass> classes = bizClassMapper.selectList(new LambdaQueryWrapper<BizClass>()
                .eq(BizClass::getStatus, 1)
                .orderByAsc(BizClass::getId));
        if (classes.isEmpty()) {
            return Collections.emptyList();
        }
        // 2) 本人已选班级 id 集合（选课即建 biz_score 行，行存在即已选，不看 status）
        Set<Long> myClassIds = bizScoreMapper.selectList(new LambdaQueryWrapper<BizScore>()
                        .eq(BizScore::getStudentId, self.getId())
                        .select(BizScore::getClassId))
                .stream().map(BizScore::getClassId)
                .filter(cid -> cid != null && cid != 0L)
                .collect(Collectors.toSet());
        // 3) 已选人数分组统计（一次 group by，禁止循环点查）
        List<Long> classIds = classes.stream().map(BizClass::getId).collect(Collectors.toList());
        Map<Long, Long> enrolledCounts = countEnrolled(classIds);
        // 4) 过滤：本人未选 且 余量>0（capacity 为空视作不限容）
        List<BizClass> candidates = classes.stream()
                .filter(clazz -> !myClassIds.contains(clazz.getId()))
                .filter(clazz -> {
                    if (clazz.getCapacity() == null) {
                        return true;
                    }
                    long enrolled = enrolledCounts.getOrDefault(clazz.getId(), 0L);
                    return enrolled < clazz.getCapacity();
                })
                .collect(Collectors.toList());
        if (candidates.isEmpty()) {
            return Collections.emptyList();
        }
        // 5) 课程名/教师名批量两查组装（VO 契约字段，与前端卡片展示对齐；禁止前端循环请求）
        Set<Long> courseIds = candidates.stream().map(BizClass::getCourseId)
                .filter(cid -> cid != null && cid != 0L).collect(Collectors.toSet());
        Map<Long, BizCourse> courseById = courseIds.isEmpty() ? Map.of()
                : bizCourseMapper.selectBatchIds(courseIds).stream()
                        .collect(Collectors.toMap(BizCourse::getId, Function.identity(), (a, b) -> a));
        Set<Long> teacherIds = candidates.stream().map(BizClass::getTeacherId)
                .filter(tid -> tid != null && tid != 0L).collect(Collectors.toSet());
        Map<Long, BizTeacher> teacherById = teacherIds.isEmpty() ? Map.of()
                : bizTeacherMapper.selectBatchIds(teacherIds).stream()
                        .collect(Collectors.toMap(BizTeacher::getId, Function.identity(), (a, b) -> a));
        return candidates.stream().map(clazz -> {
            AvailableClassVO vo = new AvailableClassVO();
            vo.setId(clazz.getId());
            vo.setClassNo(clazz.getClassNo());
            vo.setName(clazz.getName());
            vo.setCourseId(clazz.getCourseId());
            BizCourse course = courseById.get(clazz.getCourseId());
            vo.setCourseName(course == null ? null : course.getName());
            vo.setTeacherId(clazz.getTeacherId());
            BizTeacher teacher = teacherById.get(clazz.getTeacherId());
            vo.setTeacherName(teacher == null ? null : teacher.getName());
            vo.setTerm(clazz.getTerm());
            vo.setCapacity(clazz.getCapacity());
            vo.setEnrolledCount(enrolledCounts.getOrDefault(clazz.getId(), 0L));
            return vo;
        }).collect(Collectors.toList());
    }

    /**
     * 学生选课（POST /api/selects/{classId}）。
     *
     * <p>校验链：仅学生角色可操作（403）→ 本人学生档案（403）→ 班级存在（404）
     * → 班级开课中（400）→ 容量未满（409 班级已满）→ 未重复选课（409）。
     * 通过后创建草稿成绩行（四分项全 NULL、status=0）——选课即建行，
     * M5 录分 / M6 导入 upsert 该行。</p>
     *
     * <p><strong>并发口径（评审整改 B8）</strong>：容量校验为"查-插"两步、
     * 无行锁/无 SELECT FOR UPDATE，并发抢座在两步间隙插入可使 enrolledCount
     * 略超 capacity（超容窗口 = 校验与提交之间）；教学演示口径接受该取舍，
     * 不做加锁串行化。重复选课由 uk_sc(student_id, class_id) 唯一约束在
     * 数据库层兜底（见下方 DuplicateKeyException 捕获）。</p>
     *
     * @param classId 目标教学班 id
     * @throws BizException 越权 403 / 班级不存在 404 / 已结课 400 / 班级已满或重复选课 409
     */
    @RequiresPermission("select:select")
    @Transactional
    public void select(Long classId) {
        long begin = AuditPublisher.nowNanos();
        BizStudent self = requireCurrentStudent();
        BizClass clazz = bizClassMapper.selectById(classId);
        if (clazz == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "教学班不存在：id=" + classId);
        }
        if (clazz.getStatus() == null || clazz.getStatus() != 1) {
            throw new BizException(ErrorCode.BAD_REQUEST, "该班级已结课，不可选课");
        }
        long enrolled = bizScoreMapper.selectCount(
                new LambdaQueryWrapper<BizScore>().eq(BizScore::getClassId, classId));
        // 查-插无锁：并发抢座可超容（教学口径接受，见方法 Javadoc 并发口径说明）
        if (clazz.getCapacity() != null && enrolled >= clazz.getCapacity()) {
            throw new BizException(ErrorCode.CONFLICT, "班级已满，无法选课");
        }
        long duplicated = bizScoreMapper.selectCount(new LambdaQueryWrapper<BizScore>()
                .eq(BizScore::getStudentId, self.getId())
                .eq(BizScore::getClassId, classId));
        if (duplicated > 0) {
            throw new BizException(ErrorCode.CONFLICT, "请勿重复选课");
        }
        BizScore score = new BizScore();
        score.setStudentId(self.getId());
        score.setClassId(classId);
        score.setStatus(ScoreStatus.DRAFT.getCode()); // 草稿行：四分项/总分/等级全 NULL，发布前学生不可见
        try {
            bizScoreMapper.insert(score);
        } catch (DuplicateKeyException e) {
            // 并发双击兜底：uk_sc(student_id, class_id) 唯一约束拒绝重复插入
            throw new BizException(ErrorCode.CONFLICT, "请勿重复选课");
        }
        auditPublisher.publishSuccess("biz", "select.select",
                "studentId=" + self.getId() + ",classId=" + classId, begin);
    }

    /**
     * 学生退课（DELETE /api/selects/{classId}）。
     *
     * <p>仅未发布成绩的班级可退：本人该班成绩行 status=1（已发布）→ 409
     * "成绩已发布不可退课"；否则删除本人 biz_score 行（草稿或无分数行）。</p>
     *
     * @param classId 目标教学班 id
     * @throws BizException 越权 403 / 未选该班 404 / 成绩已发布 409
     */
    @RequiresPermission("select:drop")
    @Transactional
    public void drop(Long classId) {
        long begin = AuditPublisher.nowNanos();
        BizStudent self = requireCurrentStudent();
        BizScore score = bizScoreMapper.selectOne(new LambdaQueryWrapper<BizScore>()
                .eq(BizScore::getStudentId, self.getId())
                .eq(BizScore::getClassId, classId));
        if (score == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "未选择该教学班：id=" + classId);
        }
        if (score.getStatus() != null
                && score.getStatus() == ScoreStatus.PUBLISHED.getCode()) {
            throw new BizException(ErrorCode.CONFLICT, "成绩已发布，不可退课");
        }
        bizScoreMapper.deleteById(score.getId());
        auditPublisher.publishSuccess("biz", "select.drop",
                "studentId=" + self.getId() + ",classId=" + classId, begin);
    }

    /**
     * 列表查询数据权限强制过滤（按角色分派；过滤条件直接追加到 wrapper；
     * 档案/任教班解析统一走 {@link DataScopeResolver}，评审整改 B2）。
     *
     * <p>STUDENT → student_id=本人；TEACHER → class_id IN 本人任教班 id 集合
     * （评审整改 A1：先经 biz_teacher.user_id → 教师档案 id → biz_class.teacher_id
     * 反查任教班，<strong>不得</strong>把教师档案 id 直接当 class_id 过滤；
     * 无任教班返回空页）；NONE/未知角色 → 空页（宁可不可见不可越权）。</p>
     *
     * @param user    当前登录用户
     * @param wrapper 查询条件构造器
     */
    private void applyDataScope(LoginUser user, LambdaQueryWrapper<BizScore> wrapper) {
        if (user.getDataScope() == DataScope.ALL) {
            return; // ADMIN：全部可见
        }
        if (user.getRoles().contains(RoleCode.TEACHER)) {
            Set<Long> taughtClassIds =
                    dataScopeResolver.findTaughtClassIdsByUserId(user.getUserId())
                            .stream().collect(Collectors.toSet());
            if (taughtClassIds.isEmpty()) {
                // 无法建立任教维度：恒空页
                wrapper.eq(BizScore::getClassId, -1L);
            } else {
                wrapper.in(BizScore::getClassId, taughtClassIds);
            }
            return;
        }
        if (user.getRoles().contains(RoleCode.STUDENT)) {
            Long selfId = dataScopeResolver.findStudentIdByUserId(user.getUserId());
            wrapper.eq(BizScore::getStudentId, selfId == null ? -1L : selfId);
            return;
        }
        // NONE 或未知角色：不可见任何选课记录
        wrapper.eq(BizScore::getStudentId, -1L);
    }

    /**
     * 解析当前登录学生档案（选/退课/本人查询主体）；非学生角色或无档案绑定一律 403。
     *
     * @return 本人学生实体
     * @throws BizException 非学生角色或未绑定学生档案（403）
     */
    private BizStudent requireCurrentStudent() {
        LoginUser user = UserContext.getRequired();
        if (!user.getRoles().contains(RoleCode.STUDENT)) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅学生可选课/退课");
        }
        Long selfId = dataScopeResolver.findStudentIdByUserId(user.getUserId());
        if (selfId == null) {
            throw new BizException(ErrorCode.FORBIDDEN, "当前账号未绑定学生档案");
        }
        BizStudent self = bizStudentMapper.selectById(selfId);
        if (self == null) {
            throw new BizException(ErrorCode.FORBIDDEN, "当前账号未绑定学生档案");
        }
        return self;
    }

    /**
     * 批量组装选课 VO（学生/班级/课程/教师四批点查，禁止前端循环请求）。
     *
     * @param scores 成绩行列表
     * @return VO 列表
     */
    private List<SelectVO> assembleVOs(List<BizScore> scores) {
        if (scores.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> studentIds = scores.stream().map(BizScore::getStudentId)
                .filter(sid -> sid != null && sid != 0L).collect(Collectors.toSet());
        Set<Long> classIds = scores.stream().map(BizScore::getClassId)
                .filter(cid -> cid != null && cid != 0L).collect(Collectors.toSet());
        Map<Long, BizStudent> studentById = studentIds.isEmpty() ? Map.of()
                : bizStudentMapper.selectBatchIds(studentIds).stream()
                        .collect(Collectors.toMap(BizStudent::getId, Function.identity(), (a, b) -> a));
        Map<Long, BizClass> classById = classIds.isEmpty() ? Map.of()
                : bizClassMapper.selectBatchIds(classIds).stream()
                        .collect(Collectors.toMap(BizClass::getId, Function.identity(), (a, b) -> a));
        Set<Long> courseIds = classById.values().stream().map(BizClass::getCourseId)
                .filter(cid -> cid != null && cid != 0L).collect(Collectors.toSet());
        Map<Long, BizCourse> courseById = courseIds.isEmpty() ? Map.of()
                : bizCourseMapper.selectBatchIds(courseIds).stream()
                        .collect(Collectors.toMap(BizCourse::getId, Function.identity(), (a, b) -> a));
        Set<Long> teacherIds = classById.values().stream().map(BizClass::getTeacherId)
                .filter(tid -> tid != null && tid != 0L).collect(Collectors.toSet());
        Map<Long, BizTeacher> teacherById = teacherIds.isEmpty() ? Map.of()
                : bizTeacherMapper.selectBatchIds(teacherIds).stream()
                        .collect(Collectors.toMap(BizTeacher::getId, Function.identity(), (a, b) -> a));
        return scores.stream().map(score -> {
            SelectVO vo = new SelectVO();
            vo.setId(score.getId());
            vo.setStudentId(score.getStudentId());
            BizStudent student = studentById.get(score.getStudentId());
            vo.setStudentName(student == null ? null : student.getName());
            vo.setStudentSno(student == null ? null : student.getSno());
            vo.setClassId(score.getClassId());
            BizClass clazz = classById.get(score.getClassId());
            vo.setClassNo(clazz == null ? null : clazz.getClassNo());
            vo.setClassName(clazz == null ? null : clazz.getName());
            vo.setCourseId(clazz == null ? null : clazz.getCourseId());
            BizCourse course = clazz == null ? null : courseById.get(clazz.getCourseId());
            vo.setCourseName(course == null ? null : course.getName());
            BizTeacher teacher = clazz == null ? null : teacherById.get(clazz.getTeacherId());
            vo.setTeacherName(teacher == null ? null : teacher.getName());
            vo.setTerm(clazz == null ? null : clazz.getTerm());
            vo.setStatus(score.getStatus());
            vo.setPublishedAt(score.getPublishedAt());
            vo.setCreatedAt(score.getCreatedAt());
            return vo;
        }).collect(Collectors.toList());
    }

    /**
     * 按班级 id 集合统计已选人数（biz_score 行数，含草稿行；group by 一次查询）。
     *
     * @param classIds 班级 id 集合
     * @return classId -> 已选人数
     */
    private Map<Long, Long> countEnrolled(List<Long> classIds) {
        if (classIds.isEmpty()) {
            return Map.of();
        }
        QueryWrapper<BizScore> wrapper = new QueryWrapper<>();
        wrapper.select("class_id", "COUNT(*) AS cnt").in("class_id", classIds).groupBy("class_id");
        Map<Long, Long> result = new HashMap<>();
        for (Map<String, Object> row : bizScoreMapper.selectMaps(wrapper)) {
            Number classId = (Number) row.get("class_id");
            Number cnt = (Number) row.get("cnt");
            if (classId != null && cnt != null) {
                result.put(classId.longValue(), cnt.longValue());
            }
        }
        return result;
    }
}
