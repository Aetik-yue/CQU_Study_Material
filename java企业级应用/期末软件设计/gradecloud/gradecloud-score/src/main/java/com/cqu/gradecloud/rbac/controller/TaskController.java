package com.cqu.gradecloud.rbac.controller;

import com.cqu.gradecloud.biz.TaskStatus;
import com.cqu.gradecloud.common.BizException;
import com.cqu.gradecloud.common.ErrorCode;
import com.cqu.gradecloud.common.PageResult;
import com.cqu.gradecloud.common.Result;
import com.cqu.gradecloud.api.support.RemoteAuditPublisher;
import com.cqu.gradecloud.rbac.dto.TaskPageQuery;
import com.cqu.gradecloud.rbac.service.TaskService;
import com.cqu.gradecloud.rbac.vo.TaskDetailVO;
import com.cqu.gradecloud.rbac.vo.TaskVO;
import com.cqu.gradecloud.security.RequiresPermission;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RestController;

/**
 * 异步任务接口（/api/tasks，M3 查询 + M6 取消，权限码 rbac:task）。
 *
 * <p><strong>读写分属两包（评审整改 B3 定界）</strong>：本 Controller 同时持有
 * 两个同名不同包的 TaskService——</p>
 * <ul>
 *   <li>{@code rbac.service.TaskService}（<strong>读侧</strong>）：列表/详情，
 *       数据权限（本人或 ADMIN）收口在此；</li>
 *   <li>{@code task.TaskService}（<strong>写侧</strong>，M6）：状态机
 *       cancel，biz_task 状态流转唯一写入口。</li>
 * </ul>
 * <p>两者按包名+类型注入（构造注入按类型解析，无歧义），共用
 * {@link TaskStatus} 枚举为状态字面量唯一事实源。</p>
 *
 * <p>URL 级由 PermissionInterceptor RULES 拦截：{@code /api/tasks/** GET →
 * rbac:task}（M3 已有，覆盖 /{taskNo} 详情）；M6 新增
 * {@code ^/api/tasks/[^/]+/cancel$ POST → rbac:task}（具体子路径规则排在
 * 宽规则之前，双登记纪律坑 30）。三个端点（page / detail / cancel）均以同码
 * {@code @RequiresPermission("rbac:task")} 注解级双登记——URL 规则是单一事实源，
 * 注解层是方法级兜底（防未来 URL 规则改码时漏覆盖），与 cancel 对称收尾。
 * 数据权限在 Service 内按 dataScope 判定：
 * ADMIN（ALL）看全部任务；TEACHER 等其余角色仅 operator_id=本人
 * （plan §5.1：任务行归 rbac:task 但教师有本人任务可见性——教师查导入进度
 * 的场景；detail/cancel 的 owner 判定在 {@code taskService.detail} 内，本类不复制）。</p>
 *
 * @author 20240395严浩睿
 */
@Tag(name = "task", description = "异步任务：列表/详情/取消")
@RestController
@RequestMapping("/api/tasks")
public class TaskController {

    /** 任务查询 Service（rbac 只读侧） */
    private final TaskService taskService;

    /** 任务写侧状态机（task 包，M6 取消入口） */
    private final com.cqu.gradecloud.task.TaskService taskWriteService;

    /** 审计事件发布器（取消埋点） */
    private final RemoteAuditPublisher auditPublisher;

    /**
     * 构造注入（两个 TaskService 按全限定类型区分读写两侧）。
     *
     * @param taskService       读侧任务 Service（列表/详情/数据权限）
     * @param taskWriteService  写侧任务状态机（cancel）
     * @param auditPublisher    审计发布器
     */
    public TaskController(TaskService taskService,
                          com.cqu.gradecloud.task.TaskService taskWriteService,
                          RemoteAuditPublisher auditPublisher) {
        this.taskService = taskService;
        this.taskWriteService = taskWriteService;
        this.auditPublisher = auditPublisher;
    }

    /**
     * 分页查询任务列表（ADMIN 全部；其余角色仅本人发起）。
     *
     * @param query 分页查询参数
     * @return 任务分页
     */
    @Operation(summary = "异步任务分页（ADMIN 全部 / 其余仅本人）")
    @GetMapping
    @RequiresPermission("rbac:task")
    public Result<PageResult<TaskVO>> page(TaskPageQuery query) {
        return Result.ok(taskService.page(query));
    }

    /**
     * 按任务编号查详情（本人或 ADMIN，越权 403，M6 导入进度轮询端点）。
     *
     * <p>返回 {@link TaskDetailVO}（M6 契约钉死签名；与 TaskVO 字段一致，
     * 见其类 Javadoc 兼容性决策）。</p>
     *
     * @param taskNo 任务编号
     * @return 任务详情
     */
    @Operation(summary = "任务详情（按 taskNo；越权 403）")
    @GetMapping("/{taskNo}")
    @RequiresPermission("rbac:task")
    public Result<TaskDetailVO> detail(@PathVariable String taskNo) {
        return Result.ok(taskService.detail(taskNo));
    }

    /**
     * 取消任务（M6，协作式取消的 API 侧入口）。
     *
     * <p>契约：仅 <strong>QUEUED/RUNNING</strong> 可取消；已终态
     * （SUCCESS/FAILED/CANCELLED）→ 400（状态机边界，含"取消与完成并发
     * 撞车"的二次确认）。数据权限：复用读侧 {@code detail}（本人或 ADMIN，
     * 越权 403、不存在 404），不另造判定。</p>
     *
     * <p>取消为<strong>协作式</strong>：本端点只负责把状态翻到 CANCELLED
     * 并即时通知发起人；异步 runner 在下一行处理前观察到 CANCELLED 即停止
     * （剩余行跳过、摘要补"已取消"）。若任务在排队态即被取消，runner 拾起
     * 时 start() CAS 失败直接收工，不会产生任何成绩写入。</p>
     *
     * @param taskNo 任务编号
     * @return 空载荷成功响应
     * @throws BizException 404 任务不存在 / 403 越权 / 400 已终态无法取消
     */
    @Operation(summary = "取消任务（QUEUED/RUNNING→CANCELLED；终态 400）")
    @PostMapping("/{taskNo}/cancel")
    @RequiresPermission("rbac:task")
    public Result<Void> cancel(@PathVariable String taskNo) {
        long begin = RemoteAuditPublisher.nowNanos();
        // 读侧详情：不存在 404 + 越权 403（数据权限单一事实源，不复制判定）
        TaskDetailVO task = taskService.detail(taskNo);
        TaskStatus status = TaskStatus.fromName(task.getStatus());
        if (status != TaskStatus.QUEUED && status != TaskStatus.RUNNING) {
            throw new BizException(ErrorCode.BAD_REQUEST, "任务已终态，无法取消");
        }
        // 写侧 CAS：与并发完成撞车时影响 0 行 → 同样按"已终态"处理（状态机边界）
        if (!taskWriteService.cancel(taskNo)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "任务已终态，无法取消");
        }
        auditPublisher.publishSuccess("task", "task.cancel", "taskNo=" + taskNo, begin);
        return Result.ok();
    }
}
