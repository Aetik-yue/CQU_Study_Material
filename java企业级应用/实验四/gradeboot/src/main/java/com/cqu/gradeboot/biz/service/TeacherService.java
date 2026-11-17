package com.cqu.gradeboot.biz.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cqu.gradeboot.biz.dto.ResetPasswordDTO;
import com.cqu.gradeboot.biz.dto.TeacherPageQuery;
import com.cqu.gradeboot.biz.dto.TeacherSaveDTO;
import com.cqu.gradeboot.biz.dto.TeacherUpdateDTO;
import com.cqu.gradeboot.biz.entity.BizClass;
import com.cqu.gradeboot.biz.entity.BizTeacher;
import com.cqu.gradeboot.biz.mapper.BizClassMapper;
import com.cqu.gradeboot.biz.mapper.BizTeacherMapper;
import com.cqu.gradeboot.biz.vo.TeacherVO;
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
 * 教师管理 Service（M4，/api/teachers，权限码 teacher:*）。
 *
 * <p>与学生管理同构：tno 唯一；新增可选绑定 TEACHER 账号（同事务建号回填）；
 * 删除时被教学班引用禁删（409），绑定账号一并删除（教学口径）。</p>
 *
 * <p>名册写权限口径（plan §5.1 新版口径 + B1 种子绑定同步）：teacher:* 写码
 * （create/update/delete）仅 ADMIN 持有，TEACHER 仅 teacher:list 只读——
 * 教师名册维护是管理动作，教师角色不开放自建/互改入口。</p>
 *
 * @author 20240395严浩睿
 */
@Service
public class TeacherService {

    /** 教师 Mapper */
    private final BizTeacherMapper bizTeacherMapper;

    /** 教学班 Mapper（删除引用校验） */
    private final BizClassMapper bizClassMapper;

    /** 用户 Mapper（绑定账号名批量组装） */
    private final SysUserMapper sysUserMapper;

    /** 绑定账号支撑（建号/重置密码/删号共用） */
    private final BoundAccountService boundAccountService;

    /** 审计事件发布器 */
    private final AuditPublisher auditPublisher;

    /** 数据权限判定公共组件（档案反查收口，与 StudentService 同款兼容入口收法） */
    private final DataScopeResolver dataScopeResolver;

    /**
     * 构造注入全部依赖。
     *
     * @param bizTeacherMapper    教师 Mapper
     * @param bizClassMapper      教学班 Mapper
     * @param sysUserMapper       用户 Mapper
     * @param boundAccountService 绑定账号支撑 Service
     * @param auditPublisher      审计事件发布器
     * @param dataScopeResolver   数据权限判定组件
     */
    public TeacherService(BizTeacherMapper bizTeacherMapper,
                          BizClassMapper bizClassMapper,
                          SysUserMapper sysUserMapper,
                          BoundAccountService boundAccountService,
                          AuditPublisher auditPublisher,
                          DataScopeResolver dataScopeResolver) {
        this.bizTeacherMapper = bizTeacherMapper;
        this.bizClassMapper = bizClassMapper;
        this.sysUserMapper = sysUserMapper;
        this.boundAccountService = boundAccountService;
        this.auditPublisher = auditPublisher;
        this.dataScopeResolver = dataScopeResolver;
    }

    /**
     * 分页查询教师列表（keyword 工号/姓名模糊、学院精确）。
     *
     * @param query 查询参数
     * @return 教师分页（VO 带绑定账号名）
     */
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

