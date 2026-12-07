package com.cqu.gradecloud.biz.score.controller;

import com.cqu.gradecloud.biz.score.dto.PublishDTO;
import com.cqu.gradecloud.biz.score.dto.PublishResult;
import com.cqu.gradecloud.biz.score.dto.ScoreUpdateDTO;
import com.cqu.gradecloud.biz.score.dto.SimulateDTO;
import com.cqu.gradecloud.biz.score.service.ScoreService;
import com.cqu.gradecloud.biz.score.vo.ImportStartVO;
import com.cqu.gradecloud.biz.score.vo.ScoreEntryVO;
import com.cqu.gradecloud.common.Result;
import com.cqu.gradecloud.excel.ScoreTemplateExporter;
import com.cqu.gradecloud.security.RequiresPermission;
import com.cqu.gradecloud.task.ScoreImportSubmitService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

/**
 * 成绩中心接口（M5.2，权限码 score:*）。
 *
 * <p>三级鉴权"双登记"纪律（附录A 坑 30）：每个端点在
 * {@code PermissionInterceptor.RULES} 有 URL 级规则（如
 * ^/api/scores/[^/]+$ PUT → score:edit），同时本类方法以同码
 * {@code @RequiresPermission} 双登记（URL 规则特例 /api/scores/export →
 * score:list 与本类 export 方法注解一致——导出为只读操作复用查询码；
 * M6 新增 /api/scores/template 与 /api/scores/import 两端点同为
 * score:import 双登记）。</p>
 *
 * <p>数据权限：班级维度操作在 Service 内统一走
 * {@code DataScopeResolver.assertClassReadable}（TEACHER 仅任教班 / ADMIN 放行），
 * 越权 403。审计口径：三个写操作（录入/生成/发布）在 Service 内
 * publishSuccess 埋点；查询/导出/模板下载不审计；导入提交埋点在
 * {@code ScoreImportSubmitService}（score:import）。</p>
 *
 * @author 20240395严浩睿
 */
@Tag(name = "score", description = "成绩中心：录入/生成/发布/导出/导入")
@RestController
public class ScoreController {

    /** 成绩中心 Service */
    private final ScoreService scoreService;

    /** Excel 导出 Service（SXSSF 带样式，坑 12） */
    private final com.cqu.gradecloud.excel.ScoreExportService scoreExportService;

    /** Excel 导入模板导出 Service（XSSF，M6） */
    private final ScoreTemplateExporter scoreTemplateExporter;

    /** 导入提交编排 Service（建 QUEUED 任务 + 异步投递，M6） */
    private final ScoreImportSubmitService scoreImportSubmitService;

    /**
     * 构造注入。
     *
     * @param scoreService            成绩中心 Service
     * @param scoreExportService      导出 Service
     * @param scoreTemplateExporter   导入模板导出 Service（M6）
     * @param scoreImportSubmitService 导入提交编排 Service（M6）
     */
    public ScoreController(ScoreService scoreService,
                           com.cqu.gradecloud.excel.ScoreExportService scoreExportService,
                           ScoreTemplateExporter scoreTemplateExporter,
                           ScoreImportSubmitService scoreImportSubmitService) {
        this.scoreService = scoreService;
        this.scoreExportService = scoreExportService;
        this.scoreTemplateExporter = scoreTemplateExporter;
        this.scoreImportSubmitService = scoreImportSubmitService;
    }

    /**
     * 班级成绩表（含分项/总分/等级/状态；草稿行四项 null）。
     *
     * @param id 教学班 id
     * @return 成绩行列表（按学号升序）
     */
    @Operation(summary = "班级成绩表（含草稿行/总分/等级/状态）")
    @GetMapping("/api/classes/{id}/scores")
    @RequiresPermission("score:list")
    public Result<List<ScoreEntryVO>> classScores(@PathVariable Long id) {
        return Result.ok(scoreService.listEntries(id));
    }

    /**
     * 分项录入（部分更新，可空字段不改；自动按课程类型策略重算 total/grade；
     * 已发布成绩禁改 400）。
     *
     * @param scoreId 成绩行 id
     * @param dto     分项更新请求体
     * @return 更新后的成绩行 VO
     */
    @Operation(summary = "分项录入（字段级 CAS；已发布禁改 400）")
    @PutMapping("/api/scores/{scoreId}")
    @RequiresPermission("score:edit")
    public Result<ScoreEntryVO> update(@PathVariable Long scoreId,
                                       @Valid @RequestBody ScoreUpdateDTO dto) {
        return Result.ok(scoreService.update(scoreId, dto));
    }

    /**
     * 模拟生成全班分项（正态 mu=75 sigma=12 截断 40-98；仅草稿行，
     * 已发布行跳过；status 保持 0）。
     *
     * @param dto 目标班级请求体
     * @return 生成的草稿行数
     */
    @Operation(summary = "模拟生成全班分项（正态 mu=75；仅草稿行）")
    @PostMapping("/api/scores/generate")
    @RequiresPermission("score:generate")
    public Result<Integer> generate(@Valid @RequestBody SimulateDTO dto) {
        return Result.ok(scoreService.generate(dto.getClassId()));
    }

