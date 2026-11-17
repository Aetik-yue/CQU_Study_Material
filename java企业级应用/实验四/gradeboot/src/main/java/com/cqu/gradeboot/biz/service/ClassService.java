package com.cqu.gradeboot.biz.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cqu.gradeboot.biz.dto.ClassPageQuery;
import com.cqu.gradeboot.biz.dto.ClassSaveDTO;
import com.cqu.gradeboot.biz.entity.BizClass;
import com.cqu.gradeboot.biz.entity.BizCourse;
import com.cqu.gradeboot.biz.entity.BizScore;
import com.cqu.gradeboot.biz.entity.BizTeacher;
import com.cqu.gradeboot.biz.mapper.BizClassMapper;
import com.cqu.gradeboot.biz.mapper.BizCourseMapper;
import com.cqu.gradeboot.biz.mapper.BizScoreMapper;
import com.cqu.gradeboot.biz.mapper.BizTeacherMapper;
import com.cqu.gradeboot.biz.vo.ClassVO;
import com.cqu.gradeboot.common.BizException;
import com.cqu.gradeboot.common.ErrorCode;
import com.cqu.gradeboot.common.PageResult;
import com.cqu.gradeboot.event.AuditPublisher;
import com.cqu.gradeboot.security.DataScope;
import com.cqu.gradeboot.security.LoginUser;
import com.cqu.gradeboot.security.RequiresPermission;
import com.cqu.gradeboot.security.UserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 教学班管理 Service（M4，/api/classes，权限码 class:*）。
 *
 * <p>数据权限（plan §5.1 / implement.md M4）：</p>
 * <ul>
 *   <li>列表（class:list）：TEACHER 强制 teacher_id=本人任教（登录账号经
 *       {@link DataScopeResolver} 反查本人教师档案 id）；ADMIN/ALL 放行；
 *       无法建立本人维度的账号返回空页；</li>
 *   <li>单查 GET /{id}（无 URL 规则，登录即可，细粒度在方法内强制）：
 *       ADMIN 放行；TEACHER 仅本人任教班；STUDENT 仅已选班级（uk_sc 成绩行存在）；
 *       越权一律 403（用实体关联判断，禁止只看传入 id）。</li>
 * </ul>
 *
 * <p>档案/维度解析统一走 {@link DataScopeResolver}（评审整改 B2 收口，
 * M5 ScoreService 录分判定亦走该组件）；展示字段：列表/详情 VO 的
 * courseName/teacherName/enrolledCount 由本 Service 批量两查+分组统计组装
 * （implement.md M4：禁止前端循环请求）。</p>
 *
 * @author 20240395严浩睿
 */
@Service
public class ClassService {

    /** 教学班 Mapper */
    private final BizClassMapper bizClassMapper;

    /** 课程 Mapper（courseName 组装与存在性校验） */
    private final BizCourseMapper bizCourseMapper;

    /** 教师 Mapper（teacherName 组装、存在性校验） */
    private final BizTeacherMapper bizTeacherMapper;

    /** 成绩 Mapper（已选人数统计、引用校验） */
    private final BizScoreMapper bizScoreMapper;

    /** 数据权限判定公共组件（档案/任教班解析与单查断言收口，评审整改 B2） */
    private final DataScopeResolver dataScopeResolver;

    /** 审计事件发布器 */
    private final AuditPublisher auditPublisher;

    /**
     * 构造注入全部依赖。
     *
     * @param bizClassMapper   教学班 Mapper
     * @param bizCourseMapper  课程 Mapper
     * @param bizTeacherMapper 教师 Mapper
     * @param bizScoreMapper   成绩 Mapper
     * @param dataScopeResolver 数据权限判定组件
     * @param auditPublisher   审计事件发布器
     */
    public ClassService(BizClassMapper bizClassMapper,
                        BizCourseMapper bizCourseMapper,
                        BizTeacherMapper bizTeacherMapper,
                        BizScoreMapper bizScoreMapper,
                        DataScopeResolver dataScopeResolver,
                        AuditPublisher auditPublisher) {
        this.bizClassMapper = bizClassMapper;
        this.bizCourseMapper = bizCourseMapper;
        this.bizTeacherMapper = bizTeacherMapper;
        this.bizScoreMapper = bizScoreMapper;
        this.dataScopeResolver = dataScopeResolver;
        this.auditPublisher = auditPublisher;
    }

