package com.cqu.gradeboot.biz.score.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.cqu.gradeboot.biz.ScoreStatus;
import com.cqu.gradeboot.biz.entity.BizClass;
import com.cqu.gradeboot.biz.entity.BizCourse;
import com.cqu.gradeboot.biz.entity.BizScore;
import com.cqu.gradeboot.biz.mapper.BizClassMapper;
import com.cqu.gradeboot.biz.mapper.BizCourseMapper;
import com.cqu.gradeboot.biz.mapper.BizScoreMapper;
import com.cqu.gradeboot.biz.score.dto.PublishResult;
import com.cqu.gradeboot.biz.score.dto.ScoreUpdateDTO;
import com.cqu.gradeboot.biz.score.vo.ScoreEntryVO;
import com.cqu.gradeboot.common.BizException;
import com.cqu.gradeboot.common.ErrorCode;
import com.cqu.gradeboot.event.AuditPublisher;
import com.cqu.gradeboot.event.ScorePublishedEvent;
import com.cqu.gradeboot.security.LoginUser;
import com.cqu.gradeboot.security.UserContext;
import com.cqu.gradeboot.strategy.ScorePolicyFactory;
import com.cqu.gradeboot.strategy.SimulateStrategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 成绩中心核心 Service（M5.2：录入 / 模拟生成 / 发布 / 班级成绩表）。
 *
 * <p>数据权限（三类判定全部走 {@code DataScopeResolver}，禁止复制档案反查）：
 * 班级维度操作（查表/录入/生成/发布）统一 {@code assertClassReadable}——
 * ADMIN 放行、TEACHER 仅本人任教班（biz_class.teacher_id 反查）、
 * STUDENT 仅本人已选班（本模块 STUDENT 无 score:* 权限码，URL 级即被拦，
 * 断言保留为纵深防御）。越权统一 403，不区分"不存在"与"无权"。</p>
 *
 * <p>重算口径：total/grade 一律经 {@code ScorePolicyFactory.recalc}
 * （策略按 biz_course.course_type 选择；等级 A/B/C/D/F 收口在工厂）。</p>
 *
 * <p><strong>写入并发口径（M5.2 评审整改 + 第 2 轮收尾）</strong>：{@link #update} 由
 * "读-改-写整行覆盖"改为<strong>字段级条件更新（CAS）</strong>——UPDATE 语句
 * 自带 {@code status=0} 条件，每个 PUT 只 SET 自己请求里非空的分项字段，
 * 快速连改不同分项互不覆盖；{@link #publish} 的写循环同样是
 * <strong>字段级条件更新</strong>（绝不整行回写四分项），草稿行走
 * {@code eq(id).eq(status,0)} 过渡更新（SET published_at），已发布行单独走
 * {@code eq(id).eq(status,1)} 重算更新（不碰 published_at，见 publish Javadoc），
 * 且"全已发布"guard
 * 改为 {@code SELECT ... FOR UPDATE} 行级锁读——双发布并发时第二个请求
 * 阻塞至首个事务提交后当前读到 {@code status=1}，走幂等短路（串行化，
 * 杜绝重复通知）；publish 对<strong>全发布班幂等短路</strong>
 * （无草稿行则不重算、不发事件、不写通知）。</p>
 *
 * <p><strong>分层口径（M5 架构评审整改：Result 不泄漏进 Service 层）</strong>：
 * {@link #publish} 返回领域结果 {@code PublishResult}（publishedRows +
 * changed），不返回 {@code common.Result}——响应 message 映射
 * （"成绩发布成功，共发布 N 条" / "成绩已全部发布，无变更"）收口在
 * {@code ScoreController}，前端消费口径不变。</p>
 *
 * <p>审计：三个写操作（录入/生成/发布）以
 * {@code begin = AuditPublisher.nowNanos()} + {@code publishSuccess("score", ...)}
 * 埋点；查询/导出不审计。</p>
 *
 * <p>发布通知：publish 成功后发布独立事件 {@link ScorePublishedEvent}
 * （不得复用 AuditPublisher——审计可吞异常、通知失败必须 error 暴露，
 * 语义不同，见监听器 Javadoc）。studentIds 在发布线程快照进事件载荷，
 * 异步监听器无需回读 biz_score。监听器挂
 * {@code @TransactionalEventListener(AFTER_COMMIT)}：通知只在发布事务
 * <strong>提交后</strong>才写（回滚则丢弃），因此载荷快照同时规避
 * "事务未提交就读库"的竞态。</p>
 *
 * <p><strong>M6 扩展（Excel 导入写入口）</strong>：{@link #applyImportRow} 面向
 * taskExecutor 异步线程（UserContext 为空、不做逐行审计），按
 * {@code (studentId, classId)} 定位行后复用 {@link #writeDraftComponents}
 * 写内核——与 {@link #update} 同一 CAS/重算实现，杜绝两处复制漂移。</p>
 *
 * @author 20240395严浩睿
 */
@Service
public class ScoreService {

    /** 日志记录器（publish 行级 CAS 失败时的 warn 留痕） */
    private static final Logger log = LoggerFactory.getLogger(ScoreService.class);

    /** 成绩 Mapper（主体表 + 手写排名/统计 SQL） */
    private final BizScoreMapper bizScoreMapper;

    /** 教学班 Mapper（课程类型解析） */
    private final BizClassMapper bizClassMapper;

    /** 课程 Mapper（course_type 决定策略） */
    private final BizCourseMapper bizCourseMapper;

    /** 数据权限判定公共组件（assertClassReadable 收口） */
    private final com.cqu.gradeboot.biz.service.DataScopeResolver dataScopeResolver;

    /** 策略工厂（按课程类型选择权重策略 + 等级换算收口） */
    private final ScorePolicyFactory scorePolicyFactory;

    /** 模拟生成策略（正态 mu=75 sigma=12 截断 40-98） */
    private final SimulateStrategy simulateStrategy;

    /** 审计事件发布器（写操作埋点） */
    private final AuditPublisher auditPublisher;

    /** Spring 事件发布器（ScorePublishedEvent，独立于审计事件） */
    private final ApplicationEventPublisher eventPublisher;

    /**
     * 构造注入全部依赖。
     *
     * @param bizScoreMapper     成绩 Mapper
     * @param bizClassMapper     教学班 Mapper
     * @param bizCourseMapper    课程 Mapper
     * @param dataScopeResolver  数据权限判定组件
     * @param scorePolicyFactory 策略工厂
     * @param simulateStrategy   模拟生成策略
     * @param auditPublisher     审计发布器
     * @param eventPublisher     Spring 事件发布器
     */
    public ScoreService(BizScoreMapper bizScoreMapper,
                        BizClassMapper bizClassMapper,
                        BizCourseMapper bizCourseMapper,
                        com.cqu.gradeboot.biz.service.DataScopeResolver dataScopeResolver,
                        ScorePolicyFactory scorePolicyFactory,
                        SimulateStrategy simulateStrategy,
                        AuditPublisher auditPublisher,
                        ApplicationEventPublisher eventPublisher) {
        this.bizScoreMapper = bizScoreMapper;
        this.bizClassMapper = bizClassMapper;
        this.bizCourseMapper = bizCourseMapper;
        this.dataScopeResolver = dataScopeResolver;
        this.scorePolicyFactory = scorePolicyFactory;
        this.simulateStrategy = simulateStrategy;
        this.auditPublisher = auditPublisher;
        this.eventPublisher = eventPublisher;
    }

    /**
     * 班级成绩表（GET /api/classes/{id}/scores）。
     *
     * <p>join biz_student 一次取回（含草稿行/未录行——选课即建 biz_score 行，
     * "无成绩行的选课学生"即四项全 NULL 的草稿行，天然覆盖）。</p>
     *
     * @param classId 教学班 id
     * @return 成绩行列表（按学号升序）
     * @throws BizException 越权 403（TEACHER 非任教班）
     */
    public List<ScoreEntryVO> listEntries(Long classId) {
        LoginUser user = UserContext.getRequired();
        // 班级维度读权限：ADMIN 放行 / TEACHER 仅任教班（不区分不存在与无权）
        dataScopeResolver.assertClassReadable(user, classId);
        return bizScoreMapper.selectClassScoreEntries(classId);
    }

    /**
     * 分项录入（PUT /api/scores/{scoreId}，部分更新）。
     *
     * <p>校验链：成绩行存在（404）→ 行所属班必须是本人任教班或 ADMIN
     * （{@code assertClassReadable}）→ status=1 已发布禁改（400
     * "已发布成绩不可修改"）→ 按可空字段部分更新 → 按课程类型策略重算
     * total/grade → 落库 + 审计。</p>
     *
     * <p><strong>并发口径（M5.2 评审整改：字段级条件更新替代读-改-写整行覆盖）</strong>：
     * 旧实现先 {@code selectById} 整行读入内存、改完 {@code updateById} 整行回写，
     * 存在两个缺陷：</p>
     * <ul>
     *   <li><strong>并发丢更新</strong>：两个 PUT 同时改同一行的不同分项时，
     *       后提交者用旧快照覆盖前者的分项；</li>
     *   <li><strong>禁改 TOCTOU</strong>："读时是草稿、写完已被发布"的窗口里
     *       禁改校验形同虚设。</li>
     * </ul>
     * 现在改为：
     * <ul>
     *   <li>UPDATE 语句自带 {@code status=0} 条件（CAS），且<strong>只 SET 请求里
     *       非空的分项字段</strong>（绝不整行回写）——每个 PUT 只动自己字段，
     *       快速连改互不覆盖；</li>
     *   <li>影响行数 {@code rows == 0} = 行不存在或已被发布，重新
     *       {@code selectById} 区分：null → 404；status=1 → 400
     *       "已发布成绩不可修改"（禁改判定落到数据库行上，消除 TOCTOU）；</li>
     *   <li>重算前用 {@code SELECT ... FOR UPDATE} 回读最新行（当前读而非
     *       REPEATABLE READ 快照读），保证 total/grade 是基于他人已提交分项的
     *       最新组合；total/grade 再用同条件 UPDATE 落库。</li>
     * </ul>
     *
     * @param scoreId 成绩行 id
     * @param dto     分项更新（null 字段 = 不改）
     * @return 更新后的成绩行 VO（回显）
     * @throws BizException 404 行不存在 / 403 越权 / 400 已发布或分项越界
     */
    @Transactional
    public ScoreEntryVO update(Long scoreId, ScoreUpdateDTO dto) {
        long begin = AuditPublisher.nowNanos();
        LoginUser user = UserContext.getRequired();
        BizScore score = bizScoreMapper.selectById(scoreId);
        if (score == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "成绩行不存在：id=" + scoreId);
        }
        // 行所属班必须是本人任教班（TEACHER）或 ADMIN（STUDENT 无 score:edit 码不可达）
        dataScopeResolver.assertClassReadable(user, score.getClassId());

        // 字段级条件更新 + 重算（写内核抽为私有方法，M6 导入行复用同一实现，
        // 保证"PUT 录入"与"Excel 导入"的 CAS/重算口径永不漂移）
        writeDraftComponents(scoreId,
                dto.getOrdinary(), dto.getMidTerm(), dto.getExperiment(), dto.getFinalExam(),
                "成绩行不存在：id=" + scoreId, "已发布成绩不可修改");
        auditPublisher.publishSuccess("score", "score.edit",
                "scoreId=" + scoreId + ",classId=" + score.getClassId(), begin);
        return bizScoreMapper.selectScoreEntryById(scoreId);
    }

    /**
     * 导入行落库（M6 Excel 导入专用写入口，异步线程经代理调用）。
     *
     * <p>按 {@code (studentId, classId)} 定位 biz_score 行（uk_sc 唯一键语义），
     * 复用 {@link #writeDraftComponents} 完成<strong>字段级条件更新 + 重算</strong>
     * ——与 {@link #update}（PUT 录入）同一写内核，禁止复制重算逻辑：</p>
     * <ul>
     *   <li>行不存在（学生存在但未选本班）→ 400"该学生未选本班课程"；</li>
     *   <li>行已发布（status=1）→ CAS 影响 0 行 → 400"已发布不可导入"；</li>
     *   <li>草稿行 → 只 SET 非空分项 → FOR UPDATE 当前读回读 →
     *       {@code ScorePolicyFactory.recalc} 重算 total/grade（单一入口）。</li>
     * </ul>
     *
     * <p><strong>为什么不走 {@link #update}</strong>：update 依赖
     * {@code UserContext.getRequired()} + {@code assertClassReadable} +
     * 审计埋点，均绑定<strong>请求线程</strong>；导入行处理在 taskExecutor
     * 异步线程（UserContext 为空），且逐行审计会制造审计噪音——故本方法只保留
     * "写内核"，身份/权限/审计由提交端（请求线程）与任务级审计承担。</p>
     *
     * <p>本方法自带短事务（{@code @Transactional}）：单行独立提交，单行异常
     * 只回滚该行（失败隔离），已成功行不因尾部异常丢失。</p>
     *
     * @param studentId   学生档案 id（biz_student.id，学号已由调用方解析）
     * @param classId     教学班 id
     * @param ordinary    平时成绩（null = 不修改）
     * @param midTerm     期中成绩（null = 不修改）
     * @param experiment  实验成绩（null = 不修改）
     * @param finalExam   期末成绩（null = 不修改）
     * @throws BizException 400 学生未选本班课程 / 已发布不可导入
     */
    @Transactional
    public void applyImportRow(Long studentId, Long classId,
                               java.math.BigDecimal ordinary, java.math.BigDecimal midTerm,
                               java.math.BigDecimal experiment, java.math.BigDecimal finalExam) {
        BizScore row = bizScoreMapper.selectOne(new LambdaQueryWrapper<BizScore>()
                .eq(BizScore::getStudentId, studentId)
                .eq(BizScore::getClassId, classId));
        if (row == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "该学生未选本班课程");
        }
        writeDraftComponents(row.getId(), ordinary, midTerm, experiment, finalExam,
                "成绩行不存在：studentId=" + studentId + ",classId=" + classId,
                "已发布不可导入");
    }

    /**
     * 草稿行分项<strong>字段级条件更新 + 重算</strong>写内核（PUT 录入与 M6
     * 导入行共用，M6 评审整改：消除两处复制的 CAS/重算逻辑）。
     *
     * <p>口径（与 M5.2 评审整改后的 update 完全一致）：</p>
     * <ul>
     *   <li>UPDATE 自带 {@code status=0} 条件（CAS，禁改已发布行），且<strong>只
     *       SET 非 null 的分项字段</strong>（绝不整行回写）；</li>
     *   <li>影响行数 0 = 行不存在或已被发布，重新 {@code selectById} 区分
     *       （消除 TOCTOU：禁改判定落到数据库行上）；</li>
     *   <li>重算前 {@code SELECT ... FOR UPDATE} 当前读回读最新行，保证
     *       total/grade 基于最新分项组合；重算结果同样走 {@code status=0}
     *       条件更新落库（期间被发布则不覆盖已发布口径）。</li>
     * </ul>
     *
     * @param scoreId         成绩行 id
     * @param ordinary        平时（null = 不改）
     * @param midTerm         期中（null = 不改）
     * @param experiment      实验（null = 不改）
     * @param finalExam       期末（null = 不改）
     * @param notFoundMessage 行不存在时的消息（PUT/导入两种业务语境）
     * @param publishedMessage 已发布时的消息（PUT/导入两种业务语境）
     * @throws BizException 404 行不存在 / 400 已发布
     */
    private void writeDraftComponents(Long scoreId,
                                      java.math.BigDecimal ordinary, java.math.BigDecimal midTerm,
                                      java.math.BigDecimal experiment, java.math.BigDecimal finalExam,
                                      String notFoundMessage, String publishedMessage) {
        // 字段级条件更新：WHERE id=? AND status=0（CAS，禁改已发布行），
        // 只 set 非 null 的分项——未传字段不进 SQL，天然"每次只动自己字段"
        // （LambdaUpdateWrapper：列名走 lambda 解析，与全工程的 LambdaQueryWrapper 同风格）
        LambdaUpdateWrapper<BizScore> fields = new LambdaUpdateWrapper<>();
        fields.eq(BizScore::getId, scoreId)
                .eq(BizScore::getStatus, ScoreStatus.DRAFT.getCode());
        if (ordinary != null) {
            fields.set(BizScore::getOrdinary, ordinary);
        }
        if (midTerm != null) {
            fields.set(BizScore::getMidTerm, midTerm);
        }
        if (experiment != null) {
            fields.set(BizScore::getExperiment, experiment);
        }
        if (finalExam != null) {
            fields.set(BizScore::getFinalExam, finalExam);
        }
        // wrapper 更新不经实体（entity 传 null），MP 的自动填充对 Map 参数对象
        // 不生效，显式刷新 updated_at 保持更新时间语义不退化
        fields.set(BizScore::getUpdatedAt, LocalDateTime.now());
        int changed = bizScoreMapper.update(null, fields);
        if (changed == 0) {
            // CAS 失败：行不存在或已被发布——重新读一次区分
            BizScore current = bizScoreMapper.selectById(scoreId);
            if (current == null) {
                throw new BizException(ErrorCode.NOT_FOUND, notFoundMessage);
            }
            throw new BizException(ErrorCode.BAD_REQUEST, publishedMessage);
        }

        // 回读最新行（FOR UPDATE 当前读）：本事务已持有该行锁，这里既看到自己刚
        // 写的内容，也强制读到其他事务已提交的分项，避免快照读旧值算错总分
        List<BizScore> locked = bizScoreMapper.selectList(new LambdaQueryWrapper<BizScore>()
                .eq(BizScore::getId, scoreId)
                .last("FOR UPDATE"));
        if (locked.isEmpty()) {
            throw new BizException(ErrorCode.NOT_FOUND, notFoundMessage);
        }
        BizScore fresh = locked.get(0);
        // 按课程类型策略重算 total + grade（收口在工厂，禁止散落）
        scorePolicyFactory.recalc(fresh, resolveCourseType(fresh.getClassId()));
        // 重算结果同样走条件更新（status=0 才写）：期间被发布则不覆盖已发布口径
        LambdaUpdateWrapper<BizScore> recalc = new LambdaUpdateWrapper<>();
        recalc.eq(BizScore::getId, scoreId)
                .eq(BizScore::getStatus, ScoreStatus.DRAFT.getCode())
                .set(BizScore::getTotal, fresh.getTotal())
                .set(BizScore::getGrade, fresh.getGrade())
                .set(BizScore::getUpdatedAt, LocalDateTime.now());
        bizScoreMapper.update(null, recalc);
    }

    /**
     * 模拟生成全班分项（POST /api/scores/generate）。
     *
     * <p>对目标班全部<strong>草稿行</strong>（status=0）按 {@code SimulateStrategy}
     * 正态生成分项并重算 total/grade；<strong>已发布行自动跳过</strong>（幂等，
     * 重复调用不覆盖已发布成绩）。草稿行保持 status=0（生成 != 发布）。</p>
     *
     * @param classId 教学班 id（本人任教班或 ADMIN）
     * @return 生成的草稿行数（全发布班为 0）
     * @throws BizException 403 越权 / 400 班级不存在（口径：403）
     */
    @Transactional
    public int generate(Long classId) {
        long begin = AuditPublisher.nowNanos();
        LoginUser user = UserContext.getRequired();
        dataScopeResolver.assertClassReadable(user, classId);
        String courseType = resolveCourseType(classId);
        List<BizScore> drafts = bizScoreMapper.selectList(new LambdaQueryWrapper<BizScore>()
                .eq(BizScore::getClassId, classId)
                .eq(BizScore::getStatus, ScoreStatus.DRAFT.getCode()));
        for (BizScore score : drafts) {
            // 四分项正态生成（mu=75 sigma=12 截断 40-98），重算后仍保持草稿
            score.setOrdinary(simulateStrategy.nextScore());
            score.setMidTerm(simulateStrategy.nextScore());
            score.setExperiment(simulateStrategy.nextScore());
            score.setFinalExam(simulateStrategy.nextScore());
            scorePolicyFactory.recalc(score, courseType);
            bizScoreMapper.updateById(score);
        }
        auditPublisher.publishSuccess("score", "score.generate",
                "classId=" + classId + ",rows=" + drafts.size(), begin);
        return drafts.size();
    }

    /**
     * 成绩发布（POST /api/scores/publish）。
     *
     * <p>流程（契约钉死）：取全班全部成绩行 → <strong>幂等 guard</strong>：
     * 全班已全部 status=1（count(status=1) == 选课行数）→ 直接返回
     * {@link PublishResult#noChange()} 短路（不重算、不发事件、
     * 不写通知、不审计——重复点发布零副作用）；班里还有草稿/未发布行才走
     * 完整流程：校验四项齐全（缺项人数 &gt; 0 → 400
     * "还有 N 名学生成绩未录完"）→ 全部按课程类型策略重算 → status=1 +
     * published_at → 审计 → 发布 {@link ScorePublishedEvent}
     * （监听器逐生写 sys_notification + M7 SSE 推送，见监听器 Javadoc）。</p>
     *
     * <p><strong>返回值口径（M5 架构评审整改：Result 不再泄漏进 Service 层）</strong>：
     * 本方法只返回领域结果 {@link PublishResult}（publishedRows + changed），
     * 不感知 {@code common.Result}——"成绩发布成功，共发布 N 条" /
     * "成绩已全部发布，无变更"的 message 映射收口在
     * {@code ScoreController.publish}（表现层职责），前端消费口径不变。</p>
     *
     * <p><strong>幂等口径（M5.2 评审整改）</strong>：旧实现"已发布班重复调用 =
     * 全量重算重发布"——事件重发、通知重写（学生端红点反复 +1），成绩值虽不变，
     * 但语义上是对学生的二次承诺。现在<strong>全发布班短路</strong>；
     * <strong>部分发布后补录再发布依然合法</strong>：只要班里还存在 status=0
     * 的草稿行，就继续走完整流程把剩余行发出去（已发布行顺带重算，幂等无害），
     * 不存在"补录一行后整班发不出去"的死角。</p>
     *
     * <p><strong>双发布串行化（第 2 轮评审整改：并发双发布重复通知）</strong>：
     * guard 的行读取从普通快照读改为<strong>事务内 {@code SELECT ... FOR UPDATE}
     * 行级锁读</strong>——两个并发 publish 请求中，第一个持锁推进到提交，
     * 第二个阻塞在锁上；待首个事务提交后，第二个以当前读拿到最新数据，
     * 看到 {@code status=1} 即走幂等短路，<strong>不会二次重算/二次发事件/
     * 二次写通知</strong>。</p>
     *
     * <p><strong>字段级发布更新（第 2 轮评审整改：publish 循环 updateById
     * 整行回写丢更新）</strong>：旧实现在发布循环里 {@code updateById} 整行
     * 回写——若循环期间有并发 {@link #update}（PUT）提交了新分项，publish
     * 用旧快照整行覆盖，该分项静默丢失。现在每行改为字段级条件更新，
     * <strong>绝不整行回写四分项</strong>（缺项校验已保证四项非 null，
     * 分项在发布前已由 update/generate 各自维护，publish 不动它们）。</p>
     *
     * <p><strong>published_at 只认首次发布（M5 架构评审整改 low 项）</strong>：
     * 部分补录后再次发布时，循环里会同时遇到草稿行与已发布行——
     * <ul>
     *   <li><strong>草稿行（status=0 → 1 过渡行）</strong>：走
     *       {@code eq(id).eq(status, 0)} 的条件更新，SET
     *       status=1 + published_at=now + total/grade + updated_at——
     *       wrapper 自带 status=0 条件，天然只动草稿行，published_at
     *       记录本次真实发布时刻；</li>
     *   <li><strong>已发布行（status=1）</strong>：只重算口径，单独走
     *       {@code eq(id).eq(status, 1)} 的条件更新，只 SET
     *       total/grade + updated_at，<strong>不碰 published_at</strong>——
     *       旧实现用同一个 eq(status,0) wrapper 打所有行，虽因 CAS
     *       影响 0 行而"歪打正着"没刷新 published_at，但已发布行的
     *       重算也一并被跳过；现在两条路径显式分开，已发布行的
     *       published_at 保持首次发布时间不被补录发布刷新。</li>
     * </ul></p>
     *
     * @param classId 教学班 id（本人任教班或 ADMIN）
     * @return 领域结果：changed=true 时 publishedRows 为实际发布行数；
     *         changed=false 表示全班早已全部发布的幂等短路（无变更）
     * @throws BizException 403 越权 / 400 班级无成绩行或分项未录完
     */
    @Transactional
    public PublishResult publish(Long classId) {
        LoginUser user = UserContext.getRequired();
        dataScopeResolver.assertClassReadable(user, classId);
        // 行级锁读（FOR UPDATE 当前读）：双发布并发时第二个请求阻塞到第一个
        // 事务提交，随后当前读看到 status=1 → 走下方幂等短路（串行化），
        // 杜绝"两个请求都判定有草稿行 → 各发一次 ScorePublishedEvent/通知"
        List<BizScore> rows = bizScoreMapper.selectList(new LambdaQueryWrapper<BizScore>()
                .eq(BizScore::getClassId, classId)
                .last("FOR UPDATE"));
        if (rows.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "该班级暂无成绩行（无学生选课）");
        }
        // 幂等 guard：全班已全部发布（count(status=1) == 选课行数）→ 短路。
        // 不重算（省一次全表写）、不发事件、不写通知（学生端不重复收到
        // "成绩发布"）、不审计（无任何状态变更，审计只记写操作）
        long published = rows.stream()
                .filter(row -> row.getStatus() != null
                        && row.getStatus() == ScoreStatus.PUBLISHED.getCode())
                .count();
        if (published == rows.size()) {
            return PublishResult.noChange();
        }
        long begin = AuditPublisher.nowNanos();
        long missing = rows.stream()
                .filter(row -> row.getOrdinary() == null || row.getMidTerm() == null
                        || row.getExperiment() == null || row.getFinalExam() == null)
                .count();
        if (missing > 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "还有 " + missing + " 名学生成绩未录完");
        }
        String courseType = resolveCourseType(classId);
        LocalDateTime now = LocalDateTime.now();
        int publishedRows = 0;
        for (BizScore score : rows) {
            // 全部重算（发布以策略计算结果为准，防草稿期间分项与总分不一致）
            scorePolicyFactory.recalc(score, courseType);
            if (score.getStatus() != null
                    && score.getStatus() == ScoreStatus.PUBLISHED.getCode()) {
                // 已发布行（M5 架构评审整改 low 项：部分补录再发布场景）：
                // 只重算 total/grade + 刷新 updated_at，published_at 保持首次
                // 发布时间不被刷新——单独走 eq(id).eq(status, 1) 的条件更新，
                // 与草稿行的 0→1 过渡更新显式分两条路径，互不混淆
                LambdaUpdateWrapper<BizScore> republish = new LambdaUpdateWrapper<>();
                republish.eq(BizScore::getId, score.getId())
                        .eq(BizScore::getStatus, ScoreStatus.PUBLISHED.getCode())
                        .set(BizScore::getTotal, score.getTotal())
                        .set(BizScore::getGrade, score.getGrade())
                        // wrapper 更新不经实体（entity 传 null），MP 自动填充不生效，
                        // 显式刷新 updated_at 保持更新时间语义不退化
                        .set(BizScore::getUpdatedAt, LocalDateTime.now());
                bizScoreMapper.update(null, republish);
                // 已发布行不计入 publishedRows（本次没有发生 0→1 过渡）
                continue;
            }
            // 草稿行 0→1：字段级条件更新（CAS）：WHERE id=? AND status=0，
            // 只 SET status/published_at/total/grade——绝不整行回写四分项
            // （缺项校验已保证非 null；分项发布前已由 update/generate 各自
            // 维护，publish 不动它们，防并发 PUT 的分项被旧快照覆盖丢失）；
            // wrapper 自带 status=0 条件，天然只动草稿行——published_at 只在
            // 这里写入，即"只认首次发布时刻"
            LambdaUpdateWrapper<BizScore> fields = new LambdaUpdateWrapper<>();
            fields.eq(BizScore::getId, score.getId())
                    .eq(BizScore::getStatus, ScoreStatus.DRAFT.getCode())
                    .set(BizScore::getStatus, ScoreStatus.PUBLISHED.getCode())
                    .set(BizScore::getPublishedAt, now)
                    .set(BizScore::getTotal, score.getTotal())
                    .set(BizScore::getGrade, score.getGrade())
                    // wrapper 更新不经实体（entity 传 null），MP 自动填充不生效，
                    // 显式刷新 updated_at 保持更新时间语义不退化
                    .set(BizScore::getUpdatedAt, LocalDateTime.now());
            int changed = bizScoreMapper.update(null, fields);
            if (changed == 0) {
                // CAS 失败：该行已被并发 update 改过或已发布 → 重查区分处理
                BizScore current = bizScoreMapper.selectById(score.getId());
                if (current != null && current.getStatus() != null
                        && current.getStatus() == ScoreStatus.PUBLISHED.getCode()) {
                    // 已发布：跳过（幂等无害，不重复计入发布行数）
                    continue;
                }
                // 其余异常态（不应出现：本事务已 FOR UPDATE 持锁）：留痕不中断
                log.warn("[score-publish] conditional update affected 0 rows but row is "
                        + "not published: scoreId={}, classId={}", score.getId(), classId);
                continue;
            }
            publishedRows++;
        }
        // 审计 + 独立通知事件（不得复用 AuditPublisher，语义不同见事件类 Javadoc）
        auditPublisher.publishSuccess("score", "score.publish",
                "classId=" + classId + ",rows=" + publishedRows, begin);
        BizClass clazz = bizClassMapper.selectById(classId);
        BizCourse course = clazz == null ? null : bizCourseMapper.selectById(clazz.getCourseId());
        eventPublisher.publishEvent(new ScorePublishedEvent(
                classId,
                rows.stream().map(BizScore::getStudentId).collect(Collectors.toList()),
                course == null ? "" : course.getName(),
                clazz == null ? "" : clazz.getName(),
                user.getUsername()));
        // 领域结果（M5 架构评审整改）：message 映射收口在 Controller，Service 不返回 Result
        return PublishResult.published(publishedRows);
    }

    /**
     * 解析班级所属课程的 course_type（策略选择依据）。
     *
     * @param classId 教学班 id
     * @return 课程类型字符串（班级/课程缺失兜底 null → 工厂兜底默认策略）
     */
    private String resolveCourseType(Long classId) {
        BizClass clazz = bizClassMapper.selectById(classId);
        if (clazz == null) {
            return null;
        }
        BizCourse course = bizCourseMapper.selectById(clazz.getCourseId());
        return course == null ? null : course.getCourseType();
    }
}
