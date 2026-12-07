package com.cqu.gradecloud.biz.controller;

import com.cqu.gradecloud.biz.dto.CourseSaveDTO;
import com.cqu.gradecloud.biz.service.CourseService;
import com.cqu.gradecloud.biz.vo.CourseVO;
import com.cqu.gradecloud.common.PageQuery;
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
 * 课程管理接口（/api/courses，M4，权限码 course:*）。
 *
 * <p>URL 级由 PermissionInterceptor RULES（/api/courses/** → course:list/create/
 * update/delete）拦截；写操作 Service 方法以同码注解双登记（坑 30）。
 * course_type 取值 REQUIRED 必修 / ELECTIVE 选修 / EXPERIMENT 实验
 * （与 M5 成绩权重策略联动）。</p>
 *
 * @author 20240395严浩睿
 */
@Tag(name = "biz", description = "业务名册：课程管理")
@RestController
@RequestMapping("/api/courses")
public class CourseController {

    /** 课程管理 Service */
    private final CourseService courseService;

    /**
     * 构造注入。
     *
     * @param courseService 课程管理 Service
     */
    public CourseController(CourseService courseService) {
        this.courseService = courseService;
    }

    /**
     * 分页查询课程列表（keyword 课程编号/名称模糊）。
     *
     * @param query 分页参数
     * @return 课程分页
     */
    @Operation(summary = "课程分页查询（类型/学分过滤）")
    @GetMapping
    public Result<PageResult<CourseVO>> page(PageQuery query) {
        return Result.ok(courseService.page(query));
    }

    /**
     * 新增课程（cno 唯一；course_type 三值校验）。
     *
     * @param dto 新增请求体
     * @return 新课程 VO
     */
    @Operation(summary = "新增课程（cno 唯一 409）")
    @PostMapping
    public Result<CourseVO> create(@Valid @RequestBody CourseSaveDTO dto) {
        return Result.ok(courseService.create(dto));
    }

    /**
     * 修改课程（cno 唯一性排除自身）。
     *
     * @param id  课程 id
     * @param dto 修改请求体
     * @return 修改后的课程 VO
     */
    @Operation(summary = "修改课程")
    @PutMapping("/{id}")
    public Result<CourseVO> update(@PathVariable Long id, @Valid @RequestBody CourseSaveDTO dto) {
        return Result.ok(courseService.update(id, dto));
    }

    /**
     * 删除课程（被教学班引用禁删 → 409）。
     *
     * @param id 课程 id
     * @return 恒成功
     */
    @Operation(summary = "删除课程（被教学班引用禁删 409）")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        courseService.delete(id);
        return Result.ok();
    }
}
