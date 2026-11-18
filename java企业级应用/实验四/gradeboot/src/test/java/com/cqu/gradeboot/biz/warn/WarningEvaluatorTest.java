package com.cqu.gradeboot.biz.warn;

import com.cqu.gradeboot.MybatisLambdaCacheInitializer;
import com.cqu.gradeboot.biz.entity.BizClass;
import com.cqu.gradeboot.biz.entity.BizScore;
import com.cqu.gradeboot.biz.entity.BizStudent;
import com.cqu.gradeboot.biz.entity.BizWarning;
import com.cqu.gradeboot.biz.mapper.BizClassMapper;
import com.cqu.gradeboot.biz.mapper.BizScoreMapper;
import com.cqu.gradeboot.biz.mapper.BizStudentMapper;
import com.cqu.gradeboot.biz.mapper.BizWarningMapper;
import com.cqu.gradeboot.biz.mapper.row.GpaScoreRow;
import com.cqu.gradeboot.event.ScorePublishedEvent;
import com.cqu.gradeboot.notify.SsePushService;
import com.cqu.gradeboot.rbac.entity.SysNotification;
import com.cqu.gradeboot.rbac.mapper.SysNotificationMapper;
import com.cqu.gradeboot.strategy.GpaPolicy;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * 学业预警评估器单元测试（M8 收口，对应任务书 WarningEvaluatorTest 条目）。
 *
 * <p>覆盖口径（implement.md M7.1 权威口径）：</p>
 * <ul>
 *   <li><strong>发布不及格分 → COURSE_FAIL 生成 + 通知</strong>：已发布行
 *       total &lt; 60 触发 HIGH 级预警 upsert（insert 新行）并给学生绑定账号
 *       写 WARN 通知 + SSE 推送（{@code notifyStudent} 全链路断言）；</li>
 *   <li><strong>同级重复发布 → 通知抑制</strong>：已存在未解决的同型预警且
 *       级别不变时，只刷新 content/level（update），<strong>不写通知、不推送</strong>
 *       ——防重复发布产生重复 toast 与红点虚增（M7 评审整改核心断言）；</li>
 *   <li><strong>GPA_LOW 触发线 2.0</strong>：行政班加权 GPA &lt; 2.0 才 upsert；
 *       绩点达标（≥2.0）与"无已发布成绩"（空行集）都不误警——GPA=0 是
 *       "无数据"而非"绩点低"的排除口径。</li>
 * </ul>
 *
 * <p>选型说明：WarningEvaluator 的协作者全是 Mapper 接口 + SsePushService，
 * 用 Mockito 固定"已发布行/学生档案/既有预警"三类输入即可精确驱动
 * upsert 的三条分支（insert / update-suppress / skip）；事件监听方法
 * {@code onScorePublished} 虽带 {@code @Async}/{@code @Transactional}
 * 注解，脱离 Spring 容器即普通 public 方法，直接调用无副作用。</p>
 *
 * @author 20240395严浩睿
 */
class WarningEvaluatorTest {

    /** 成绩 Mapper mock（已发布行 + GPA 行投影） */
    private BizScoreMapper bizScoreMapper;

    /** 教学班 Mapper mock（classId → courseId 解析） */
    private BizClassMapper bizClassMapper;

    /** 学生 Mapper mock（档案/账号/行政班解析） */
    private BizStudentMapper bizStudentMapper;

    /** 预警 Mapper mock（upsert 读写） */
    private BizWarningMapper bizWarningMapper;

    /** 通知 Mapper mock（WARN 通知落库） */
    private SysNotificationMapper sysNotificationMapper;

    /** SSE 推送服务 mock（实时推送验证） */
    private SsePushService ssePushService;

    /** 被测评估器（GpaPolicy 用真实实例——映射表是被测逻辑的一部分） */
    private WarningEvaluator evaluator;

    /** 发布事件中的教学班 id */
    private static final Long CLASS_ID = 1L;

    /** 触发预警的学生档案 id（与种子 student 29 同型：不及格样本） */
    private static final Long STUDENT_ID = 29L;

    /** 学生绑定账号 id（sys_user.id，与种子 s001=3 同型） */
    private static final Long USER_ID = 3L;

    /** 学生的行政班（GPA 评估分组键） */
    private static final String ADMIN_CLASS = "计算机2401";

    /**
     * 初始化 MP lambda 缓存（纯单测无 Spring 容器，wrapper 构建前必须显式初始化，
     * 否则 "can not find lambda cache"——见 MybatisLambdaCacheInitializer 说明）。
     */
    @BeforeAll
    static void initLambdaCache() {
        MybatisLambdaCacheInitializer.init(BizScore.class, BizWarning.class,
                BizStudent.class, BizClass.class);
    }

