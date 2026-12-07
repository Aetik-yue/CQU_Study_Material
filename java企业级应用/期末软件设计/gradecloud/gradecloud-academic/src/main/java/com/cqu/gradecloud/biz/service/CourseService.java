package com.cqu.gradecloud.biz.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cqu.gradecloud.biz.dto.CourseSaveDTO;
import com.cqu.gradecloud.biz.entity.BizClass;
import com.cqu.gradecloud.biz.entity.BizCourse;
import com.cqu.gradecloud.biz.mapper.BizClassMapper;
import com.cqu.gradecloud.biz.mapper.BizCourseMapper;
import com.cqu.gradecloud.biz.vo.CourseVO;
import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.common.PageQuery;
import com.cqu.gradecloud.common.PageResult;
import com.cqu.gradecloud.api.support.RemoteAuditPublisher;
import com.cqu.gradecloud.security.RequiresPermission;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 课程管理 Service（M4，/api/courses，权限码 course:*）。
 *
 * <p>cno 唯一（409）；course_type 取值 REQUIRED 必修 / ELECTIVE 选修 /
 * EXPERIMENT 实验（与种子数据、M5 成绩权重策略同口径）；课程为共享教学目录
 * （ADMIN/TEACHER 均持 course:list），不做行级数据权限过滤。</p>
 *
 * @author 20240395严浩睿
 */
@Service
public class CourseService {

    /** 课程类型：必修（默认权重策略 20/20/20/40） */
    public static final String TYPE_REQUIRED = "REQUIRED";

    /** 课程类型：选修（默认权重策略 20/20/20/40） */
    public static final String TYPE_ELECTIVE = "ELECTIVE";

    /** 课程类型：实验（实验课权重策略 15/15/30/40） */
    public static final String TYPE_EXPERIMENT = "EXPERIMENT";

    /** 课程 Mapper */
    private final BizCourseMapper bizCourseMapper;

    /** 教学班 Mapper（删除引用校验） */
    private final BizClassMapper bizClassMapper;

    /** 审计事件发布器 */
    private final RemoteAuditPublisher auditPublisher;

    /**
     * 构造注入。
     *
     * @param bizCourseMapper 课程 Mapper
     * @param bizClassMapper  教学班 Mapper
     * @param auditPublisher  审计事件发布器
     */
    public CourseService(BizCourseMapper bizCourseMapper,
                         BizClassMapper bizClassMapper,
                         RemoteAuditPublisher auditPublisher) {
        this.bizCourseMapper = bizCourseMapper;
        this.bizClassMapper = bizClassMapper;
        this.auditPublisher = auditPublisher;
    }