        Set<Long> userIds = page.getRecords().stream().map(BizTeacher::getUserId)
                .filter(uid -> uid != null && uid != 0L).collect(Collectors.toSet());
        Map<Long, String> usernameById = userIds.isEmpty() ? Map.of()
                : sysUserMapper.selectBatchIds(userIds).stream()
                        .collect(Collectors.toMap(SysUser::getId, SysUser::getUsername, (a, b) -> a));
        List<TeacherVO> records = page.getRecords().stream()
                // userId 可能为 null（未绑定账号）：不可变 Map 对 null key 调 get 抛 NPE，先判空
                .map(teacher -> toVO(teacher, teacher.getUserId() == null
                        ? null : usernameById.get(teacher.getUserId())))
                .collect(Collectors.toList());
        return PageResult.of(records, page.getTotal(), page.getSize(), page.getCurrent());
    }

    /**
     * 新增教师（tno 唯一；可选同时绑定新 TEACHER 账号，事务内完成）。
     *
     * @param dto 新增请求体
     * @return 新教师 VO
     * @throws BizException 工号冲突 409 / 绑定账号冲突 409
     */
    @RequiresPermission("teacher:create")
    @Transactional
    public TeacherVO create(TeacherSaveDTO dto) {
        long begin = AuditPublisher.nowNanos();
        if (countByTno(dto.getTno(), null) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "工号已存在：" + dto.getTno());
        }
        BizTeacher teacher = new BizTeacher();
        teacher.setTno(dto.getTno());
        teacher.setName(dto.getName());
        teacher.setTitle(dto.getTitle());
        teacher.setDept(dto.getDept());
        if (dto.getBindUsername() != null && !dto.getBindUsername().isBlank()) {
            if (dto.getBindPassword() == null || dto.getBindPassword().isBlank()) {
                throw new BizException(ErrorCode.BAD_REQUEST, "绑定账号时 bindPassword 不能为空");
            }
            Long userId = boundAccountService.createBoundAccount(
                    dto.getBindUsername(), dto.getBindPassword(), dto.getName(),
                    BoundAccountService.ROLE_TEACHER);
            teacher.setUserId(userId);
        }
        bizTeacherMapper.insert(teacher);
        auditPublisher.publishSuccess("biz", "teacher.create",
                "tno=" + teacher.getTno() + ",teacherId=" + teacher.getId(), begin);
        return toVO(teacher, null);
    }

    /**
     * 修改教师档案（tno 唯一性排除自身；不改账号绑定）。
     *
     * @param id  教师 id
     * @param dto 修改请求体
     * @return 修改后的教师 VO
     * @throws BizException 教师不存在 404 / 工号冲突 409
     */
    @RequiresPermission("teacher:update")
    @Transactional
    public TeacherVO update(Long id, TeacherUpdateDTO dto) {
        long begin = AuditPublisher.nowNanos();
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

    /**
     * 删除教师：被教学班引用禁删（409）；绑定账号（若有）一并删除（教学口径）。
     *
     * @param id 教师 id
     * @throws BizException 教师不存在 404 / 被教学班引用 409
     */
    @RequiresPermission("teacher:delete")
    @Transactional
    public void delete(Long id) {
        long begin = AuditPublisher.nowNanos();
        BizTeacher teacher = requireTeacher(id);
        long classRefs = bizClassMapper.selectCount(
                new LambdaQueryWrapper<BizClass>().eq(BizClass::getTeacherId, id));
        if (classRefs > 0) {
            throw new BizException(ErrorCode.CONFLICT,
                    "教师任教 " + classRefs + " 个教学班，禁止删除");
        }
        bizTeacherMapper.deleteById(id);
        if (teacher.getUserId() != null && teacher.getUserId() != 0L) {
            boundAccountService.deleteBoundAccount(teacher.getUserId());
        }
        auditPublisher.publishSuccess("biz", "teacher.delete",
                "tno=" + teacher.getTno() + ",teacherId=" + id, begin);
    }

    /**
     * 重置绑定账号密码（与 rbac 管理员重置密码同款逻辑）。
     *
     * @param id  教师 id
     * @param dto 新密码
     * @throws BizException 教师不存在 404 / 未绑定账号 400
     */
    @RequiresPermission("teacher:update")
    @Transactional
    public void resetPassword(Long id, ResetPasswordDTO dto) {
        long begin = AuditPublisher.nowNanos();
        BizTeacher teacher = requireTeacher(id);
        if (teacher.getUserId() == null || teacher.getUserId() == 0L) {
            throw new BizException(ErrorCode.BAD_REQUEST, "该教师未绑定登录账号，无法重置密码");
        }
        boundAccountService.resetBoundPassword(teacher.getUserId(), dto.getPassword());
        auditPublisher.publishSuccess("biz", "teacher.password",
                "tno=" + teacher.getTno() + ",teacherId=" + id, begin);
    }

    /**
     * 按登录账号 id 反查教师档案（"当前登录教师"解析的兼容入口）。
     *
     * <p>实现委托 {@link DataScopeResolver#findTeacherIdByUserId}
     * （M34 收尾清理：与 StudentService.findByUserId 同款"兼容入口"收法——
     * 档案反查单一实现收口，主链路走 DataScopeResolver，本方法保留供潜在调用方使用）。</p>
     *
     * @param userId 登录账号 id
     * @return 教师实体；未绑定返回 null
     */
    public BizTeacher findByUserId(Long userId) {
        Long selfId = dataScopeResolver.findTeacherIdByUserId(userId);
        return selfId == null ? null : bizTeacherMapper.selectById(selfId);
    }

    /**
     * 按工号统计行数（唯一性校验，可排除自身 id）。
     *
     * @param tno         工号
     * @param excludeSelf 排除的教师 id（新增传 null）
     * @return 行数
     */
    private long countByTno(String tno, Long excludeSelf) {
        LambdaQueryWrapper<BizTeacher> wrapper = new LambdaQueryWrapper<BizTeacher>()
                .eq(BizTeacher::getTno, tno);
        if (excludeSelf != null) {
            wrapper.ne(BizTeacher::getId, excludeSelf);
        }
        return bizTeacherMapper.selectCount(wrapper);
    }

    /**
     * 加载教师或抛 404。
     *
     * @param id 教师 id
     * @return 教师实体
     * @throws BizException 教师不存在（404）
     */
    private BizTeacher requireTeacher(Long id) {
        BizTeacher teacher = bizTeacherMapper.selectById(id);
        if (teacher == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "教师不存在：id=" + id);
        }
        return teacher;
    }

    /**
     * 实体转 VO。
     *
     * @param teacher  教师实体
     * @param username 绑定账号名（可空）
     * @return 教师 VO
     */
    private TeacherVO toVO(BizTeacher teacher, String username) {
        TeacherVO vo = new TeacherVO();
        vo.setId(teacher.getId());
        vo.setTno(teacher.getTno());
        vo.setName(teacher.getName());
        vo.setTitle(teacher.getTitle());
        vo.setDept(teacher.getDept());
        vo.setUserId(teacher.getUserId());
        vo.setUsername(username);
        vo.setCreatedAt(teacher.getCreatedAt());
        return vo;
    }

}
