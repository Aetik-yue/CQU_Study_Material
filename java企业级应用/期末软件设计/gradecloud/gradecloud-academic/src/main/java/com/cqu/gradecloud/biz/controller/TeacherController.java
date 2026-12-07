package com.cqu.gradecloud.biz.controller;

import com.cqu.gradecloud.biz.dto.ResetPasswordDTO;
import com.cqu.gradecloud.biz.dto.TeacherPageQuery;
import com.cqu.gradecloud.biz.dto.TeacherSaveDTO;
import com.cqu.gradecloud.biz.dto.TeacherUpdateDTO;
import com.cqu.gradecloud.biz.service.TeacherService;
import com.cqu.gradecloud.biz.vo.TeacherVO;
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
 * 教师管理接口（/api/teachers，M4，权限码 teacher:*，与学生管理同构）。
 *
 * <p>URL 级由 PermissionInterceptor RULES（/api/teachers/** → teacher:list/create/
 * update/delete）拦截；写操作 Service 方法以同码注解双登记（坑 30）；
 * PUT /{id}/password 形如 /api/teachers/{id}/{sub}，在 RULES 中无对应 URL 规则（登录即可），权限控制由 Service 方法级 @RequiresPermission("teacher:update") 兜底——坑 30 双登记的注解侧（评审整改 C6）。</p>
 *
 * @author 20240395严浩睿
 */
@Tag(name = "biz", description = "业务名册：教师管理")
@RestController
@RequestMapping("/api/teachers")
public class TeacherController {

    /** 教师管理 Service */
    private final TeacherService teacherService;

    /**
     * 构造注入。
     *
     * @param teacherService 教师管理 Service
     */
    public TeacherController(TeacherService teacherService) {
        this.teacherService = teacherService;
    }

    /**
     * 分页查询教师列表（keyword 工号/姓名模糊、学院精确）。
     *
     * @param query 查询参数
     * @return 教师分页（VO 带绑定账号名）
     */
    @Operation(summary = "教师分页查询（院系/职称过滤）")
    @GetMapping
    public Result<PageResult<TeacherVO>> page(TeacherPageQuery query) {
        return Result.ok(teacherService.page(query));
    }

    /**
     * 新增教师（tno 唯一；可选同时绑定新 TEACHER 账号）。
     *
     * @param dto 新增请求体
     * @return 新教师 VO
     */
    @Operation(summary = "新增教师（tno 唯一 409；可选绑定账号）")
    @PostMapping
    public Result<TeacherVO> create(@Valid @RequestBody TeacherSaveDTO dto) {
        return Result.ok(teacherService.create(dto));
    }

    /**
     * 修改教师档案（tno 唯一性排除自身）。
     *
     * @param id  教师 id
     * @param dto 修改请求体
     * @return 修改后的教师 VO
     */
    @Operation(summary = "修改教师档案")
    @PutMapping("/{id}")
    public Result<TeacherVO> update(@PathVariable Long id, @Valid @RequestBody TeacherUpdateDTO dto) {
        return Result.ok(teacherService.update(id, dto));
    }

    /**
     * 删除教师（被教学班引用禁删 → 409；绑定账号一并删除）。
     *
     * @param id 教师 id
     * @return 恒成功
     */
    @Operation(summary = "删除教师（有任教班禁删 409）")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        teacherService.delete(id);
        return Result.ok();
    }

    /**
     * 重置绑定账号密码（未绑定账号 400）。
     *
     * @param id  教师 id
     * @param dto 新密码
     * @return 恒成功
     */
    @Operation(summary = "重置教师绑定账号密码（改后吊销 refresh）")
    @PutMapping("/{id}/password")
    public Result<Void> resetPassword(@PathVariable Long id, @Valid @RequestBody ResetPasswordDTO dto) {
        teacherService.resetPassword(id, dto);
        return Result.ok();
    }
}
