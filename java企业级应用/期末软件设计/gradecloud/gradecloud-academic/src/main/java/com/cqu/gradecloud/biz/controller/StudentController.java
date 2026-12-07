package com.cqu.gradecloud.biz.controller;

import com.cqu.gradecloud.biz.dto.ResetPasswordDTO;
import com.cqu.gradecloud.biz.dto.StudentPageQuery;
import com.cqu.gradecloud.biz.dto.StudentSaveDTO;
import com.cqu.gradecloud.biz.dto.StudentUpdateDTO;
import com.cqu.gradecloud.biz.service.StudentService;
import com.cqu.gradecloud.biz.vo.StudentVO;
import com.cqu.gradecloud.common.PageResult;
import com.cqu.gradecloud.common.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 学生管理接口（/api/students，M4，权限码 student:*）。
 *
 * <p>URL 级由 PermissionInterceptor RULES（/api/students/** → student:list/create/
 * update/delete 按 HTTP 方法）拦截；写操作 Service 方法以同码
 * {@code @RequiresPermission} 双登记（坑 30）。注意 PUT /{id}/password
 * 形如 /api/students/{id}/{sub}，在 RULES 中<strong>无对应 URL 规则</strong>
 * （"登录即可"），权限控制由 Service 方法级
 * {@code @RequiresPermission("student:update")} 兜底——坑 30 双登记的注解侧
 * （评审整改 C6：注释与实现一致）。</p>
 *
 * @author 20240395严浩睿
 */
@Tag(name = "biz", description = "业务名册：学生/教师/课程/教学班/选课管理")
@RestController
@RequestMapping("/api/students")
public class StudentController {

    /** 学生管理 Service */
    private final StudentService studentService;

    /**
     * 构造注入。
     *
     * @param studentService 学生管理 Service
     */
    public StudentController(StudentService studentService) {
        this.studentService = studentService;
    }

    /**
     * 分页查询学生列表（keyword 学号/姓名模糊、行政班/状态精确过滤）。
     *
     * @param query 查询参数
     * @return 学生分页（VO 带绑定账号名）
     */
    @Operation(summary = "学生分页查询", description = "keyword 学号/姓名模糊 + 行政班/状态精确过滤")
    @GetMapping
    public Result<PageResult<StudentVO>> page(StudentPageQuery query) {
        return Result.ok(studentService.page(query));
    }

    /**
     * 新增学生（sno 唯一；可选同时绑定新 STUDENT 账号，事务内建号并回填 user_id）。
     *
     * @param dto 新增请求体
     * @return 新学生 VO
     */
    @Operation(summary = "新增学生", description = "sno 唯一（409）；可选同时绑定新 STUDENT 账号")
    @PostMapping
    public Result<StudentVO> create(@Valid @RequestBody StudentSaveDTO dto) {
        return Result.ok(studentService.create(dto));
    }

    /**
     * 修改学生档案（sno 唯一性排除自身）。
     *
     * @param id  学生 id
     * @param dto 修改请求体
     * @return 修改后的学生 VO
     */
    @Operation(summary = "修改学生档案", description = "sno 唯一性校验排除自身")
    @PutMapping("/{id}")
    public Result<StudentVO> update(@PathVariable Long id, @Valid @RequestBody StudentUpdateDTO dto) {
        return Result.ok(studentService.update(id, dto));
    }

    /**
     * 删除学生（有成绩/选课引用禁删 → 409；绑定账号一并删除）。
     *
     * @param id 学生 id
     * @return 恒成功
     */
    @Operation(summary = "删除学生", description = "有成绩/选课引用禁删（409）；绑定账号一并删除")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        studentService.delete(id);
        return Result.ok();
    }

    /**
     * 重置绑定账号密码（未绑定账号 400；PBKDF2 编码 + 解锁 + 吊销全部 refresh）。
     *
     * @param id  学生 id
     * @param dto 新密码
     * @return 恒成功
     */
    @Operation(summary = "重置学生绑定账号密码", description = "未绑定账号 400；改后解锁 + 吊销全部 refresh 强制下线")
    @PutMapping("/{id}/password")
    public Result<Void> resetPassword(@PathVariable Long id, @Valid @RequestBody ResetPasswordDTO dto) {
        studentService.resetPassword(id, dto);
        return Result.ok();
    }
}