    /**
     * 分页查询教学班列表（keyword 编号/名称模糊、term/status 精确；
     * TEACHER 数据权限强制 teacher_id=本人任教班）。
     *
     * @param query 查询参数
     * @return 教学班分页（VO 带课程名/教师名/已选人数）
     */
    public PageResult<ClassVO> page(ClassPageQuery query) {
        LoginUser user = UserContext.getRequired();
        LambdaQueryWrapper<BizClass> wrapper = new LambdaQueryWrapper<>();
        // 数据权限强制过滤（不由查询参数控制）：TEACHER 仅本人任教班
        if (user.getDataScope() != DataScope.ALL) {
            Long teacherId = dataScopeResolver.findTeacherIdByUserId(user.getUserId());
            if (teacherId == null) {
                // 无法建立本人任教维度的账号（如无档案绑定的低权账号）：不可见任何班级
                return PageResult.of(Collections.emptyList(), 0, query.getSize(), query.getPage());
            }
            wrapper.eq(BizClass::getTeacherId, teacherId);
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
        List<ClassVO> records = assembleVOs(page.getRecords());
        return PageResult.of(records, page.getTotal(), page.getSize(), page.getCurrent());
    }

    /**
     * 单查教学班详情（数据权限：TEACHER 仅本人任教班、STUDENT 仅已选班级，越权 403）。
     *
     * <p>鉴权口径说明：该路径在 PermissionInterceptor.RULES 中无 GET 规则
     * （登录即可），细粒度控制由本方法按角色 + 实体关联强制——学生查看自己
     * 已选班级详情不持 class:list 权限码，因此<strong>不能</strong>在这里挂
     * class:list 注解（否则 STUDENT 恒 403，违反 plan §5.1 学生"仅已选班级可见"口径）。</p>
     *
     * @param id 教学班 id
     * @return 教学班详情 VO（带课程名/教师名/已选人数）
     * @throws BizException 班级不存在 404 / 越权 403
     */
    public ClassVO get(Long id) {
        LoginUser user = UserContext.getRequired();
        BizClass clazz = bizClassMapper.selectById(id);
        if (clazz == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "教学班不存在：id=" + id);
        }
        checkSingleReadScope(user, clazz);
        List<ClassVO> vos = assembleVOs(List.of(clazz));
        return vos.get(0);
    }

