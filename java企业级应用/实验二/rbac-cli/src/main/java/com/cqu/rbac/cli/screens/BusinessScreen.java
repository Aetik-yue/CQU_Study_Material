package com.cqu.rbac.cli.screens;

import com.cqu.rbac.cli.console.ConsolePrinter;
import com.cqu.rbac.cli.console.ConsoleReader;
import com.cqu.rbac.cli.console.QuitSignal;
import com.cqu.rbac.cli.menu.Menu;
import com.cqu.rbac.common.exception.BusinessException;
import com.cqu.rbac.domain.dto.BizTaskSubmitDTO;
import com.cqu.rbac.domain.entity.BizTask;
import com.cqu.rbac.domain.vo.LoginUser;
import com.cqu.rbac.support.ServiceLocator;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 虚拟业务系统 —— 报表任务中心。
 *
 * <p>演示“权限模型 + 虚拟业务 + 线程异步长任务”的组合：</p>
 * <ul>
 *   <li>菜单/操作权限控制入口与动作；角色数据范围控制可见任务；</li>
 *   <li>提交后立即返回菜单，任务在 biz-worker 线程执行，前台可继续操作；</li>
 *   <li>任务列表可刷新查看进度；完成后可查看结果摘要与 CSV 预览。</li>
 * </ul>
 */
public class BusinessScreen extends AbstractScreen {

    private static final DateTimeFormatter MONTH_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM");

    public BusinessScreen(ConsolePrinter printer, ConsoleReader reader, ServiceLocator locator) {
        super(printer, reader, locator);
    }

    public Menu build() {
        LoginUser me = locator.sessionManager().getLoginUser();
        Menu menu = new Menu("业务中心 · 异步报表任务");
        menu.subtitle(this::subtitle);

        menu.addSection("任 务");
        if (me.hasPermission("business:task:submit")) {
            menu.add("1", "提交报表任务（异步执行）", this::submitTask);
        }
        if (me.hasPermission("business:task:list")) {
            menu.add("2", "任务列表 / 刷新进度", this::listTasks);
        }
        if (me.hasPermission("business:task:result")) {
            menu.add("3", "查看任务结果", this::viewResult);
        }
        if (me.hasPermission("business:task:cancel")) {
            menu.add("4", "取消任务", this::cancelTask);
        }

        menu.addSection("说 明");
        menu.add("5", "异步执行 / 存储模式说明", this::showHowItWorks);
        menu.addBack("0", "返回上级");
        return menu;
    }

    private String subtitle() {
        LoginUser me = locator.sessionManager().getLoginUser();
        long running = locator.bizTaskService().countRunning();
        return "数据范围：" + me.getDataScope().getDescription()
                + " · 进行中任务 " + running + " 个"
                + " · 存储：" + locator.taskStore().mode()
                + " · 后台线程：biz-worker-N";
    }

    // ---------------- 1. 提交 ----------------

    private void submitTask() {
        String defaultPeriod = LocalDate.now().format(MONTH_FORMAT);
        List<FormField> fields = List.of(
                new FormField("taskName", "任务名称", "2-100 位", "月度财务报表", true, false)
                        .value("月度财务报表 " + defaultPeriod),
                new FormField("taskType", "报表类型", "MONTHLY / QUARTERLY / YEARLY", "MONTHLY", true, false)
                        .value("MONTHLY"),
                new FormField("period", "报表期间", "如 2026-10 / 2026-Q4 / 2026；回车用默认", defaultPeriod, false, false)
                        .value(defaultPeriod),
                new FormField("detailRows", "明细行数", "10-5000，默认 200", "200", false, false)
                        .value("200"));

        BizTaskSubmitDTO dto = new BizTaskSubmitDTO();
        runForm("提交报表任务（异步）", fields, () -> {
            dto.setTaskName(fields.get(0).value);
            dto.setTaskType(fields.get(1).value);
            dto.setPeriod(fields.get(2).value);
            dto.setDetailRows((int) parseLongField(fields.get(3).value, "detailRows", "明细行数", 200));
            BizTask task = locator.bizTaskService().submit(dto);
            printer.success("任务已提交：" + task.getTaskNo() + "（" + task.getStatusText() + "）");
            printer.info("后台线程已启动，现在即可返回菜单继续操作；在【2 任务列表】可刷新查看进度");
        });
    }

    // ---------------- 2. 列表 / 刷新 ----------------