    /**
     * 每例前重建 mock 与被测实例。
     */
    @BeforeEach
    void setUp() {
        bizScoreMapper = mock(BizScoreMapper.class);
        bizClassMapper = mock(BizClassMapper.class);
        bizStudentMapper = mock(BizStudentMapper.class);
        bizWarningMapper = mock(BizWarningMapper.class);
        sysNotificationMapper = mock(SysNotificationMapper.class);
        ssePushService = mock(SsePushService.class);
        evaluator = new WarningEvaluator(bizScoreMapper, bizClassMapper, bizStudentMapper,
                bizWarningMapper, sysNotificationMapper, new GpaPolicy(), ssePushService);
    }

    /**
     * 构造教学班。
     *
     * @return BizClass 实例（数据结构班：courseId=2）
     */
    private BizClass clazz() {
        BizClass clazz = new BizClass();
        clazz.setId(CLASS_ID);
        clazz.setName("数据结构-01班");
        clazz.setCourseId(2L);
        return clazz;
    }

    /**
     * 构造已发布成绩行。
     *
     * @param total 总分
     * @return BizScore 实例（status=1 已发布）
     */
    private BizScore publishedRow(String total) {
        BizScore row = new BizScore();
        row.setId(99L);
        row.setStudentId(STUDENT_ID);
        row.setClassId(CLASS_ID);
        row.setTotal(new BigDecimal(total));
        row.setStatus(1);
        return row;
    }

    /**
     * 构造学生档案。
     *
     * @return BizStudent 实例（绑定账号 + 行政班）
     */
    private BizStudent student() {
        BizStudent student = new BizStudent();
        student.setId(STUDENT_ID);
        student.setUserId(USER_ID);
        student.setAdminClass(ADMIN_CLASS);
        return student;
    }

    /**
     * 构造 GPA 行投影。
     *
     * @param total 总分
     * @return GpaScoreRow 实例
     */
    private GpaScoreRow gpaRow(String total) {
        GpaScoreRow row = new GpaScoreRow();
        row.setStudentId(STUDENT_ID);
        row.setStudentName("邓诗涵");
        row.setTotal(new BigDecimal(total));
        row.setCredit(new BigDecimal("4.0"));
        return row;
    }

    /**
     * 构造发布事件（本班 + 单学生快照）。
     *
     * @return ScorePublishedEvent 实例
     */
    private ScorePublishedEvent event() {
        return new ScorePublishedEvent(CLASS_ID, List.of(STUDENT_ID), "数据结构", "数据结构-01班", "t001");
    }

    /**
     * 场景一：发布不及格分 → COURSE_FAIL 生成 + 通知 + SSE 推送。
     */
    @Test
    @DisplayName("发布不及格分：COURSE_FAIL 生成 + WARN 通知 + SSE 推送")
    void courseFailGeneratesWarningAndNotification() {
        when(bizClassMapper.selectById(CLASS_ID)).thenReturn(clazz());
        // 该班已发布行含一条 55 分（低于 60 及格线）
        when(bizScoreMapper.selectList(any())).thenReturn(List.of(publishedRow("55")));
        // 无既有预警 → insert 新行路径
        when(bizWarningMapper.selectOne(any())).thenReturn(null);
        // 学生档案解析（upsert 后 notifyStudent 回查账号）
        when(bizStudentMapper.selectOne(any())).thenReturn(student());
        // GPA 路径：行政班无行（本场景只验证 COURSE_FAIL）
        when(bizScoreMapper.selectGpaRows(ADMIN_CLASS)).thenReturn(List.of());
        when(bizStudentMapper.selectList(any())).thenReturn(List.of(student()));

        evaluator.onScorePublished(event());

        // 1) 预警 insert：COURSE_FAIL / HIGH / NEW 三要素 + 学生/班级/课程定位
        ArgumentCaptor<BizWarning> warningCaptor = ArgumentCaptor.forClass(BizWarning.class);
        verify(bizWarningMapper).insert(warningCaptor.capture());
        BizWarning inserted = warningCaptor.getValue();
        assertEquals(STUDENT_ID, inserted.getStudentId(), "预警必须定位到学生档案");
        assertEquals("COURSE_FAIL", inserted.getWarningType(), "类型必须为 COURSE_FAIL");
        assertEquals("HIGH", inserted.getLevel(), "单科不及格级别必须为 HIGH");
        assertEquals("NEW", inserted.getStatus(), "新建预警状态必须为 NEW");
        assertEquals(CLASS_ID, inserted.getClassId(), "COURSE_FAIL 必须填教学班 id");
        assertEquals(2L, inserted.getCourseId(), "COURSE_FAIL 必须填课程 id");
        assertTrue(inserted.getContent().contains("55"), "content 必须含触发分数");

        // 2) 通知落库：WARN 类型 / "学业预警"标题 / 未读
        ArgumentCaptor<SysNotification> notifCaptor = ArgumentCaptor.forClass(SysNotification.class);
        verify(sysNotificationMapper).insert(notifCaptor.capture());
        SysNotification notif = notifCaptor.getValue();
        assertEquals(USER_ID, notif.getUserId(), "通知接收者必须是学生绑定账号");
        assertEquals("WARN", notif.getType(), "通知类型必须为 WARN");
        assertEquals("学业预警", notif.getTitle(), "通知标题必须为学业预警");
        assertEquals(0, notif.getIsRead(), "新通知必须未读");

        // 3) SSE 实时推送（在线学生秒级收到）
        verify(ssePushService).push(eq(USER_ID), eq("学业预警"), any(), eq("WARN"));
    }