    /**
     * 新增教学班（classNo 唯一；courseId/teacherId 必须存在）。
     *
     * @param dto 新增请求体
     * @return 新教学班 VO
     * @throws BizException 编号冲突 409 / 课程或教师不存在 400 / status 非法 400
     */
    @RequiresPermission("class:create")
    @Transactional
    public ClassVO create(ClassSaveDTO dto) {
        long begin = AuditPublisher.nowNanos();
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

    /**
     * 修改教学班（classNo 唯一性排除自身；courseId/teacherId 必须存在）。
     *
     * @param id  教学班 id
     * @param dto 修改请求体
     * @return 修改后的教学班 VO
     * @throws BizException 班级不存在 404 / 编号冲突 409 / 课程或教师不存在 400 / status 非法 400
     */
    @RequiresPermission("class:update")
    @Transactional
    public ClassVO update(Long id, ClassSaveDTO dto) {
        long begin = AuditPublisher.nowNanos();
        BizClass clazz = requireClass(id);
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
        if (dto.getTerm() != null) {
            clazz.setTerm(dto.getTerm());
        }
        clazz.setCapacity(dto.getCapacity());
        if (dto.getStatus() != null) {
            clazz.setStatus(dto.getStatus());
        }
        bizClassMapper.updateById(clazz);
        auditPublisher.publishSuccess("biz", "class.update",
                "classNo=" + clazz.getClassNo() + ",classId=" + id, begin);
        return assembleVOs(List.of(clazz)).get(0);
    }

    /**
     * 删除教学班：有成绩/选课引用禁删（409）。
     *
     * @param id 教学班 id
     * @throws BizException 班级不存在 404 / 存在成绩引用 409
     */
    @RequiresPermission("class:delete")
    @Transactional
    public void delete(Long id) {
        long begin = AuditPublisher.nowNanos();
        BizClass clazz = requireClass(id);
        long scoreRefs = bizScoreMapper.selectCount(
                new LambdaQueryWrapper<BizScore>().eq(BizScore::getClassId, id));
        if (scoreRefs > 0) {
            throw new BizException(ErrorCode.CONFLICT,
                    "教学班存在 " + scoreRefs + " 条成绩/选课记录，禁止删除");
        }
        bizClassMapper.deleteById(id);
        auditPublisher.publishSuccess("biz", "class.delete",
                "classNo=" + clazz.getClassNo() + ",classId=" + id, begin);
    }

    /**
     * 单查数据权限判定：ADMIN（ALL）放行；TEACHER 仅本人任教班；
     * STUDENT 仅已选班级；其余角色（NONE/无档案绑定）一律 403。
     *
     * <p>判定逻辑收口在 {@link DataScopeResolver#assertClassReadable}
     * （评审整改 B2：实体 user_id 关联反查本人档案，不信任任何请求参数；
     * 越权统一 403，不区分"不存在"与"无权"避免探测）。</p>
     *
     * @param user  当前登录用户
     * @param clazz 目标班级
     * @throws BizException 越权（403）
     */
    private void checkSingleReadScope(LoginUser user, BizClass clazz) {
        dataScopeResolver.assertClassReadable(user, clazz.getId());
    }

    /**
     * 批量组装教学班 VO（课程名/教师名两批点查 + 已选人数分组统计）。
     *
     * @param classes 班级实体列表
     * @return VO 列表（顺序与入参一致）
     */
    private List<ClassVO> assembleVOs(List<BizClass> classes) {
        if (classes.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> courseIds = classes.stream().map(BizClass::getCourseId)
                .filter(cid -> cid != null && cid != 0L).collect(Collectors.toSet());
        Set<Long> teacherIds = classes.stream().map(BizClass::getTeacherId)
                .filter(tid -> tid != null && tid != 0L).collect(Collectors.toSet());
        Map<Long, BizCourse> courseById = courseIds.isEmpty() ? Map.of()
                : bizCourseMapper.selectBatchIds(courseIds).stream()
                        .collect(Collectors.toMap(BizCourse::getId, Function.identity(), (a, b) -> a));
        Map<Long, BizTeacher> teacherById = teacherIds.isEmpty() ? Map.of()
                : bizTeacherMapper.selectBatchIds(teacherIds).stream()
                        .collect(Collectors.toMap(BizTeacher::getId, Function.identity(), (a, b) -> a));
        Map<Long, Long> enrolledCounts = countEnrolled(
                classes.stream().map(BizClass::getId).collect(Collectors.toList()));
        return classes.stream().map(clazz -> {
            ClassVO vo = new ClassVO();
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
            vo.setStatus(clazz.getStatus());
            vo.setEnrolledCount(enrolledCounts.getOrDefault(clazz.getId(), 0L));
            vo.setCreatedAt(clazz.getCreatedAt());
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
        return bizScoreMapper.selectMaps(wrapper).stream().collect(Collectors.toMap(
                row -> ((Number) row.get("class_id")).longValue(),
                row -> ((Number) row.get("cnt")).longValue(),
                (a, b) -> a));
    }

    /**
     * 按班级编号统计行数（唯一性校验，可排除自身 id）。
     *
     * @param classNo     班级编号
     * @param excludeSelf 排除的班级 id（新增传 null）
     * @return 行数
     */
    private long countByClassNo(String classNo, Long excludeSelf) {
        LambdaQueryWrapper<BizClass> wrapper = new LambdaQueryWrapper<BizClass>()
                .eq(BizClass::getClassNo, classNo);
        if (excludeSelf != null) {
            wrapper.ne(BizClass::getId, excludeSelf);
        }
        return bizClassMapper.selectCount(wrapper);
    }

    /**
     * 加载班级或抛 404。
     *
     * @param id 班级 id
     * @return 班级实体
     * @throws BizException 班级不存在（404）
     */
    private BizClass requireClass(Long id) {
        BizClass clazz = bizClassMapper.selectById(id);
        if (clazz == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "教学班不存在：id=" + id);
        }
        return clazz;
    }

    /**
     * 校验状态取值（1 开课中 0 已结课）。
     *
     * @param status 状态
     * @throws BizException 非法取值（400）
     */
    private void validateStatus(Integer status) {
        if (status != null && status != 0 && status != 1) {
            throw new BizException(ErrorCode.BAD_REQUEST, "status 仅支持 0（已结课）/1（开课中）");
        }
    }
}