    /**
     * 分页查询课程列表（keyword 对课程编号/名称模糊）。
     *
     * @param query 分页参数
     * @return 课程分页
     */
    public PageResult<CourseVO> page(PageQuery query) {
        LambdaQueryWrapper<BizCourse> wrapper = new LambdaQueryWrapper<>();
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String kw = query.getKeyword().trim();
            wrapper.and(w -> w.like(BizCourse::getCno, kw).or().like(BizCourse::getName, kw));
        }
        wrapper.orderByAsc(BizCourse::getId);
        Page<BizCourse> page =
                bizCourseMapper.selectPage(new Page<>(query.getPage(), query.getSize()), wrapper);
        List<CourseVO> records = page.getRecords().stream().map(this::toVO).collect(Collectors.toList());
        return PageResult.of(records, page.getTotal(), page.getSize(), page.getCurrent());
    }

    /**
     * 新增课程（cno 唯一；course_type 三值校验）。
     *
     * @param dto 新增请求体
     * @return 新课程 VO
     * @throws BizException 课程编号冲突 409 / 课程类型非法 400
     */
    @RequiresPermission("course:create")
    @Transactional
    public CourseVO create(CourseSaveDTO dto) {
        long begin = RemoteAuditPublisher.nowNanos();
        validateCourseType(dto.getCourseType());
        if (countByCno(dto.getCno(), null) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "课程编号已存在：" + dto.getCno());
        }
        BizCourse course = new BizCourse();
        course.setCno(dto.getCno());
        course.setName(dto.getName());
        course.setCredit(dto.getCredit());
        course.setHours(dto.getHours());
        course.setCourseType(dto.getCourseType().trim().toUpperCase());
        bizCourseMapper.insert(course);
        auditPublisher.publishSuccess("biz", "course.create",
                "cno=" + course.getCno() + ",courseId=" + course.getId(), begin);
        return toVO(course);
    }

    /**
     * 修改课程（cno 唯一性排除自身；course_type 三值校验）。
     *
     * @param id  课程 id
     * @param dto 修改请求体
     * @return 修改后的课程 VO
     * @throws BizException 课程不存在 404 / 编号冲突 409 / 类型非法 400
     */
    @RequiresPermission("course:update")
    @Transactional
    public CourseVO update(Long id, CourseSaveDTO dto) {
        long begin = RemoteAuditPublisher.nowNanos();
        BizCourse course = requireCourse(id);
        validateCourseType(dto.getCourseType());
        if (countByCno(dto.getCno(), id) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "课程编号已存在：" + dto.getCno());
        }
        course.setCno(dto.getCno());
        course.setName(dto.getName());
        course.setCredit(dto.getCredit());
        course.setHours(dto.getHours());
        course.setCourseType(dto.getCourseType().trim().toUpperCase());
        bizCourseMapper.updateById(course);
        auditPublisher.publishSuccess("biz", "course.update",
                "cno=" + course.getCno() + ",courseId=" + id, begin);
        return toVO(course);
    }

    /**
     * 删除课程：被教学班引用禁删（409，防止班级关联列悬空）。
     *
     * @param id 课程 id
     * @throws BizException 课程不存在 404 / 被教学班引用 409
     */
    @RequiresPermission("course:delete")
    @Transactional
    public void delete(Long id) {
        long begin = RemoteAuditPublisher.nowNanos();
        BizCourse course = requireCourse(id);
        long classRefs = bizClassMapper.selectCount(
                new LambdaQueryWrapper<BizClass>().eq(BizClass::getCourseId, id));
        if (classRefs > 0) {
            throw new BizException(ErrorCode.CONFLICT,
                    "课程被 " + classRefs + " 个教学班引用，禁止删除");
        }
        bizCourseMapper.deleteById(id);
        auditPublisher.publishSuccess("biz", "course.delete",
                "cno=" + course.getCno() + ",courseId=" + id, begin);
    }

    /**
     * 校验课程类型取值（REQUIRED/ELECTIVE/EXPERIMENT，大小写不敏感）。
     *
     * @param courseType 课程类型
     * @throws BizException 非法取值（400）
     */
    private void validateCourseType(String courseType) {
        String value = courseType == null ? "" : courseType.trim().toUpperCase();
        if (!TYPE_REQUIRED.equals(value) && !TYPE_ELECTIVE.equals(value)
                && !TYPE_EXPERIMENT.equals(value)) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "course_type 仅支持 REQUIRED（必修）/ELECTIVE（选修）/EXPERIMENT（实验）");
        }
    }

    /**
     * 按课程编号统计行数（唯一性校验，可排除自身 id）。
     *
     * @param cno         课程编号
     * @param excludeSelf 排除的课程 id（新增传 null）
     * @return 行数
     */
    private long countByCno(String cno, Long excludeSelf) {
        LambdaQueryWrapper<BizCourse> wrapper = new LambdaQueryWrapper<BizCourse>()
                .eq(BizCourse::getCno, cno);
        if (excludeSelf != null) {
            wrapper.ne(BizCourse::getId, excludeSelf);
        }
        return bizCourseMapper.selectCount(wrapper);
    }

    /**
     * 加载课程或抛 404。
     *
     * @param id 课程 id
     * @return 课程实体
     * @throws BizException 课程不存在（404）
     */
    private BizCourse requireCourse(Long id) {
        BizCourse course = bizCourseMapper.selectById(id);
        if (course == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "课程不存在：id=" + id);
        }
        return course;
    }

    /**
     * 实体转 VO。
     *
     * @param course 课程实体
     * @return 课程 VO
     */
    private CourseVO toVO(BizCourse course) {
        CourseVO vo = new CourseVO();
        vo.setId(course.getId());
        vo.setCno(course.getCno());
        vo.setName(course.getName());
        vo.setCredit(course.getCredit());
        vo.setHours(course.getHours());
        vo.setCourseType(course.getCourseType());
        vo.setCreatedAt(course.getCreatedAt());
        return vo;
    }

}