    /**
     * 场景二：同级重复发布 → 只刷新 content/level，通知抑制（不写通知不推送）。
     */
    @Test
    @DisplayName("同级重复触发：通知抑制——只刷新 content，不写通知不推送")
    void sameLevelRepeatSuppressesNotification() {
        when(bizClassMapper.selectById(CLASS_ID)).thenReturn(clazz());
        when(bizScoreMapper.selectList(any())).thenReturn(List.of(publishedRow("55")));
        // 已存在未解决的 HIGH 级 COURSE_FAIL（同级）
        BizWarning existing = new BizWarning();
        existing.setId(501L);
        existing.setStudentId(STUDENT_ID);
        existing.setWarningType("COURSE_FAIL");
        existing.setLevel("HIGH");
        existing.setStatus("NEW");
        existing.setContent("旧内容");
        when(bizWarningMapper.selectOne(any())).thenReturn(existing);
        when(bizStudentMapper.selectList(any())).thenReturn(List.of(student()));
        when(bizScoreMapper.selectGpaRows(ADMIN_CLASS)).thenReturn(List.of());

        evaluator.onScorePublished(event());

        // 1) 幂等刷新：必须走 update 而不是 insert
        verify(bizWarningMapper, never()).insert(any(BizWarning.class));
        verify(bizWarningMapper).update(isNull(), any());

        // 2) 通知抑制：同级内容刷新不是新结论，绝不重复写通知/推送
        //    （防前端 toast 与红点随每次发布重复 +1）
        verify(sysNotificationMapper, never()).insert(any(SysNotification.class));
        verify(ssePushService, never()).push(any(), any(), any(), any());
    }

    /**
     * 场景二补：级别变化（HIGH → MID）必须重新通知（严重程度变化是新结论）。
     *
     * <p>与场景二互为对照，证明"通知抑制"的判据精确落在<strong>级别不变</strong>上，
     * 而非一刀切抑制。</p>
     */
    @Test
    @DisplayName("级别变化：既有预警级别改变时必须重新通知")
    void levelChangeNotifiesAgain() {
        when(bizClassMapper.selectById(CLASS_ID)).thenReturn(clazz());
        when(bizScoreMapper.selectList(any())).thenReturn(List.of(publishedRow("55")));
        // 既有预警是 MID（异常：COURSE_FAIL 恒 HIGH，此处模拟级别漂移场景）
        BizWarning existing = new BizWarning();
        existing.setId(502L);
        existing.setStudentId(STUDENT_ID);
        existing.setWarningType("COURSE_FAIL");
        existing.setLevel("MID");
        existing.setStatus("NEW");
        when(bizWarningMapper.selectOne(any())).thenReturn(existing);
        when(bizStudentMapper.selectOne(any())).thenReturn(student());
        when(bizStudentMapper.selectList(any())).thenReturn(List.of(student()));
        when(bizScoreMapper.selectGpaRows(ADMIN_CLASS)).thenReturn(List.of());

        evaluator.onScorePublished(event());

        verify(bizWarningMapper, never()).insert(any(BizWarning.class));
        verify(sysNotificationMapper).insert(any(SysNotification.class)); // 级别变化必须通知
        verify(ssePushService).push(eq(USER_ID), eq("学业预警"), any(), eq("WARN"));
    }

