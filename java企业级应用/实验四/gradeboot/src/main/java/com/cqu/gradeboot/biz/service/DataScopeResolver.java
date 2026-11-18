package com.cqu.gradeboot.biz.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cqu.gradeboot.biz.entity.BizClass;
import com.cqu.gradeboot.biz.entity.BizScore;
import com.cqu.gradeboot.biz.entity.BizStudent;
import com.cqu.gradeboot.biz.entity.BizTeacher;
import com.cqu.gradeboot.biz.mapper.BizClassMapper;
import com.cqu.gradeboot.biz.mapper.BizScoreMapper;
import com.cqu.gradeboot.biz.mapper.BizStudentMapper;
import com.cqu.gradeboot.biz.mapper.BizTeacherMapper;
import com.cqu.gradeboot.common.BizException;
import com.cqu.gradeboot.common.ErrorCode;
import com.cqu.gradeboot.common.RoleCode;
import com.cqu.gradeboot.security.DataScope;
import com.cqu.gradeboot.security.LoginUser;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 数据权限判定公共组件（评审整改 B2：消除 SELP 维度解析的四处复制实现）。
 *
 * <p>把"登录账号 id → 本人业务档案 id → 可见数据维度"的解析收口到本组件：
 * SelectService / ClassService / StudentService 三处私有实现改调本组件，
 * M5 ScoreService 的录分/发布判定（任教班可录、学生仅本人成绩可读）
 * <strong>也必须走本组件</strong>，禁止再复制一份档案反查逻辑。</p>
 *
 * <p>判定口径（plan §5.2 数据范围 SELF 迁移）：判定用实体 user_id 关联
 * （biz_teacher / biz_student 反查本人档案），不信任任何请求参数；
 * 越权统一 403，不区分"不存在"与"无权"避免探测。</p>
 *
 * @author 20240395严浩睿
 */
@Service
public class DataScopeResolver {

    /** 学生 Mapper（SELF 维度解析） */
    private final BizStudentMapper bizStudentMapper;

    /** 教师 Mapper（SELF 维度解析） */
    private final BizTeacherMapper bizTeacherMapper;

    /** 教学班 Mapper（TEACHER 任教班维度解析） */
    private final BizClassMapper bizClassMapper;

    /** 成绩/选课 Mapper（STUDENT 已选判定） */
    private final BizScoreMapper bizScoreMapper;

    /**
     * 构造注入全部依赖。
     *
     * @param bizStudentMapper 学生 Mapper
     * @param bizTeacherMapper 教师 Mapper
     * @param bizClassMapper   教学班 Mapper
     * @param bizScoreMapper   成绩/选课 Mapper
     */
    public DataScopeResolver(BizStudentMapper bizStudentMapper,
                             BizTeacherMapper bizTeacherMapper,
                             BizClassMapper bizClassMapper,
                             BizScoreMapper bizScoreMapper) {
        this.bizStudentMapper = bizStudentMapper;
        this.bizTeacherMapper = bizTeacherMapper;
        this.bizClassMapper = bizClassMapper;
        this.bizScoreMapper = bizScoreMapper;
    }

    /**
     * 按登录账号 id 反查本人学生档案 id。
     *
     * @param userId 登录账号 id
     * @return 学生档案 id；未绑定返回 null
     */
    public Long findStudentIdByUserId(Long userId) {
        BizStudent self = bizStudentMapper.selectOne(
                new LambdaQueryWrapper<BizStudent>().eq(BizStudent::getUserId, userId));
        return self == null ? null : self.getId();
    }

    /**
     * 按登录账号 id 反查本人教师档案 id。
     *
     * @param userId 登录账号 id
     * @return 教师档案 id；未绑定返回 null
     */
    public Long findTeacherIdByUserId(Long userId) {
        BizTeacher self = bizTeacherMapper.selectOne(
                new LambdaQueryWrapper<BizTeacher>().eq(BizTeacher::getUserId, userId));
        return self == null ? null : self.getId();
    }

