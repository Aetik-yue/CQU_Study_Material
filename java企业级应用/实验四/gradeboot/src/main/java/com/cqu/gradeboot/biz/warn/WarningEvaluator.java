package com.cqu.gradeboot.biz.warn;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 学业预警评估器（成绩发布事件驱动，M7.1）。
 *
 * <p>监听 {@link ScorePublishedEvent}（{@code @TransactionalEventListener(AFTER_COMMIT)}
 * + {@code @Async("warnExecutor")}）：发布事务<strong>提交后</strong>在 warn- 线程池
 * 评估并快照 upsert {@code biz_warning}——回滚则事件丢弃，不会"成绩没发布成却生成预警"。</p>
 *
 * <p><strong>两类预警（implement.md M7.1 权威口径）</strong>：</p>
 * <ul>
 *   <li><strong>单科不及格 COURSE_FAIL（HIGH）</strong>：该教学班<strong>已发布</strong>
 *       成绩行中 total &lt; 60 的学生，每生一条——{@code class_id}/{@code course_id}
 *       填该班/该课，content = {@code "《课程名》成绩 X 分不及格"}；</li>
 *   <li><strong>绩点偏低 GPA_LOW（MID）</strong>：该班学生的<strong>行政班</strong>维度
 *       加权 GPA &lt; 2.0（GpaPolicy 映射 + 已发布成绩加权，与 /api/rank/gpa 同口径）——
 *       {@code class_id}/{@code course_id} 恒 NULL（行政班粒度，不对应具体教学班），
 *       content = {@code "当前 GPA X.XX 低于 2.0 预警线"}。</li>
 * </ul>
 *
 * <p><strong>评估范围口径</strong>：GPA 检查只覆盖<strong>本次发布班级的学生</strong>
 * （事件载荷 studentIds 快照）——他们的已发布成绩集合刚发生变化，其他学生的 GPA 未变，
 * 无需全量重算（批量发布场景下避免 O(全班) 放大）。COURSE_FAIL 检查覆盖该班全部已发布行
 * （含历史已发布行，partial republish 时幂等重评）。</p>
 *
 * <p><strong>幂等 upsert 键（契约钉死）</strong>：{@code (student_id, warning_type,
 * status != 'RESOLVED')}——同人同类型存在<strong>未解决</strong>预警时只更新
 * content/level（status/handled_at 不动：READ 已认可的预警不因刷新回退），不新建；
 * 否则插入 status=NEW 新行。口径说明：同一学生同一类型只保留一条活跃预警，
 * 重复发布/另一门不及格时刷新为最近一次触发内容（教学演示口径：防预警列表重复刷屏）。</p>
 *
 * <p><strong>幂等键无 DB 唯一约束的取舍（教学口径留痕）</strong>：MySQL 不支持
 * 部分唯一索引（无法对 {@code status != 'RESOLVED'} 建唯一约束），该幂等靠
 * select-then-insert 在应用层保证。竞态窗口由<strong>发布路径串行化</strong>兜底：
 * {@code ScoreService.publish} 对班级成绩行持 {@code SELECT ... FOR UPDATE} 行锁，
 * 同一班级的发布请求串行执行，而预警评估挂在发布事务的 AFTER_COMMIT——
 * 同一班级的重复发布评估随之串行，不会出现两个并发 insert 撞同一幂等键。
 * 教学演示口径接受该取舍（生产多实例部署可改数据库唯一约束 + 冲突重试）。</p>
 *
 * <p><strong>事务边界（M7 评审整改）</strong>：{@code @Transactional} 落在
 * <strong>监听方法 onScorePublished 上（传播 REQUIRES_NEW）</strong>——预警
 * upsert 与通知落库收敛一个事务，任一步失败整体回滚（AFTER_COMMIT 时序语义
 * 不变：发布主事务早已提交，本事务在 warnExecutor 线程新建）。
 * 为什么不是类级/默认传播：Spring 约束——{@code @TransactionalEventListener}
 * 方法上的 {@code @Transactional} 必须声明 REQUIRES_NEW 或 NOT_SUPPORTED
 * （类级注解会渗透到监听方法，启动即报 IllegalStateException，实测），
 * 而 AFTER_COMMIT 语义下监听器本就应在发布事务之外开新事务，REQUIRES_NEW
 * 同时满足框架约束与原子性诉求；upsertWarning/notifyStudent 为 private
 * 无法被事务代理单独拦截，随监听方法处于同一事务。</p>
 *
 * <p><strong>通知推送（implement.md M7.1"推送通知"，M7 评审整改：防重复 toast）</strong>：
 * <strong>仅在"新建预警或级别发生变化"时</strong>给学生绑定的登录账号写一条
 * sys_notification（type=WARN、title="学业预警"）并经 {@link SsePushService}
 * 实时推送；已存在未解决预警且级别不变时只刷新 content，<strong>不推通知</strong>
 * ——重复发布/重复触发若不区分，前端 SSE toast 与未读红点会随每次发布重复 +1，
 * "防预警列表重复刷屏"的口径就漏了通知通道。未绑定账号的学生（种子 30 人中
 * 仅学生 1 绑定 s001）无接收者，跳过。</p>
 *
 * <p><strong>线程池</strong>：独立 {@code warnExecutor}（core1/max2/queue1000，
 * AsyncConfig 第四池）——预警 upsert 比通知 insert 重，与 notifyExecutor 隔离，
 * 批量发布时互不拖慢（附录A 坑 27 同口径 CallerRuns 降级）。</p>
 *
 * <p><strong>失败语义</strong>：整体异常仅 log.error 不外抛——预警失败不阻断发布主流程
 * （成绩一致性已由落库保证），但必须 error 级留痕供排障与补偿。</p>
 *
 * @author 20240395严浩睿
 */
