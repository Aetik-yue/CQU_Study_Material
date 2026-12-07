package com.cqu.rbac.service.impl;

import com.cqu.rbac.cli.session.SessionManager;
import com.cqu.rbac.common.annotation.AuditLog;
import com.cqu.rbac.common.annotation.RequiresPermission;
import com.cqu.rbac.common.constants.Constants;
import com.cqu.rbac.common.enums.BizTaskStatus;
import com.cqu.rbac.common.enums.DataScope;
import com.cqu.rbac.common.exception.AuthException;
import com.cqu.rbac.common.exception.BusinessException;
import com.cqu.rbac.common.util.ValidateUtil;
import com.cqu.rbac.domain.dto.BizTaskSubmitDTO;
import com.cqu.rbac.domain.entity.BizTask;
import com.cqu.rbac.domain.vo.LoginUser;
import com.cqu.rbac.service.BizTaskService;
import com.cqu.rbac.task.AsyncTaskEngine;
import com.cqu.rbac.task.TaskStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 虚拟业务系统服务实现：报表任务提交/查询/取消/结果读取，并落实数据权限（ALL/SELF/NONE）。
 *
 * <p>权限模型配合：</p>
 * <ul>
 *   <li>菜单权限 menu:business 控制入口；</li>
 *   <li>操作权限 business:task:* 控制提交/查询/取消/看结果；</li>
 *   <li>角色数据范围 data_scope 控制能看哪些行（ALL 全部 / SELF 仅本人 / NONE 无）。</li>
 * </ul>
 */
public class BizTaskServiceImpl implements BizTaskService {

    private static final Logger log = LoggerFactory.getLogger(BizTaskServiceImpl.class);

    private static final DateTimeFormatter TASK_NO_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM");

    private final TaskStore store;
    private final AsyncTaskEngine engine;
    private final SessionManager sessionManager;

    public BizTaskServiceImpl(TaskStore store, AsyncTaskEngine engine, SessionManager sessionManager) {
        this.store = store;
        this.engine = engine;
        this.sessionManager = sessionManager;
    }

    // ---------------- 提交 ----------------

    @Override
    @RequiresPermission("business:task:submit")
    @AuditLog(module = Constants.MODULE_BUSINESS, operation = "SUBMIT_TASK")
    public BizTask submit(BizTaskSubmitDTO dto) {
        LoginUser user = currentUser();
        if (dto == null) {
            throw new BusinessException("E7000", "任务参数不能为空");
        }
        ValidateUtil.requireNonBlank(dto.getTaskName(), "taskName", "任务名称", 2, 100);

        String type = dto.getTaskType() == null ? "MONTHLY" : dto.getTaskType().trim().toUpperCase();
        if (!type.matches("MONTHLY|QUARTERLY|YEARLY")) {
            throw new BusinessException("E7001", "报表类型只能是 MONTHLY / QUARTERLY / YEARLY", "taskType");
        }
        int rows = dto.getDetailRows() == null ? 200 : dto.getDetailRows();
        if (rows < 10 || rows > 5000) {
            throw new BusinessException("E7002", "明细行数必须在 10-5000 之间", "detailRows");
        }

        String period = dto.getPeriod() == null ? "" : dto.getPeriod().trim();
        if (period.isEmpty()) {
            period = defaultPeriod(type);
        }

        BizTask task = new BizTask();
        task.setTaskNo(nextTaskNo());
        task.setTaskName(dto.getTaskName().trim());
        task.setTaskType(type);
        task.setPeriod(period);
        task.setDetailRows(rows);
        task.setRequesterId(user.getUserId());
        task.setRequesterName(user.getUsername());
        task.setStatus(BizTaskStatus.PENDING);
        task.setProgress(0);
        task.setCreateTime(LocalDateTime.now());
        task = store.save(task);

        try {
            engine.submit(task);
        } catch (RuntimeException e) {
            task.setStatus(BizTaskStatus.FAILED);
            task.setErrorMessage("任务提交线程池失败：" + e.getMessage());
            task.setFinishedAt(LocalDateTime.now());
            store.update(task);
            throw new BusinessException("E7003", "任务提交失败：" + e.getMessage());
        }

        log.info("提交业务任务 [{}]（{}，{}，{} 行），提交人={}，存储模式={}",
                task.getTaskNo(), task.getTaskName(), type, rows, user.getUsername(), store.mode());
        return task;
    }

    /** 未填期间时按类型给默认值 */
    private String defaultPeriod(String type) {
        LocalDate now = LocalDate.now();
        switch (type) {
            case "QUARTERLY":
                return now.getYear() + "-Q" + ((now.getMonthValue() - 1) / 3 + 1);
            case "YEARLY":
                return String.valueOf(now.getYear());
            default:
                return now.format(MONTH_FORMAT);
        }
    }