    private void listTasks() {
        LoginUser me = locator.sessionManager().getLoginUser();
        while (true) {
            List<BizTask> tasks;
            try {
                tasks = locator.bizTaskService().list(20);
            } catch (BusinessException e) {
                printer.warn(e.getMessage());
                return;
            }
            printer.title("任务列表（最近 20 条）");
            printer.keyValue("数据范围", me.getDataScope().getDescription() + "（"
                    + scopeHint(me) + "）");
            printer.keyValue("存储模式", locator.taskStore().mode());

            if (tasks.isEmpty()) {
                printer.warn("暂无可见任务 · 可返回后选择【1 提交报表任务】");
            } else {
                List<String[]> rows = new ArrayList<>();
                for (BizTask task : tasks) {
                    rows.add(new String[]{
                            String.valueOf(task.getId()),
                            task.getTaskNo(),
                            task.getTaskName(),
                            task.getStatusText(),
                            (task.getProgress() == null ? 0 : task.getProgress()) + "%",
                            durationText(task.getDurationMs()),
                            task.getResultSummary() == null ? "-" : task.getResultSummary()
                    });
                }
                printer.table(new String[]{"ID", "任务号", "名称", "状态", "进度", "耗时", "结果摘要"}, rows);
                printer.info("共 " + tasks.size() + " 条 · 任务在后台 biz-worker 线程执行，前台可继续操作");
            }
            printer.info("r 立即刷新 / w 等待 1 秒并刷新 / b 返回");

            String cmd = reader.readString("选择刷新方式：");
            if (cmd.isEmpty() || "b".equalsIgnoreCase(cmd)) {
                return;
            }
            if ("q".equalsIgnoreCase(cmd)) {
                throw new QuitSignal();
            }
            if ("w".equalsIgnoreCase(cmd)) {
                pauseOneSecond();
                continue;
            }
            if (!"r".equalsIgnoreCase(cmd)) {
                printer.warn("无效输入：r 刷新 / w 等待刷新 / b 返回");
            }
        }
    }

    // ---------------- 3. 查看结果 ----------------

    private void viewResult() {
        Long id = reader.readLongRequired("任务 ID（b 取消）：");
        if (id == null) {
            return;
        }
        BizTask task = locator.bizTaskService().get(id);
        printer.clearScreen();
        printer.title("任务详情 / 结果 · " + task.getTaskNo());
        printer.keyValue("名称", task.getTaskName());
        printer.keyValue("类型 / 期间", task.getTypeText() + " / " + task.getPeriod());
        printer.keyValue("提交人", task.getRequesterName() + "（id=" + task.getRequesterId() + "）");
        printer.keyValue("状态 / 进度", task.getStatusText() + " / "
                + (task.getProgress() == null ? 0 : task.getProgress()) + "%");
        printer.keyValue("耗时", durationText(task.getDurationMs()));

        if (task.getStatus() != com.cqu.rbac.common.enums.BizTaskStatus.SUCCESS) {
            printer.warn("任务尚未成功完成，暂无结果可查看");
            if (task.getErrorMessage() != null) {
                printer.info("说明：" + task.getErrorMessage());
            }
            if (pauseEnabled()) {
                reader.readString("按回车返回业务中心：");
            }
            return;
        }

        String text = locator.bizTaskService().readResult(id);
        for (String line : text.split("\n")) {
            printer.line(printer.margin() + line);
        }
        if (pauseEnabled()) {
            reader.readString("按回车返回业务中心：");
        }
    }

    // ---------------- 4. 取消 ----------------

    private void cancelTask() {
        Long id = reader.readLongRequired("任务 ID（b 取消）：");
        if (id == null) {
            return;
        }
        BizTask task = locator.bizTaskService().get(id);
        printer.title("取消任务 · " + task.getTaskNo());
        printer.keyValue("名称", task.getTaskName());
        printer.keyValue("当前状态", task.getStatusText() + " / "
                + (task.getProgress() == null ? 0 : task.getProgress()) + "%");
        if (!reader.confirm("确认取消该任务吗？")) {
            printer.warn("操作已取消");
            return;
        }
        locator.bizTaskService().cancel(id);
        printer.success("任务 [" + task.getTaskNo() + "] 已取消");
    }

    // ---------------- 5. 说明 ----------------

    private void showHowItWorks() {
        LoginUser me = locator.sessionManager().getLoginUser();
        printer.title("异步执行 / 存储模式说明");
        printer.keyValue("虚拟业务", "财务报表生成（模拟数据，不涉及真实业务）");
        printer.keyValue("异步线程", "固定大小线程池，线程名 biz-worker-1/2；提交后立即返回");
        printer.keyValue("任务存储", locator.taskStore().mode()
                + "（db.properties: storage.task=jdbc|file，或 -Dstorage.task=file）");
        printer.keyValue("结果文件", "data/reports/report_<任务号>.csv（UTF-8 BOM + CRLF）");
        printer.keyValue("数据范围", me.getDataScope().getDescription() + "（" + scopeHint(me) + "）");
        printer.info("提示：日志 logs/rbac.log 中可看到 [biz-worker-N] 线程的进度记录");
        printer.info("切换存储模式后重启程序即可；file 模式任务记录持久化在 data/tasks/tasks.tsv");
    }

    // ---------------- 辅助 ----------------

    private String scopeHint(LoginUser me) {
        switch (me.getDataScope()) {
            case ALL:
                return "可查看全部用户的任务";
            case SELF:
                return "仅可查看本人提交的任务";
            default:
                return "无业务数据可见";
        }
    }

    private String durationText(Long durationMs) {
        if (durationMs == null) {
            return "-";
        }
        if (durationMs < 1000) {
            return durationMs + "ms";
        }
        return String.format("%.1fs", durationMs / 1000.0);
    }

    private void pauseOneSecond() {
        try {
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
