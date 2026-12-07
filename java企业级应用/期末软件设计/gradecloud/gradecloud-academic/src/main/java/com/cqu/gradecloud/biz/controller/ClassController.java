package com.cqu.gradecloud.biz.controller;

import com.cqu.gradecloud.biz.dto.ClassPageQuery;
import com.cqu.gradecloud.biz.dto.ClassSaveDTO;
import com.cqu.gradecloud.biz.service.ClassService;
import com.cqu.gradecloud.biz.vo.ClassVO;
import com.cqu.gradecloud.common.PageResult;
import com.cqu.gradecloud.common.Result;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RestController;

/**
 * 教学班管理接口（/api/classes，M4，权限码 class:*）。
 *
 * <p>URL 级由 PermissionInterceptor RULES（/api/classes 与 /api/classes/{id} 的
 * GET/POST/PUT/DELETE → class:list/create/update/delete）拦截；写操作 Service
 * 方法以同码注解双登记（坑 30）。</p>
 *
 * <p>列表 VO 带 courseName/teacherName/已选人数（Service 批量组装，禁止前端
 * 循环请求）；列表数据权限：TEACHER 仅本人任教班。单查 GET /{id} 在 RULES 中
 * 无 GET 规则（登录即可），数据权限（TEACHER 仅本人任教班、STUDENT 仅已选班级，
 * 越权 403）在 Service.get 内强制——详见 ClassService.get Javadoc。</p>
 *
 * @author 20240395严浩睿
 */
@Tag(name = "biz", description = "业务名册：教学班管理")
@RestController
@RequestMapping("/api/classes")
public class ClassController {

    /** 教学班管理 Service */
    private final ClassService classService;

    /**
     * 构造注入。
     *
     * @param classService 教学班管理 Service
     */
    public ClassController(ClassService classService) {
        this.classService = classService;
    }

    /**
     * 分页查询教学班列表（keyword 编号/名称模糊、term/status 精确；
     * TEACHER 仅本人任教班）。
     *
     * @param query 查询参数
     * @return 教学班分页（VO 带课程名/教师名/已选人数）
     */
    @Operation(summary = "教学班分页查询（学期/课程/教师过滤）")
    @GetMapping
    public Result<PageResult<ClassVO>> page(ClassPageQuery query) {
        return Result.ok(classService.page(query));
    }

    /**
     * 单查教学班详情（数据权限：TEACHER 仅本人任教班、STUDENT 仅已选班级，越权 403）。
     *
     * @param id 教学班 id
     * @return 教学班详情 VO
     */
    @Operation(summary = "教学班详情")
    @GetMapping("/{id}")
    public Result<ClassVO> get(@PathVariable Long id) {
        return Result.ok(classService.get(id));
    }

    /**
     * 新增教学班（classNo 唯一；courseId/teacherId 必须存在）。
     *
     * @param dto 新增请求体
     * @return 新教学班 VO
     */
    @Operation(summary = "新增教学班（classNo 唯一 409）")
    @PostMapping
    public Result<ClassVO> create(@Valid @RequestBody ClassSaveDTO dto) {
        return Result.ok(classService.create(dto));
    }

    /**
     * 修改教学班（classNo 唯一性排除自身）。
     *
     * @param id  教学班 id
     * @param dto 修改请求体
     * @return 修改后的教学班 VO
     */
    @Operation(summary = "修改教学班")
    @PutMapping("/{id}")
    public Result<ClassVO> update(@PathVariable Long id, @Valid @RequestBody ClassSaveDTO dto) {
        return Result.ok(classService.update(id, dto));
    }

    /**
     * 删除教学班（有成绩/选课引用禁删 → 409）。
     *
     * @param id 教学班 id
     * @return 恒成功
     */
    @Operation(summary = "删除教学班（有选课/成绩引用禁删 409）")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        classService.delete(id);
        return Result.ok();
    }
}