    /** 任务编号：RPT + 时间戳 + 3 位随机数，冲突时重试 */
    private String nextTaskNo() {
        String base = "RPT" + LocalDateTime.now().format(TASK_NO_FORMAT);
        for (int i = 0; i < 10; i++) {
            String candidate = base + String.format("%03d", ThreadLocalRandom.current().nextInt(1000));
            if (store.findByTaskNo(candidate) == null) {
                return candidate;
            }
        }
        return base + Math.abs(System.nanoTime() % 1000);
    }

    // ---------------- 查询 ----------------

    @Override
    @RequiresPermission("business:task:list")
    public List<BizTask> list(int limit) {
        LoginUser user = currentUser();
        DataScope scope = user.getDataScope();
        if (scope == DataScope.NONE) {
            return new ArrayList<>();
        }
        int size = Math.max(1, Math.min(limit, 100));
        return store.list(user.getUserId(), scope.seesAll(), size);
    }

    @Override
    @RequiresPermission("business:task:list")
    public BizTask get(Long id) {
        BizTask task = requireTask(id);
        checkCanView(task, currentUser());
        return task;
    }

    @Override
    @RequiresPermission("business:task:cancel")
    @AuditLog(module = Constants.MODULE_BUSINESS, operation = "CANCEL_TASK")
    public void cancel(Long id) {
        BizTask task = requireTask(id);
        LoginUser user = currentUser();
        checkCanView(task, user);
        if (task.isTerminal()) {
            throw new BusinessException("E7004", "任务已结束（" + task.getStatusText() + "），无法取消");
        }

        engine.cancel(id);
        // 竞态兜底：极短时间内任务可能尚未进入线程池，直接落库为已取消
        BizTask latest = store.findById(id);
        if (latest != null && !latest.isTerminal()) {
            latest.setStatus(BizTaskStatus.CANCELLED);
            latest.setFinishedAt(LocalDateTime.now());
            latest.setErrorMessage("用户取消");
            store.update(latest);
        }
        log.info("用户 [{}] 取消任务 [{}]", user.getUsername(), task.getTaskNo());
    }

    @Override
    @RequiresPermission("business:task:result")
    public String readResult(Long id) {
        BizTask task = requireTask(id);
        checkCanView(task, currentUser());
        if (task.getStatus() != BizTaskStatus.SUCCESS) {
            throw new BusinessException("E7005", "任务尚未成功完成，当前状态：" + task.getStatusText()
                    + "（进度 " + task.getProgress() + "%）");
        }
        String path = task.getResultPath();
        if (path == null || path.isEmpty()) {
            throw new BusinessException("E7006", "任务没有结果文件");
        }
        Path file = Path.of(path);
        if (!Files.exists(file)) {
            throw new BusinessException("E7007", "结果文件不存在：" + path);
        }
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            StringBuilder sb = new StringBuilder();
            if (task.getResultSummary() != null) {
                sb.append(task.getResultSummary()).append('\n');
            }
            sb.append("结果文件：").append(path).append('\n');
            sb.append("---- 预览（前 12 行）----\n");
            int shown = 0;
            for (String line : lines) {
                if (shown >= 12) {
                    break;
                }
                if (shown == 0) {
                    line = line.replace("\uFEFF", "");
                }
                sb.append(line).append('\n');
                shown++;
            }
            return sb.toString();
        } catch (IOException e) {
            throw new BusinessException("E7008", "读取结果文件失败：" + e.getMessage());
        }
    }

    // ---------------- 仪表盘统计 ----------------

    @Override
    public long countRunning() {
        LoginUser user = sessionManager.getLoginUserOrNull();
        if (user == null || user.getDataScope() == DataScope.NONE) {
            return 0;
        }
        return store.countActive(user.getUserId(), user.getDataScope().seesAll());
    }

    @Override
    public long countCompletedToday() {
        LoginUser user = sessionManager.getLoginUserOrNull();
        if (user == null || user.getDataScope() == DataScope.NONE) {
            return 0;
        }
        return store.countCompletedToday(user.getUserId(), user.getDataScope().seesAll());
    }

    // ---------------- 数据权限辅助 ----------------

    private LoginUser currentUser() {
        return sessionManager.getLoginUser();
    }

    private BizTask requireTask(Long id) {
        if (id == null) {
            throw new BusinessException("E7009", "任务 id 不能为空");
        }
        BizTask task = store.findById(id);
        if (task == null) {
            throw new BusinessException("E7010", "任务不存在：id=" + id);
        }
        return task;
    }

    /** 数据权限：ALL 全部；SELF 仅本人；NONE 无 */
    private void checkCanView(BizTask task, LoginUser user) {
        DataScope scope = user.getDataScope();
        if (scope == DataScope.ALL) {
            return;
        }
        if (scope == DataScope.SELF && user.getUserId() != null
                && user.getUserId().equals(task.getRequesterId())) {
            return;
        }
        throw new AuthException(AuthException.CODE_NO_PERMISSION,
                "数据权限不足：当前数据范围为「" + scope.getDescription() + "」，只能查看本人提交的任务");
    }
}