    /**
     * 成绩发布（校验四项齐全 → 全部重算 → status=1 + published_at →
     * 审计 + ScorePublishedEvent 触发学生通知）。
     *
     * <p>幂等（M5.2 评审整改）：全班已全部发布时 Service 返回
     * changed=false 的领域结果，本方法映射为
     * message="成绩已全部发布，无变更" 的成功响应（code=0），不重算、
     * 不发事件、不写通知。</p>
     *
     * <p><strong>分层映射（M5 架构评审整改：Result 不再泄漏进 Service 层）</strong>：
     * Service 只返回领域结果 {@link PublishResult}（publishedRows + changed），
     * "成绩发布成功，共发布 N 条" / "成绩已全部发布，无变更"的 message
     * 映射收口在本 Controller（表现层职责）——前端消费口径不变：
     * 原样展示后端 message，全发布班幂等短路仍显示"无变更"。</p>
     *
     * <p>并发口径（第 2 轮评审整改）：guard 读取为事务内
     * {@code SELECT ... FOR UPDATE} 行级锁读——并发双发布串行化，
     * 第二个请求看到 status=1 走同一短路；发布循环为字段级条件更新
     * （草稿行 SET status/published_at/total/grade，已发布行只重算
     * total/grade 且不碰 published_at，绝不整行回写四分项），
     * 不与并发分项录入互相覆盖。</p>
     *
     * @param dto 目标班级请求体
     * @return 发布的成绩行数；全发布班为"无变更"提示
     */
    @Operation(summary = "成绩发布（四项齐全校验；幂等短路）")
    @PostMapping("/api/scores/publish")
    @RequiresPermission("score:publish")
    public Result<Integer> publish(@Valid @RequestBody PublishDTO dto) {
        // 领域结果 → 统一响应包装（M5 架构评审整改：message 映射收口在表现层，
        // Service 不感知 Result）。全发布班幂等短路 changed=false → "无变更"；
        // 常规发布 changed=true → "共发布 N 条"，data 仍为发布行数（口径不变）
        PublishResult result = scoreService.publish(dto.getClassId());
        if (!result.changed()) {
            return Result.ok("成绩已全部发布，无变更", null);
        }
        return Result.ok("成绩发布成功，共发布 " + result.publishedRows() + " 条",
                result.publishedRows());
    }

    /**
     * 班级成绩 Excel 导出（SXSSF 带样式；权限复用 score:list——导出是只读操作，
     * 契约钉死口径；导出为查询动作，不审计）。
     *
     * @param classId  教学班 id（查询参数）
     * @param response Servlet 响应（二进制流直写，不走 Result 包装）
     * @throws IOException 响应写出失败
     */
    @Operation(summary = "班级成绩 Excel 导出（SXSSF 带样式）")
    @GetMapping("/api/scores/export")
    @RequiresPermission("score:list")
    public void export(@RequestParam("classId") Long classId,
                       HttpServletResponse response) throws IOException {
        scoreExportService.export(classId, response);
    }

    /**
     * 成绩导入模板下载（XSSF，两个 sheet：填写说明 + 成绩录入模板；M6）。
     *
     * <p>契约：{@code GET /api/scores/template}（权限码 score:import）返回
     * xlsx 二进制，教师据模板填数后走 {@link #importScores} 上传。
     * 模板与班级/数据无关（通用模板），无数据权限判定、不审计（下载动作）。</p>
     *
     * @param response Servlet 响应（二进制流直写，不走 Result 包装）
     * @throws IOException 响应写出失败
     */
    @Operation(summary = "成绩导入模板下载（xlsx 双 sheet）")
    @GetMapping("/api/scores/template")
    @RequiresPermission("score:import")
    public void template(HttpServletResponse response) throws IOException {
        scoreTemplateExporter.write(response);
    }

    /**
     * 成绩导入提交（multipart/form-data：file + classId；M6）。
     *
     * <p>契约：先落 QUEUED 任务行<strong>立即返回</strong>
     * {@code Result<ImportStartVO>}{taskNo, totalRows}，解析/落库在异步线程
     * （taskExecutor）；前端凭 taskNo 轮询 {@code GET /api/tasks/{taskNo}}
     * 看进度，完成后经通知中心收结论。</p>
     *
     * <p>数据权限：Service 内 {@code assertClassReadable}（TEACHER 仅本人
     * 任教班 / ADMIN 放行，越权 403）；提交审计埋点（score:import）在
     * Service 内完成。逐行 upsert/重算/取消/通知语义见
     * {@code ScoreImportAsyncRunner} 与 {@code task/TaskService}。</p>
     *
     * @param file    上传的 xlsx 文件（file 段）
     * @param classId 目标教学班 id（classId 段）
     * @return 任务编号与总行数
     */
    @Operation(summary = "成绩导入提交（建 QUEUED 任务，异步处理）")
    @PostMapping("/api/scores/import")
    @RequiresPermission("score:import")
    public Result<ImportStartVO> importScores(@RequestParam("file") MultipartFile file,
                                              @RequestParam("classId") Long classId) {
        return Result.ok(scoreImportSubmitService.submit(file, classId));
    }
}