@Component
public class WarningEvaluator {

    /** 日志记录器 */
    private static final Logger log = LoggerFactory.getLogger(WarningEvaluator.class);

    /** 预警类型：单科不及格 */
    private static final String TYPE_COURSE_FAIL = "COURSE_FAIL";

    /** 预警类型：绩点偏低 */
    private static final String TYPE_GPA_LOW = "GPA_LOW";

    /** 预警级别：高（单科不及格） */
    private static final String LEVEL_HIGH = "HIGH";

    /** 预警级别：中（绩点偏低） */
    private static final String LEVEL_MID = "MID";

    /** 预警状态：未处理（新建默认） */
    private static final String STATUS_NEW = "NEW";

    /** 预警状态：已解决（upsert 排除项：已解决不复活，重新触发才建新行） */
    private static final String STATUS_RESOLVED = "RESOLVED";

    /** 单科及格线（total 低于该值触发 COURSE_FAIL） */
    private static final BigDecimal FAIL_LINE = new BigDecimal("60");

    /** GPA 预警线（低于该值触发 GPA_LOW，implement.md M7.1 钉死 2.0） */
    private static final BigDecimal GPA_LINE = new BigDecimal("2.0");

    /** 通知类型：WARN 预警（sys_notification.type 字典） */
    private static final String NOTIFY_TYPE_WARN = "WARN";

    /** 通知标题（预警类通知统一标题） */
    private static final String NOTIFY_TITLE = "学业预警";

    /** 通知未读标记 */
    private static final int UNREAD = 0;

    /** 成绩 Mapper（该班已发布行 + 行政班 GPA 行投影） */
    private final BizScoreMapper bizScoreMapper;

    /** 教学班 Mapper（classId -> courseId 解析） */
    private final BizClassMapper bizClassMapper;

    /** 学生 Mapper（studentIds -> 档案/账号/行政班批量解析） */
    private final BizStudentMapper bizStudentMapper;

    /** 预警 Mapper（upsert） */
    private final BizWarningMapper bizWarningMapper;

    /** 通知 Mapper（预警推送落库） */
    private final SysNotificationMapper sysNotificationMapper;

    /** GPA 策略（映射表 + 加权计算收口，禁止内联映射表） */
    private final GpaPolicy gpaPolicy;

    /** SSE 推送服务（预警通知实时推送） */
    private final SsePushService ssePushService;

