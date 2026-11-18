package com.cqu.gradeboot.task;

import com.cqu.gradeboot.biz.score.vo.ImportStartVO;
import com.cqu.gradeboot.biz.service.DataScopeResolver;
import com.cqu.gradeboot.biz.mapper.BizClassMapper;
import com.cqu.gradeboot.common.BizException;
import com.cqu.gradeboot.common.ErrorCode;
import com.cqu.gradeboot.event.AuditPublisher;
import com.cqu.gradeboot.excel.ScoreExcelImporter;
import com.cqu.gradeboot.security.LoginUser;
import com.cqu.gradeboot.security.UserContext;
import com.cqu.gradeboot.task.dto.ImportPayload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/**
 * 成绩导入<strong>提交</strong>编排 Service（M6，请求线程内完成）。
 *
 * <p>契约（implement.md M6）：{@code POST /api/scores/import}
 * （multipart/form-data：file + classId，权限码 score:import）——
 * <strong>先落 QUEUED 立即返回</strong>（{@code Result<ImportStartVO>} 携带
 * taskNo/totalRows），解析与落库全部在异步线程
 * （{@link ScoreImportAsyncRunner}，@Async("taskExecutor")）。</p>
 *
 * <p>提交端职责链（全部绑定请求线程，UserContext 可用）：</p>
 * <ol>
 *   <li><strong>数据权限断言先行</strong>（{@code assertClassReadable}）——
 *       TEACHER 仅能导入本人任教班、ADMIN 放行；越权统一 403，不区分
 *       "不存在"与"无权"（与录分/发布/导出同口径）；</li>
 *   <li>班级存在性（404，仅 ADMIN 盲区兜底——与 ScoreExportService 同模式）；</li>
 *   <li>文件非空 + 字节物化（MultipartFile 临时文件请求结束即清理，必须
 *       读进内存才能跨线程传递）；</li>
 *   <li>quickCount 数数据行（文件级非法 → 400 快速失败，不建任务行）；</li>
 *   <li>建任务行（QUEUED，total=quickCount）→ 审计埋点
 *       （score:import，beginNanos 模式）→ 交由异步 runner。</li>
 * </ol>
 *
 * <p><strong>异步投递纪律</strong>（附录A 坑 6）：runner 的 @Async 方法必须经
 * 代理调用——本类经容器注入 {@link ScoreImportAsyncRunner} bean 后调用其
 * {@code run(...)}，不存在同类自调用；投递本身不抛
 * RejectedExecutionException（taskExecutor 队列满时 CallerRunsPolicy 反压，
 * 由提交线程同步执行，任务不丢）。</p>
 *
 * @author 20240395严浩睿
 */
@Service
public class ScoreImportSubmitService {

    /** 日志记录器 */
    private static final Logger log = LoggerFactory.getLogger(ScoreImportSubmitService.class);

    /** 数据权限判定组件（班级维度断言收口） */
    private final DataScopeResolver dataScopeResolver;

    /** 教学班 Mapper（班级存在性兜底） */
    private final BizClassMapper bizClassMapper;

    /** Excel 解析器（提交端 quickCount） */
    private final ScoreExcelImporter scoreExcelImporter;

    /** 写侧任务状态机（建 QUEUED 行） */
    private final TaskService taskService;

    /** 异步导入执行器（@Async 代理 bean） */
    private final ScoreImportAsyncRunner scoreImportAsyncRunner;

    /** 审计事件发布器（导入提交埋点） */
    private final AuditPublisher auditPublisher;

    /**
     * 构造注入全部依赖。
     *
     * @param dataScopeResolver      数据权限组件
     * @param bizClassMapper         教学班 Mapper
     * @param scoreExcelImporter     Excel 解析器
     * @param taskService            写侧任务状态机
     * @param scoreImportAsyncRunner 异步导入执行器
     * @param auditPublisher         审计发布器
     */
    public ScoreImportSubmitService(DataScopeResolver dataScopeResolver,
                                    BizClassMapper bizClassMapper,
                                    ScoreExcelImporter scoreExcelImporter,
                                    TaskService taskService,
                                    ScoreImportAsyncRunner scoreImportAsyncRunner,
                                    AuditPublisher auditPublisher) {
        this.dataScopeResolver = dataScopeResolver;
        this.bizClassMapper = bizClassMapper;
        this.scoreExcelImporter = scoreExcelImporter;
        this.taskService = taskService;
        this.scoreImportAsyncRunner = scoreImportAsyncRunner;
        this.auditPublisher = auditPublisher;
    }

    /**
     * 提交导入任务：权限/存在性校验 → 计数 → 建 QUEUED 任务 → 审计 → 异步投递。
     *
     * @param file    上传的 xlsx（multipart/form-data file 段）
     * @param classId 目标教学班 id（multipart/form-data classId 段）
     * @return 任务编号与总行数（前端据此跳转进度对话框/轮询）
     * @throws BizException 403 越权（非本人任教班）/ 404 班级不存在（ADMIN 盲区）
     *                      / 400 文件为空或无法解析
     */
    public ImportStartVO submit(MultipartFile file, Long classId) {
        long begin = AuditPublisher.nowNanos();
        LoginUser user = UserContext.getRequired();
        // 数据权限断言必须在存在性判定之前：越权统一 403（与录分/导出同口径）
        dataScopeResolver.assertClassReadable(user, classId);
        if (bizClassMapper.selectById(classId) == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "教学班不存在：id=" + classId);
        }
        if (file == null || file.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "上传文件不能为空");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BizException(ErrorCode.BAD_REQUEST, "文件读取失败，请重新选择");
        }
        // quickCount 只数行不落库：文件级非法在此快速失败（400，不建任务行）；
        // 空文件（0 数据行）仍建任务，由异步端落 FAILED（契约：空 sheet → FAILED）
        int totalRows;
        try {
            totalRows = scoreExcelImporter.quickCount(bytes);
        } catch (BizException e) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "文件无法解析：" + e.getMessage());
        }
        com.cqu.gradeboot.biz.entity.BizTask task = taskService.create(
                TaskService.TASK_TYPE_SCORE_IMPORT,
                user.getUserId(), totalRows);
        // 导入提交审计（score:import 码，与 URL 规则/注解双登记同一权限码）
        auditPublisher.publishSuccess("score", "score.import",
                "classId=" + classId + ",taskNo=" + task.getTaskNo() + ",total=" + totalRows, begin);
        // 异步投递（经代理 bean 调用，坑 6）；载荷一次性备齐身份快照与文件字节
        scoreImportAsyncRunner.run(new ImportPayload(
                task.getId(), task.getTaskNo(), user.getUserId(), user.getUsername(),
                classId, bytes, totalRows));
        log.info("[score-import] submitted: taskNo={} classId={} total={} operator={}",
                task.getTaskNo(), classId, totalRows, user.getUsername());
        ImportStartVO vo = new ImportStartVO();
        vo.setTaskNo(task.getTaskNo());
        vo.setTotalRows(totalRows);
        return vo;
    }
}