    /**
     * 解析登录账号（教师）的<strong>任教教学班 id 集合</strong>。
     *
     * <p>解析链：登录账号 id → biz_teacher.user_id 反查本人教师<strong>档案 id</strong>
     * → biz_class.teacher_id = 档案 id 取任教班 id 集合。</p>
     *
     * <p>注意：biz_class.teacher_id 关联的是教师<strong>档案</strong> id（biz_teacher.id），
     * 不是登录账号 id（sys_user.id）——两套 id 不可混用（评审整改 A1 的根因）。</p>
     *
     * @param userId 登录账号 id
     * @return 任教班 id 集合；无档案或无任教班返回空集合（恒不越权）
     */
    public List<Long> findTaughtClassIdsByUserId(Long userId) {
        Long teacherId = findTeacherIdByUserId(userId);
        if (teacherId == null) {
            return Collections.emptyList();
        }
        return bizClassMapper.selectList(
                        new LambdaQueryWrapper<BizClass>()
                                .eq(BizClass::getTeacherId, teacherId)
                                .select(BizClass::getId))
                .stream().map(BizClass::getId).filter(id -> id != null && id != 0L)
                .collect(Collectors.toList());
    }

    /**
     * 单班级读权限断言（ClassService.get 等单查场景用）：
     * ADMIN（ALL）放行；TEACHER 仅本人任教班；STUDENT 仅本人已选班级
     * （uk_sc 成绩行存在即视为已选）；其余角色（NONE/未知/无档案绑定）一律 403。
     *
     * @param user    当前登录用户
     * @param classId 目标教学班 id
     * @throws BizException 越权（403）
     */
    public void assertClassReadable(LoginUser user, Long classId) {
        if (user.getDataScope() == DataScope.ALL) {
            return; // ADMIN：全部可见
        }
        if (user.getRoles().contains(RoleCode.TEACHER)) {
            Long teacherId = findTeacherIdByUserId(user.getUserId());
            if (teacherId != null) {
                long taught = bizClassMapper.selectCount(new LambdaQueryWrapper<BizClass>()
                        .eq(BizClass::getId, classId)
                        .eq(BizClass::getTeacherId, teacherId));
                if (taught > 0) {
                    return;
                }
            }
            throw new BizException(ErrorCode.FORBIDDEN, "只能查看本人任教的教学班");
        }
        if (user.getRoles().contains(RoleCode.STUDENT)) {
            Long studentId = findStudentIdByUserId(user.getUserId());
            if (studentId != null) {
                long selected = bizScoreMapper.selectCount(new LambdaQueryWrapper<BizScore>()
                        .eq(BizScore::getStudentId, studentId)
                        .eq(BizScore::getClassId, classId));
                if (selected > 0) {
                    return;
                }
            }
            throw new BizException(ErrorCode.FORBIDDEN, "只能查看本人已选的教学班");
        }
        throw new BizException(ErrorCode.FORBIDDEN, "没有查看该教学班的权限");
    }

    /**
     * 学生档案"本人"断言（M5 学生成绩单/雷达等"仅本人数据"场景用）：
     * ADMIN（ALL）放行；STUDENT 必须已绑定档案且目标 studentId=本人档案 id；
     * 其余角色一律 403。
     *
     * @param user      当前登录用户
     * @param studentId 目标学生档案 id
     * @throws BizException 越权（403）
     */
    public void assertStudentSelf(LoginUser user, Long studentId) {
        if (user.getDataScope() == DataScope.ALL) {
            return; // ADMIN：放行
        }
        if (user.getRoles().contains(RoleCode.STUDENT)) {
            Long selfId = findStudentIdByUserId(user.getUserId());
            if (selfId != null && selfId.equals(studentId)) {
                return;
            }
            throw new BizException(ErrorCode.FORBIDDEN, "只能访问本人数据");
        }
        throw new BizException(ErrorCode.FORBIDDEN, "仅学生可访问本人数据");
    }
}
