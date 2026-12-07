package com.cqu.gradecloud.biz.controller;

import com.cqu.gradecloud.biz.dto.SelectPageQuery;
import com.cqu.gradecloud.biz.service.SelectService;
import com.cqu.gradecloud.biz.vo.AvailableClassVO;
import com.cqu.gradecloud.biz.vo.SelectVO;
import com.cqu.gradecloud.common.PageResult;
import com.cqu.gradecloud.common.Result;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 选课接口（/api/selects，M4，权限码 select:list/:select/:drop）。
 *
 * <p>URL 级由 PermissionInterceptor RULES（GET /api/selects(/.*)? → select:list、
 * POST /api/selects → select:select、DELETE /api/selects/** → select:drop）拦截；
 * 子路径 /mine、/available 命中 GET 宽规则同 select:list（plan §5.1：GET 子路径
 * 同 select:list），服务内再强制 STUDENT 语义（TEACHER/ADMIN 403）。</p>
 *
 * <p>选课与成绩共用 biz_score 行：选课即建草稿行（四分项全 NULL、status=0），
 * M5 录分 / M6 导入 upsert 该行；退课仅限未发布成绩的班级。</p>
 *
 * @author 20240395严浩睿
 */
@Tag(name = "biz", description = "业务名册：选课管理")
@RestController
@RequestMapping("/api/selects")
public class SelectController {

    /** 选课 Service */
    private final SelectService selectService;

    /**
     * 构造注入。
     *
     * @param selectService 选课 Service
     */
    public SelectController(SelectService selectService) {
        this.selectService = selectService;
    }

    /**
     * 分页查询选课记录（数据权限：STUDENT 仅本人、TEACHER 仅本人任教班、
     * ADMIN 全部；VO 带学生姓名/课程名/班级名展示字段）。
     *
     * @param query 查询参数
     * @return 选课记录分页
     */
    @Operation(summary = "选课记录分页查询（ADMIN/TEACHER 视角）")
    @GetMapping
    public Result<PageResult<SelectVO>> page(SelectPageQuery query) {
        return Result.ok(selectService.page(query));
    }

    /**
     * 学生本人已选列表（仅 STUDENT 语义：非学生角色/未绑定档案 403；
     * 返回 SelectVO 全量 list，与前端 selects 学生视图"我的已选课程"消费对齐）。
     *
     * @return 本人已选列表
     */
    @Operation(summary = "我的选课列表（学生本人）")
    @GetMapping("/mine")
    public Result<List<SelectVO>> mine() {
        return Result.ok(selectService.listMine());
    }

    /**
     * 学生可选教学班卡片（仅 STUDENT 语义：非学生角色/未绑定档案 403；
     * status=1、本人未选、余量 = capacity - enrolledCount &gt; 0）。
     *
     * @return 可选教学班卡片列表
     */
    @Operation(summary = "可选教学班列表（剔除已选，含余量）")
    @GetMapping("/available")
    public Result<List<AvailableClassVO>> available() {
        return Result.ok(selectService.listAvailable());
    }

    /**
     * 学生选课（容量校验 → 班级已满 409；重复选课校验 → 409；班级须开课中）。
     *
     * <p>成功即建草稿成绩行（四分项全 NULL、status=0）。</p>
     *
     * @param classId 目标教学班 id
     * @return 恒成功
     */
    @Operation(summary = "学生选课（建草稿成绩行；容量校验 400）")
    @PostMapping("/{classId}")
    public Result<Void> select(@PathVariable Long classId) {
        selectService.select(classId);
        return Result.ok();
    }

    /**
     * 学生退课（仅未发布成绩的班级可退：本人该班成绩行 status=1 → 409；
     * 退课删除本人 biz_score 草稿行）。
     *
     * @param classId 目标教学班 id
     * @return 恒成功
     */
    @Operation(summary = "学生退课")
    @DeleteMapping("/{classId}")
    public Result<Void> drop(@PathVariable Long classId) {
        selectService.drop(classId);
        return Result.ok();
    }
}