    /**
     * 场景三：GPA_LOW 触发线 2.0——加权 GPA 低于 2.0 才生成 GPA_LOW 预警。
     */
    @Test
    @DisplayName("GPA_LOW 触发线：行政班加权 GPA 低于 2.0 才生成")
    void gpaLowTriggersBelowLine() {
        when(bizClassMapper.selectById(CLASS_ID)).thenReturn(clazz());
        // 本班已发布成绩全部及格（不触发 COURSE_FAIL，隔离 GPA 路径）
        when(bizScoreMapper.selectList(any())).thenReturn(List.of(publishedRow("88")));
        when(bizStudentMapper.selectList(any())).thenReturn(List.of(student()));
        // 行政班已发布行：55 分 → 绩点 0 → GPA 0.00 < 2.0
        when(bizScoreMapper.selectGpaRows(ADMIN_CLASS)).thenReturn(List.of(gpaRow("55")));
        when(bizWarningMapper.selectOne(any())).thenReturn(null);
        when(bizStudentMapper.selectOne(any())).thenReturn(student());

        evaluator.onScorePublished(event());

        ArgumentCaptor<BizWarning> warningCaptor = ArgumentCaptor.forClass(BizWarning.class);
        verify(bizWarningMapper).insert(warningCaptor.capture());
        BizWarning inserted = warningCaptor.getValue();
        assertEquals("GPA_LOW", inserted.getWarningType(), "类型必须为 GPA_LOW");
        assertEquals("MID", inserted.getLevel(), "绩点偏低级别必须为 MID");
        assertNull(inserted.getClassId(), "GPA_LOW 是行政班粒度，class_id 恒 NULL");
        assertNull(inserted.getCourseId(), "GPA_LOW 是行政班粒度，course_id 恒 NULL");
        assertTrue(inserted.getContent().contains("2.0"), "content 必须含 2.0 预警线");
        verify(sysNotificationMapper).insert(any(SysNotification.class)); // GPA_LOW 同样推送通知
    }

    /**
     * 场景三补：绩点达标（GPA ≥ 2.0）不误警——"不生成"与"生成"互为对照。
     */
    @Test
    @DisplayName("GPA 达标：加权 GPA 不低于 2.0 时不生成 GPA_LOW")
    void gpaAtOrAboveLineNoWarning() {
        when(bizClassMapper.selectById(CLASS_ID)).thenReturn(clazz());
        when(bizScoreMapper.selectList(any())).thenReturn(List.of(publishedRow("88")));
        when(bizStudentMapper.selectList(any())).thenReturn(List.of(student()));
        // 68 分 → 绩点 2.0 → GPA 2.00 恰达线（compareTo >= 0 不触发）
        when(bizScoreMapper.selectGpaRows(ADMIN_CLASS)).thenReturn(List.of(gpaRow("68")));

        evaluator.onScorePublished(event());

        verify(bizWarningMapper, never()).insert(any(BizWarning.class));
        verify(sysNotificationMapper, never()).insert(any(SysNotification.class));
    }

    /**
     * 场景三补：无已发布成绩（空行集）不误警——GPA=0 是"无数据"而非"绩点低"。
     */
    @Test
    @DisplayName("无数据不误警：行政班无已发布成绩时不生成 GPA_LOW")
    void emptyGpaRowsNoWarning() {
        when(bizClassMapper.selectById(CLASS_ID)).thenReturn(clazz());
        when(bizScoreMapper.selectList(any())).thenReturn(List.of(publishedRow("88")));
        when(bizStudentMapper.selectList(any())).thenReturn(List.of(student()));
        when(bizScoreMapper.selectGpaRows(ADMIN_CLASS)).thenReturn(List.of());

        evaluator.onScorePublished(event());

        verify(bizWarningMapper, never()).insert(any(BizWarning.class));
    }

    /**
     * 边界补：及格线 60 分恰不触发 COURSE_FAIL（{@code total < 60} 严格小于）。
     */
    @Test
    @DisplayName("及格线边界：total=60 恰不触发 COURSE_FAIL")
    void exactlySixtyNotCourseFail() {
        when(bizClassMapper.selectById(CLASS_ID)).thenReturn(clazz());
        when(bizScoreMapper.selectList(any())).thenReturn(List.of(publishedRow("60")));
        when(bizStudentMapper.selectList(any())).thenReturn(List.of(student()));
        when(bizScoreMapper.selectGpaRows(ADMIN_CLASS)).thenReturn(List.of(gpaRow("60")));

        evaluator.onScorePublished(event());

        // 60 分及格不触发单科预警；GPA=1.0 < 2.0 会触发 GPA_LOW——
        // 本断言只盯 COURSE_FAIL 不触发（insert 至多一次且类型为 GPA_LOW）
        ArgumentCaptor<BizWarning> warningCaptor = ArgumentCaptor.forClass(BizWarning.class);
        verify(bizWarningMapper, atMost(1)).insert(warningCaptor.capture());
        for (BizWarning warning : warningCaptor.getAllValues()) {
            assertEquals("GPA_LOW", warning.getWarningType(),
                    "60 分及格行不得触发 COURSE_FAIL");
        }
    }

