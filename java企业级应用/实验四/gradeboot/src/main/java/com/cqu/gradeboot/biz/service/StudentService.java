package com.cqu.gradeboot.biz.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cqu.gradeboot.biz.dto.ResetPasswordDTO;
import com.cqu.gradeboot.biz.dto.StudentPageQuery;
import com.cqu.gradeboot.biz.dto.StudentSaveDTO;
import com.cqu.gradeboot.biz.dto.StudentUpdateDTO;
import com.cqu.gradeboot.biz.entity.BizScore;
import com.cqu.gradeboot.biz.entity.BizStudent;
import com.cqu.gradeboot.biz.mapper.BizScoreMapper;
import com.cqu.gradeboot.biz.mapper.BizStudentMapper;
import com.cqu.gradeboot.biz.vo.StudentVO;
import com.cqu.gradeboot.common.BizException;
import com.cqu.gradeboot.common.ErrorCode;
import com.cqu.gradeboot.common.PageResult;
import com.cqu.gradeboot.event.AuditPublisher;
import com.cqu.gradeboot.rbac.entity.SysUser;
import com.cqu.gradeboot.rbac.mapper.SysUserMapper;
import com.cqu.gradeboot.security.RequiresPermission;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 学生管理 Service（M4，/api/students，权限码 student:*）。
 *
 * <p>数据权限口径：学生名册为共享教学数据——TEACHER 仅持
 * student:list（<strong>教师只读名册，名册写操作仅 ADMIN</strong>，plan §5.1
 * 新版口径 + B1 种子绑定同步）；biz_student 无 teacher 维度列，列表不做
 * SELF 行级过滤——按角色裁剪的受限视图落在班级/选课/成绩维度
 * （ClassService/SelectService，详见 {@code page} 方法 Javadoc）。
 * 学生档案反查统一走 {@link DataScopeResolver}（评审整改 B2 收口）。</p>
 *
 * <p>账号绑定：新增时可选同时创建 STUDENT 登录账号（同一事务内建
 * sys_user + user_role 并回填 user_id）；删除档案时绑定账号一并
 * <strong>直接删除</strong>（教学口径，见 {@link BoundAccountService#deleteBoundAccount}）。</p>
 *
 * @author 20240395严浩睿
 */
@Service
public class StudentService {

    /** 学生 Mapper */
    private final BizStudentMapper bizStudentMapper;

    /** 成绩 Mapper（删除引用校验） */
    private final BizScoreMapper bizScoreMapper;

    /** 用户 Mapper（绑定账号名批量组装） */
    private final SysUserMapper sysUserMapper;

    /** 绑定账号支撑（建号/重置密码/删号共用） */
    private final BoundAccountService boundAccountService;

    /** 数据权限判定公共组件（学生档案反查收口，评审整改 B2） */
    private final DataScopeResolver dataScopeResolver;

    /** 审计事件发布器 */
    private final AuditPublisher auditPublisher;

    /**
     * 构造注入全部依赖。
     *
     * @param bizStudentMapper    学生 Mapper
     * @param bizScoreMapper      成绩 Mapper
     * @param sysUserMapper       用户 Mapper
     * @param boundAccountService 绑定账号支撑 Service
     * @param dataScopeResolver   数据权限判定组件
     * @param auditPublisher      审计事件发布器
     */
    public StudentService(BizStudentMapper bizStudentMapper,
                          BizScoreMapper bizScoreMapper,
                          SysUserMapper sysUserMapper,
                          BoundAccountService boundAccountService,
                          DataScopeResolver dataScopeResolver,
                          AuditPublisher auditPublisher) {
        this.bizStudentMapper = bizStudentMapper;
        this.bizScoreMapper = bizScoreMapper;
        this.sysUserMapper = sysUserMapper;
        this.boundAccountService = boundAccountService;
        this.dataScopeResolver = dataScopeResolver;
        this.auditPublisher = auditPublisher;
    }

    /**
     * 分页查询学生列表（keyword 学号/姓名模糊、行政班精确、状态精确）。
     *
     * <p>数据权限：biz_student 无 teacher 维度列，学生名册属共享教学数据
     * （TEACHER 仅只读持 student:list，写操作仅 ADMIN），列表不做 SELF 行级过滤——
     * 按角色裁剪的受限视图落在班级/选课/成绩维度（ClassService/SelectService）。</p>
     *
     * @param query 查询参数
     * @return 学生分页（VO 带绑定账号名）
     */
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

        // 批量组装绑定账号名（页内 userIds 一批查出，禁止前端循环请求）
        Set<Long> userIds = page.getRecords().stream().map(BizStudent::getUserId)
                .filter(uid -> uid != null && uid != 0L).collect(Collectors.toSet());
        Map<Long, String> usernameById = userIds.isEmpty() ? Map.of()
                : sysUserMapper.selectBatchIds(userIds).stream()
                        .collect(Collectors.toMap(SysUser::getId, SysUser::getUsername, (a, b) -> a));
        List<StudentVO> records = page.getRecords().stream()
                // userId 可能为 null（未绑定账号）：不可变 Map 对 null key 调 get 抛 NPE，先判空
                .map(student -> toVO(student, student.getUserId() == null
                        ? null : usernameById.get(student.getUserId())))
                .collect(Collectors.toList());
        return PageResult.of(records, page.getTotal(), page.getSize(), page.getCurrent());
    }

    /**
     * 新增学生（sno 唯一；可选同时绑定新 STUDENT 账号，事务内完成）。
     *
     * @param dto 新增请求体
     * @return 新学生 VO
     * @throws BizException 学号冲突 409 / 绑定账号冲突 409 / 取值非法 400
     */
    @RequiresPermission("student:create")
    @Transactional
    public StudentVO create(StudentSaveDTO dto) {
        long begin = AuditPublisher.nowNanos();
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
        // 可选绑定账号：成对校验 + 同事务建号（失败整体回滚，档案不留孤儿行）
        if (dto.getBindUsername() != null && !dto.getBindUsername().isBlank()) {
            if (dto.getBindPassword() == null || dto.getBindPassword().isBlank()) {
                throw new BizException(ErrorCode.BAD_REQUEST, "绑定账号时 bindPassword 不能为空");
            }
            Long userId = boundAccountService.createBoundAccount(
                    dto.getBindUsername(), dto.getBindPassword(), dto.getName(),
                    BoundAccountService.ROLE_STUDENT);
            student.setUserId(userId);
        }
        bizStudentMapper.insert(student);
        auditPublisher.publishSuccess("biz", "student.create",
                "sno=" + student.getSno() + ",studentId=" + student.getId(), begin);
        return toVO(student, null);
    }

    /**
     * 修改学生档案（sno 唯一性排除自身；不改账号绑定）。
     *
     * @param id  学生 id
     * @param dto 修改请求体
     * @return 修改后的学生 VO
     * @throws BizException 学生不存在 404 / 学号冲突 409 / 取值非法 400
     */
    @RequiresPermission("student:update")
    @Transactional
    public StudentVO update(Long id, StudentUpdateDTO dto) {
        long begin = AuditPublisher.nowNanos();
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

    /**
     * 删除学生：有成绩引用禁删（409，uk_sc 选课/成绩行保留学籍追溯）；
     * 无引用时删除档案行，绑定账号（若有）一并删除。
     *
     * @param id 学生 id
     * @throws BizException 学生不存在 404 / 存在成绩引用 409
     */
    @RequiresPermission("student:delete")
    @Transactional
    public void delete(Long id) {
        long begin = AuditPublisher.nowNanos();
        BizStudent student = requireStudent(id);
        long scoreRefs = bizScoreMapper.selectCount(
                new LambdaQueryWrapper<BizScore>().eq(BizScore::getStudentId, id));
        if (scoreRefs > 0) {
            throw new BizException(ErrorCode.CONFLICT,
                    "学生存在 " + scoreRefs + " 条成绩/选课记录，禁止删除");
        }
        bizStudentMapper.deleteById(id);
        // 绑定账号一并删除（教学口径：正式系统应禁用归档而非物理删除）
        if (student.getUserId() != null && student.getUserId() != 0L) {
            boundAccountService.deleteBoundAccount(student.getUserId());
        }
        auditPublisher.publishSuccess("biz", "student.delete",
                "sno=" + student.getSno() + ",studentId=" + id, begin);
    }

    /**
     * 重置绑定账号密码（与 rbac 管理员重置密码同款逻辑）。
     *
     * @param id  学生 id
     * @param dto 新密码
     * @throws BizException 学生不存在 404 / 未绑定账号 400
     */
    @RequiresPermission("student:update")
    @Transactional
    public void resetPassword(Long id, ResetPasswordDTO dto) {
        long begin = AuditPublisher.nowNanos();
        BizStudent student = requireStudent(id);
        if (student.getUserId() == null || student.getUserId() == 0L) {
            throw new BizException(ErrorCode.BAD_REQUEST, "该学生未绑定登录账号，无法重置密码");
        }
        boundAccountService.resetBoundPassword(student.getUserId(), dto.getPassword());
        auditPublisher.publishSuccess("biz", "student.password",
                "sno=" + student.getSno() + ",studentId=" + id, begin);
    }

    /**
     * 按登录账号 id 反查学生档案（"当前登录学生"解析的兼容入口）。
     *
     * <p>实现委托 {@link DataScopeResolver#findStudentIdByUserId}
     * （评审整改 B2：档案反查单一实现收口，本方法保留供潜在调用方使用）。</p>
     *
     * @param userId 登录账号 id
     * @return 学生实体；未绑定返回 null
     */
    public BizStudent findByUserId(Long userId) {
        Long selfId = dataScopeResolver.findStudentIdByUserId(userId);
        return selfId == null ? null : bizStudentMapper.selectById(selfId);
    }

    /**
     * 按学号统计行数（唯一性校验，可排除自身 id）。
     *
     * @param sno         学号
     * @param excludeSelf 排除的学生 id（新增传 null）
     * @return 行数
     */
    private long countBySno(String sno, Long excludeSelf) {
        LambdaQueryWrapper<BizStudent> wrapper = new LambdaQueryWrapper<BizStudent>()
                .eq(BizStudent::getSno, sno);
        if (excludeSelf != null) {
            wrapper.ne(BizStudent::getId, excludeSelf);
        }
        return bizStudentMapper.selectCount(wrapper);
    }

    /**
     * 加载学生或抛 404。
     *
     * @param id 学生 id
     * @return 学生实体
     * @throws BizException 学生不存在（404）
     */
    private BizStudent requireStudent(Long id) {
        BizStudent student = bizStudentMapper.selectById(id);
        if (student == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "学生不存在：id=" + id);
        }
        return student;
    }

    /**
     * 校验性别取值（1 男 0 女）。
     *
     * @param gender 性别
     * @throws BizException 非法取值（400）
     */
    private void validateGender(Integer gender) {
        if (gender != null && gender != 0 && gender != 1) {
            throw new BizException(ErrorCode.BAD_REQUEST, "gender 仅支持 0（女）/1（男）");
        }
    }

    /**
     * 校验状态取值（1 在册 0 注销）。
     *
     * @param status 状态
     * @throws BizException 非法取值（400）
     */
    private void validateStatus(Integer status) {
        if (status != null && status != 0 && status != 1) {
            throw new BizException(ErrorCode.BAD_REQUEST, "status 仅支持 0（注销）/1（在册）");
        }
    }

    /**
     * 实体转 VO。
     *
     * @param student  学生实体
     * @param username 绑定账号名（可空）
     * @return 学生 VO
     */
    private StudentVO toVO(BizStudent student, String username) {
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
        vo.setUsername(username);
        vo.setCreatedAt(student.getCreatedAt());
        return vo;
    }

}
