package com.cqu.gradeboot.rbac.controller;

import com.cqu.gradeboot.common.PageResult;
import com.cqu.gradeboot.common.Result;
import com.cqu.gradeboot.rbac.dto.TaskPageQuery;
import com.cqu.gradeboot.rbac.service.TaskService;
import com.cqu.gradeboot.rbac.vo.TaskVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 异步任务查询接口（/api/tasks，M3，权限码 rbac:task，仅查询无写路径）。
 *
 * <p>URL 级由 PermissionInterceptor RULES（/api/tasks/** GET → rbac:task）拦截。
 * 数据权限在 Service 内按 dataScope 判定：ADMIN（ALL）看全部任务；
 * TEACHER 等其余角色仅 operator_id=本人（plan §5.1：任务行归 rbac:task 但
 * 教师有本人任务可见性——教师查导入进度的场景）。
 * 任务行由 M6（Excel 导入）写入，M3 先保证接口可用。</p>
 *
 * @author 20240395严浩睿
 */
@RestController
@RequestMapping("/api/tasks")
public class TaskController {

    /** 任务查询 Service */
    private final TaskService taskService;

    /**
     * 构造注入。
     *
     * @param taskService 任务查询 Service
     */
    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    /**
     * 分页查询任务列表（ADMIN 全部；其余角色仅本人发起）。
     *
     * @param query 分页查询参数
     * @return 任务分页
     */
    @GetMapping
    public Result<PageResult<TaskVO>> page(TaskPageQuery query) {
        return Result.ok(taskService.page(query));
    }

    /**
     * 按任务编号查详情（本人或 ADMIN，越权 403，M6 导入进度轮询端点）。
     *
     * @param taskNo 任务编号
     * @return 任务详情
     */
    @GetMapping("/{taskNo}")
    public Result<TaskVO> detail(@PathVariable String taskNo) {
        return Result.ok(taskService.detail(taskNo));
    }
}