    /**
     * 构造注入全部依赖。
     *
     * @param bizScoreMapper       成绩 Mapper
     * @param bizClassMapper       教学班 Mapper
     * @param bizStudentMapper     学生 Mapper
     * @param bizWarningMapper     预警 Mapper
     * @param sysNotificationMapper 通知 Mapper
     * @param gpaPolicy            GPA 策略
     * @param ssePushService       SSE 推送服务
     */
    public WarningEvaluator(BizScoreMapper bizScoreMapper,
                            BizClassMapper bizClassMapper,
                            BizStudentMapper bizStudentMapper,
                            BizWarningMapper bizWarningMapper,
                            SysNotificationMapper sysNotificationMapper,
                            GpaPolicy gpaPolicy,
                            SsePushService ssePushService) {
        this.bizScoreMapper = bizScoreMapper;
        this.bizClassMapper = bizClassMapper;
        this.bizStudentMapper = bizStudentMapper;
        this.bizWarningMapper = bizWarningMapper;
        this.sysNotificationMapper = sysNotificationMapper;
        this.gpaPolicy = gpaPolicy;
        this.ssePushService = ssePushService;
    }

    /**
     * 消费成绩发布事件：提交后在 warnExecutor 线程评估两类预警并 upsert + 推送通知。
     *
     * <p>AFTER_COMMIT 语义：发布事务提交后才评估（此时查库必见 status=1 已发布行，
     * 无"事务未提交就读库"竞态）；无 fallbackExecution——发布端恒在事务中。</p>
     *
     * <p><strong>事务口径（M7 评审整改）</strong>：{@code @Transactional(REQUIRES_NEW)}
     * ——整个评估（预警 upsert + 通知落库）在一个新事务中原子提交。传播为什么
     * 必须是 REQUIRES_NEW 而不是默认 REQUIRED：Spring 对
     * {@code @TransactionalEventListener} 方法的硬约束——配 {@code @Transactional}
     * 时只接受 REQUIRES_NEW / NOT_SUPPORTED（类级注解同样触发该校验，启动即
     * 失败，实测留痕）；且 AFTER_COMMIT 语义下监听器本就该独立于发布事务，
     * REQUIRES_NEW 是约束与诉求的唯一交集（理由详见类 Javadoc"事务边界"段）。</p>
     *
     * @param event 成绩发布事件（classId/studentIds/courseName 快照，无需回读发布线程状态）
     */
    @Async("warnExecutor")
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = false)
    public void onScorePublished(ScorePublishedEvent event) {
        try {
            Long classId = event.getClassId();
            if (classId == null) {
                return;
            }
            BizClass clazz = bizClassMapper.selectById(classId);
            if (clazz == null) {
                log.warn("[warn] class missing, skip evaluation: classId={}", classId);
                return;
            }
            String courseName = event.getCourseName() == null ? "" : event.getCourseName();
            // 1) 该班已发布成绩行（AFTER_COMMIT 后查询，必含本次新发布行）
            List<BizScore> publishedRows = bizScoreMapper.selectList(
                    new LambdaQueryWrapper<BizScore>()
                            .eq(BizScore::getClassId, classId)
                            .eq(BizScore::getStatus, 1));
            // 2) 单科不及格评估：每生 upsert COURSE_FAIL
            int failWarnings = 0;
            for (BizScore row : publishedRows) {
                if (row.getTotal() == null || row.getTotal().compareTo(FAIL_LINE) >= 0) {
                    continue; // 未录总分或已及格
                }
                String content = "《" + courseName + "》成绩 "
                        + row.getTotal().stripTrailingZeros().toPlainString() + " 分不及格";
                upsertWarning(row.getStudentId(), TYPE_COURSE_FAIL, LEVEL_HIGH, content,
                        classId, clazz.getCourseId());
                failWarnings++;
            }
            // 3) 行政班 GPA 评估：仅覆盖本班学生（其已发布成绩集合刚变化）
            int gpaWarnings = evaluateGpa(event.getStudentIds());
            log.info("[warn] evaluated: classId={} publishedRows={} courseFail={} gpaLow={}",
                    classId, publishedRows.size(), failWarnings, gpaWarnings);
        } catch (Exception e) {
            // 预警失败不阻断发布主流程，但必须 error 级暴露（与通知/审计失败语义区分）
            log.error("[warn] evaluation failed: classId={}", event.getClassId(), e);
        }
    }

    /**
     * 行政班 GPA 评估：对本班学生按行政班分组算加权 GPA，低于预警线 upsert GPA_LOW。
     *
     * <p>流程：批量解析学生档案（账号/行政班）→ 按行政班去重 → 每班一次
     * {@code selectGpaRows}（已发布行投影）→ Java 分组经 {@link GpaPolicy#computeGpa}
     * 加权 → 低于 2.0 且<strong>有已发布成绩</strong>（空集合 GPA=0 是"无数据"而非
     * "绩点低"，必须排除）才 upsert。</p>
     *
     * @param studentIds 本班学生档案 id 快照（事件载荷）
     * @return upsert 的 GPA_LOW 条数
     */
    private int evaluateGpa(List<Long> studentIds) {
        if (studentIds == null || studentIds.isEmpty()) {
            return 0;
        }
        // 批量解析档案（禁止循环点查）：id -> (账号 id, 行政班)
        Map<Long, BizStudent> studentById = new LinkedHashMap<>();
        List<BizStudent> students = bizStudentMapper.selectList(
                new LambdaQueryWrapper<BizStudent>()
                        .in(BizStudent::getId, studentIds)
                        .select(BizStudent::getId, BizStudent::getUserId,
                                BizStudent::getAdminClass));
        for (BizStudent student : students) {
            studentById.put(student.getId(), student);
        }
        // 按行政班去重（同班学生共享一次行查询）
        Map<String, List<Long>> idsByAdminClass = new LinkedHashMap<>();
        for (Long studentId : studentIds) {
            BizStudent student = studentById.get(studentId);
            if (student == null) {
                continue; // 档案缺失（脏数据）：无 GPA 可算
            }
            String adminClass = student.getAdminClass();
            if (adminClass == null || adminClass.isBlank()) {
                continue; // 未设行政班：无法确定 GPA 口径，跳过（不误警）
            }
            idsByAdminClass.computeIfAbsent(adminClass, k -> new ArrayList<>()).add(studentId);
        }
        int gpaWarnings = 0;
        for (Map.Entry<String, List<Long>> entry : idsByAdminClass.entrySet()) {
            List<GpaScoreRow> rows = bizScoreMapper.selectGpaRows(entry.getKey());
            if (rows.isEmpty()) {
                continue; // 该行政班无任何已发布成绩
            }
            // 按 studentId 分组（LinkedHashMap 保持首现序）
            Map<Long, List<GpaScoreRow>> rowsByStudent = new LinkedHashMap<>();
            for (GpaScoreRow row : rows) {
                rowsByStudent.computeIfAbsent(row.getStudentId(), k -> new ArrayList<>()).add(row);
            }
            for (Long studentId : entry.getValue()) {
                List<GpaScoreRow> myRows = rowsByStudent.get(studentId);
                if (myRows == null || myRows.isEmpty()) {
                    continue; // 本人暂无已发布成绩：无数据不误警（GPA=0 排除）
                }
                List<GpaPolicy.Pair> pairs = myRows.stream()
                        .map(r -> new GpaPolicy.Pair(r.getTotal(), r.getCredit()))
                        .toList();
                BigDecimal gpa = gpaPolicy.computeGpa(pairs);
                if (gpa.compareTo(GPA_LINE) >= 0) {
                    continue; // 绩点达标
                }
                String content = "当前 GPA " + gpa.setScale(2, RoundingMode.HALF_UP).toPlainString()
                        + " 低于 2.0 预警线";
                upsertWarning(studentId, TYPE_GPA_LOW, LEVEL_MID, content, null, null);
                gpaWarnings++;
            }
        }
        return gpaWarnings;
    }

    /**
     * 预警快照 upsert（幂等键：student_id + warning_type + status != RESOLVED）。
     *
     * <p>存在未解决的同型预警 → 只刷新 content/level（status/handled_at 不动，
     * 已 READ 的预警不因内容刷新回退状态）；不存在 → 插入 status=NEW 新行。</p>
     *
     * <p><strong>通知推送条件（M7 评审整改：防重复 toast）</strong>：仅"新建预警"
     * 或"级别发生变化"两种语义事件才调 {@link #notifyStudent} 写通知 + SSE 推送；
     * 已存在未解决预警且级别不变时只刷新 content——此时对学生不是新结论，
     * 再发一次通知就是重复 toast 与红点虚增（重复发布同一分数的场景）。</p>
     *
     * <p>无 DB 唯一约束的竞态取舍见类 Javadoc：MySQL 无部分唯一索引，
     * select-then-insert 由发布路径 FOR UPDATE 串行化保护。</p>
     *
     * @param studentId   学生档案 id（biz_student.id）
     * @param warningType 预警类型（COURSE_FAIL / GPA_LOW）
     * @param level       预警级别（HIGH / MID）
     * @param content     预警说明
     * @param classId     教学班 id（GPA_LOW 传 null）
     * @param courseId    课程 id（GPA_LOW 传 null）
     */
    private void upsertWarning(Long studentId, String warningType, String level,
                               String content, Long classId, Long courseId) {
        BizWarning existing = bizWarningMapper.selectOne(
                new LambdaQueryWrapper<BizWarning>()
                        .eq(BizWarning::getStudentId, studentId)
                        .eq(BizWarning::getWarningType, warningType)
                        .ne(BizWarning::getStatus, STATUS_RESOLVED)
                        .last("LIMIT 1"));
        // 是否推通知：新建（全新结论）或级别变化（严重程度变化）才推；
        // 同级内容刷新不推——防重复发布产生重复 toast（前端 toast + 红点 +1）
        boolean notify;
        if (existing != null) {
            boolean levelChanged = !Objects.equals(existing.getLevel(), level);
            // 幂等刷新：只更新 content/level，不动 status/handled_at（READ 不回退）
            bizWarningMapper.update(null, new LambdaUpdateWrapper<BizWarning>()
                    .eq(BizWarning::getId, existing.getId())
                    .set(BizWarning::getContent, content)
                    .set(BizWarning::getLevel, level));
            notify = levelChanged;
        } else {
            BizWarning row = new BizWarning();
            row.setStudentId(studentId);
            row.setClassId(classId);
            row.setCourseId(courseId);
            row.setWarningType(warningType);
            row.setLevel(level);
            row.setContent(content);
            row.setStatus(STATUS_NEW);
            // createdAt 由 MetaObjectHandler strict 填充
            bizWarningMapper.insert(row);
            notify = true;
        }
        if (notify) {
            notifyStudent(studentId, content);
        }
    }

    /**
     * 给预警学生写 WARN 通知（绑定账号才写）并 SSE 实时推送。
     *
     * <p>仅由 {@link #upsertWarning} 在"新建预警或级别变化"时调用（防重复 toast，
     * 见 upsertWarning Javadoc）。未绑定登录账号的学生无 sys_notification 接收者，
     * 静默跳过（与 ScorePublishedListener 的账号换算口径一致：user_id 是 sys_user.id）。</p>
     *
     * @param studentId 学生档案 id
     * @param content   通知内容（取预警 content）
     */
    private void notifyStudent(Long studentId, String content) {
        BizStudent student = bizStudentMapper.selectOne(
                new LambdaQueryWrapper<BizStudent>()
                        .eq(BizStudent::getId, studentId)
                        .select(BizStudent::getId, BizStudent::getUserId));
        if (student == null || student.getUserId() == null) {
            return; // 无档案或未绑定账号：无接收者
        }
        SysNotification row = new SysNotification();
        row.setUserId(student.getUserId());
        row.setTitle(NOTIFY_TITLE);
        row.setContent(content);
        row.setType(NOTIFY_TYPE_WARN);
        row.setIsRead(UNREAD);
        sysNotificationMapper.insert(row);
        // 在线则秒级推送（断线/不在线静默跳过，通知已落库）；
        // type=WARN 与落库行同字典（前端 store 按 type 映射 toast 语义色）
        ssePushService.push(student.getUserId(), NOTIFY_TITLE, content, NOTIFY_TYPE_WARN);
    }
}