    /**
     * 防御补：教学班缺失时静默跳过（不抛异常打穿发布主流程）。
     */
    @Test
    @DisplayName("班级缺失：selectById 返回 null 时静默跳过不写任何预警")
    void missingClassSkipsSilently() {
        when(bizClassMapper.selectById(CLASS_ID)).thenReturn(null);

        assertDoesNotThrow(() -> evaluator.onScorePublished(event()),
                "班级缺失必须静默跳过（预警失败不阻断发布主流程）");
        verify(bizWarningMapper, never()).insert(any(BizWarning.class));
        verify(sysNotificationMapper, never()).insert(any(SysNotification.class));
    }

    /**
     * 未绑定账号的学生：无通知接收者，预警照生成但跳过通知。
     */
    @Test
    @DisplayName("未绑定账号：生成预警但跳过通知（无接收者）")
    void unboundAccountSkipsNotification() {
        when(bizClassMapper.selectById(CLASS_ID)).thenReturn(clazz());
        when(bizScoreMapper.selectList(any())).thenReturn(List.of(publishedRow("55")));
        when(bizWarningMapper.selectOne(any())).thenReturn(null);
        // 档案存在但 user_id 为 null（种子 30 人中仅学生 1 绑定账号）
        BizStudent unbound = student();
        unbound.setUserId(null);
        when(bizStudentMapper.selectOne(any())).thenReturn(unbound);
        when(bizStudentMapper.selectList(any())).thenReturn(List.of(unbound));
        when(bizScoreMapper.selectGpaRows(ADMIN_CLASS)).thenReturn(List.of());

        evaluator.onScorePublished(event());

        verify(bizWarningMapper).insert(any(BizWarning.class));   // 预警照常生成
        verify(sysNotificationMapper, never()).insert(any(SysNotification.class)); // 无接收者不写通知
        verify(ssePushService, never()).push(any(), any(), any(), any());
    }

    /**
     * 验证 update 调用携带了内容刷新语义（场景二的机制证据）。
     */
    @Test
    @DisplayName("幂等刷新机制：update 命中原预警 id 且 SET content/level")
    void idempotentRefreshTargetsExistingRow() {
        when(bizClassMapper.selectById(CLASS_ID)).thenReturn(clazz());
        when(bizScoreMapper.selectList(any())).thenReturn(List.of(publishedRow("55")));
        BizWarning existing = new BizWarning();
        existing.setId(503L);
        existing.setStudentId(STUDENT_ID);
        existing.setWarningType("COURSE_FAIL");
        existing.setLevel("HIGH");
        existing.setStatus("READ"); // 已读认可的预警不因内容刷新回退状态
        when(bizWarningMapper.selectOne(any())).thenReturn(existing);
        when(bizStudentMapper.selectList(any())).thenReturn(List.of(student()));
        when(bizScoreMapper.selectGpaRows(ADMIN_CLASS)).thenReturn(List.of());

        evaluator.onScorePublished(event());

        ArgumentCaptor<com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<BizWarning>> captor =
                ArgumentCaptor.forClass(com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper.class);
        verify(bizWarningMapper).update(isNull(), captor.capture());
        // MP 的 wrapper 对 eq 等条件是惰性注册参数的（未物化 SQL 段前只含 set 值），
        // 故先物化再断言：既有预警 id 被命中、content 与 level 被刷新
        var updateWrapper = captor.getValue();
        updateWrapper.getSqlSegment();
        updateWrapper.getSqlSet();
        var params = updateWrapper.getParamNameValuePairs();
        assertTrue(params.containsValue(503L),
                "刷新必须命中既有预警 id（503），实际参数: " + params);
        assertTrue(params.values().stream()
                        .anyMatch(v -> v instanceof String s && s.contains("不及格")),
                "刷新必须 SET content（含触发分数文案），实际参数: " + params);
        assertTrue(params.containsValue("HIGH"),
                "刷新必须 SET level，实际参数: " + params);
    }
}

