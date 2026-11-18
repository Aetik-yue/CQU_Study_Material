package com.cqu.gradeboot.biz.warn;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cqu.gradeboot.biz.entity.BizClass;
import com.cqu.gradeboot.biz.entity.BizCourse;
import com.cqu.gradeboot.biz.entity.BizStudent;
import com.cqu.gradeboot.biz.entity.BizWarning;
import com.cqu.gradeboot.biz.mapper.BizClassMapper;
import com.cqu.gradeboot.biz.mapper.BizCourseMapper;
import com.cqu.gradeboot.biz.mapper.BizStudentMapper;
import com.cqu.gradeboot.biz.mapper.BizWarningMapper;
import com.cqu.gradeboot.biz.service.DataScopeResolver;
import com.cqu.gradeboot.common.BizException;
import com.cqu.gradeboot.common.ErrorCode;
import com.cqu.gradeboot.common.PageResult;
import com.cqu.gradeboot.common.RoleCode;
import com.cqu.gradeboot.event.AuditPublisher;
import com.cqu.gradeboot.security.DataScope;
import com.cqu.gradeboot.security.LoginUser;
import com.cqu.gradeboot.security.UserContext;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 学业预警 Service（查询/处理侧，M7.1）。
 *
 * <p><strong>数据权限（契约钉死）</strong>：</p>
 * <ul>
 *   <li>列表：{@code ADMIN}（dataScope=ALL）看全部；{@code TEACHER} 仅<strong>任教班</strong>
 *       ——{@code class_id IN (DataScopeResolver.findTaughtClassIdsByUserId)}；GPA_LOW
 *       预警 class_id 为 NULL，不在任教班集合内，教师不可见（行政班粒度不对应教学班，
 *       契约字面口径）；其余角色（STUDENT 无 warn:view，URL 级已拦）防御性返空；</li>
 *   <li>处理：同维度越权校验——教师只能处理任教班预警（Service 内逐行断言，
 *       不信任前端只传"可见列表"的 id）；</li>
 *   <li>学生端 {@link #myWarnings()}：studentId 由登录账号反查本人档案
 *       （不信任请求参数，隐私口径）。</li>
 * </ul>
 *
 * <p><strong>VO 组装口径（M4：Service 层组装，禁止前端循环请求）</strong>：
 * 分页查 biz_warning 主表后，按页内 id 批量回查学生/教学班/课程名称
 * （三次批量 selectById 集合查询，页大小 ≤ 100，无 N+1）。</p>
 *
 * <p><strong>审计</strong>：handle 写操作 publishSuccess（module=warn、
 * operation=warn.handle、target=预警 id + 学生）；查询不审计。</p>
 *
 * @author 20240395严浩睿
 */
@Service
public class WarningService {

    /** 处理目标状态：已读 */
    private static final String STATUS_READ = "READ";

    /** 处理目标状态：已解决 */
    private static final String STATUS_RESOLVED = "RESOLVED";

    /** 预警 Mapper（分页 + upsert 读取 + 状态流转） */
    private final BizWarningMapper bizWarningMapper;

    /** 学生 Mapper（VO 姓名/学号批量组装 + 本人档案反查） */
    private final BizStudentMapper bizStudentMapper;

    /** 教学班 Mapper（VO 班名批量组装） */
    private final BizClassMapper bizClassMapper;

    /** 课程 Mapper（VO 课程名批量组装） */
    private final BizCourseMapper bizCourseMapper;

    /** 数据权限判定公共组件（任教班集合 + 本人档案反查收口） */
    private final DataScopeResolver dataScopeResolver;

    /** 审计事件发布器（handle 埋点） */
    private final AuditPublisher auditPublisher;

    /**
     * 构造注入全部依赖。
     *
     * @param bizWarningMapper     预警 Mapper
     * @param bizStudentMapper     学生 Mapper
     * @param bizClassMapper       教学班 Mapper
     * @param bizCourseMapper      课程 Mapper
     * @param dataScopeResolver    数据权限组件
     * @param auditPublisher       审计发布器
     */
    public WarningService(BizWarningMapper bizWarningMapper,
                          BizStudentMapper bizStudentMapper,
                          BizClassMapper bizClassMapper,
                          BizCourseMapper bizCourseMapper,
                          DataScopeResolver dataScopeResolver,
                          AuditPublisher auditPublisher) {
        this.bizWarningMapper = bizWarningMapper;
        this.bizStudentMapper = bizStudentMapper;
        this.bizClassMapper = bizClassMapper;
        this.bizCourseMapper = bizCourseMapper;
        this.dataScopeResolver = dataScopeResolver;
        this.auditPublisher = auditPublisher;
    }

    /**
     * 分页查询预警列表（warn:view + 数据权限 + level/type/status 过滤）。
     *
     * <p>数据权限见类 Javadoc：ADMIN 全部；TEACHER 仅任教班（class_id IN 任教集合，
     * 集合为空直接返空页——不拼 {@code IN ()} 非法 SQL）；排序 created_at/id 倒序。</p>
     *
     * @param query 分页 + 过滤参数
     * @return 预警分页
     */
    public PageResult<WarningVO> page(WarningPageQuery query) {
        LoginUser user = UserContext.getRequired();
        Page<BizWarning> page = new Page<>(query.getPage(), query.getSize());
        LambdaQueryWrapper<BizWarning> wrapper = new LambdaQueryWrapper<>();
        // ---- 数据权限：ADMIN 全部 / TEACHER 任教班 / 其余返空 ----
        if (user.getDataScope() == DataScope.ALL) {
            // ADMIN：不加强制过滤
        } else if (user.getRoles().contains(RoleCode.TEACHER)) {
            List<Long> taught = dataScopeResolver.findTaughtClassIdsByUserId(user.getUserId());
            if (taught.isEmpty()) {
                return PageResult.of(Collections.emptyList(), 0, query.getSize(), query.getPage());
            }
            wrapper.in(BizWarning::getClassId, taught);
        } else {
            // 其余角色无 warn:view（URL 级已拦 403）；纵深防御返空页
            return PageResult.of(Collections.emptyList(), 0, query.getSize(), query.getPage());
        }
        // ---- 契约过滤三件套（空不限）----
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
     * 处理预警（状态流转 NEW → READ → RESOLVED，置 handled_at）。
     *
     * <p>校验链：预警存在（404）→ <strong>越权校验</strong>（ADMIN 全部；TEACHER
     * 仅任教班——{@code class_id} 在任教集合内；GPA_LOW 的 class_id 为 NULL，
     * 教师一律 403；其余角色 403）→ 目标状态合法（READ/RESOLVED，否则 400）→
     * 已解决不可回退（RESOLVED → READ/RESOLVED 之外的目标 400）→ 条件更新
     * status + handled_at → 审计。</p>
     *
     * @param id  预警 id
     * @param dto 处理请求（status = READ / RESOLVED）
     * @throws BizException 404 不存在 / 403 越权 / 400 状态非法或回退
     */
    public void handle(Long id, WarningHandleDTO dto) {
        long begin = AuditPublisher.nowNanos();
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
            // 终态不回退：已解决的预警不能再改成 READ
            throw new BizException(ErrorCode.BAD_REQUEST, "已解决的预警不能回退状态");
        }
        bizWarningMapper.update(null, new LambdaUpdateWrapper<BizWarning>()
                .eq(BizWarning::getId, id)
                .set(BizWarning::getStatus, target)
                .set(BizWarning::getHandledAt, LocalDateTime.now()));
        auditPublisher.publishSuccess("warn", "warn.handle",
                "warningId=" + id + ",studentId=" + warning.getStudentId()
                        + ",status=" + target, begin);
    }

    /**
     * 学生本人预警列表（my:score，P1；studentId 由登录账号反查）。
     *
     * @return 本人全部预警（created_at/id 倒序）
     * @throws BizException 403 未绑定学生档案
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

    /**
     * 处理越权校验（Service 内逐行断言，防绕过列表数据权限直接打 id）。
     *
     * <p>口径：ADMIN（dataScope=ALL）放行；TEACHER 仅任教班（class_id 非空且在
     * 任教集合内）；其余角色/无档案/班级为空一律 403（GPA_LOW 的 class_id NULL
     * 不在任何任教集合，教师按契约不可处理）。</p>
     *
     * @param user    当前登录用户
     * @param warning 目标预警
     * @throws BizException 越权 403
     */
    private void assertHandable(LoginUser user, BizWarning warning) {
        if (user.getDataScope() == DataScope.ALL) {
            return; // ADMIN：全部可处理
        }
        if (user.getRoles().contains(RoleCode.TEACHER) && warning.getClassId() != null) {
            List<Long> taught = dataScopeResolver.findTaughtClassIdsByUserId(user.getUserId());
            if (taught.contains(warning.getClassId())) {
                return;
            }
        }
        throw new BizException(ErrorCode.FORBIDDEN, "只能处理本人任教班的预警");
    }

    /**
     * 批量组装 VO（学生/班/课程名三次批量回查，页内无 N+1）。
     *
     * @param rows 预警实体列表（一页）
     * @return VO 列表（同序）
     */
    private List<WarningVO> assembleVOs(List<BizWarning> rows) {
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyList();
        }
        // 收集页内三类外键 id（去重）
        List<Long> studentIds = rows.stream().map(BizWarning::getStudentId).distinct().toList();
        List<Long> classIds = rows.stream().map(BizWarning::getClassId)
                .filter(id -> id != null).distinct().toList();
        List<Long> courseIds = rows.stream().map(BizWarning::getCourseId)
                .filter(id -> id != null).distinct().toList();
        Map<Long, BizStudent> studentById = new HashMap<>();
        if (!studentIds.isEmpty()) {
            for (BizStudent student : bizStudentMapper.selectList(
                    new LambdaQueryWrapper<BizStudent>().in(BizStudent::getId, studentIds))) {
                studentById.put(student.getId(), student);
            }
        }
        Map<Long, String> classNameById = new HashMap<>();
        if (!classIds.isEmpty()) {
            for (BizClass clazz : bizClassMapper.selectList(
                    new LambdaQueryWrapper<BizClass>().in(BizClass::getId, classIds))) {
                classNameById.put(clazz.getId(), clazz.getName());
            }
        }
        Map<Long, String> courseNameById = new HashMap<>();
        if (!courseIds.isEmpty()) {
            for (BizCourse course : bizCourseMapper.selectList(
                    new LambdaQueryWrapper<BizCourse>().in(BizCourse::getId, courseIds))) {
                courseNameById.put(course.getId(), course.getName());
            }
        }
        List<WarningVO> vos = new java.util.ArrayList<>(rows.size());
        for (BizWarning row : rows) {
            WarningVO vo = new WarningVO();
            vo.setId(row.getId());
            vo.setStudentId(row.getStudentId());
            BizStudent student = studentById.get(row.getStudentId());
            vo.setStudentName(student == null ? null : student.getName());
            vo.setSno(student == null ? null : student.getSno());
            vo.setClassName(classNameById.get(row.getClassId()));
            vo.setCourseName(courseNameById.get(row.getCourseId()));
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
