package com.cqu.rbac.cli.screens;

import com.cqu.rbac.cli.console.ConsolePrinter;
import com.cqu.rbac.cli.console.ConsoleReader;
import com.cqu.rbac.cli.console.ReloginSignal;
import com.cqu.rbac.cli.console.Theme;
import com.cqu.rbac.cli.menu.Menu;
import com.cqu.rbac.cli.menu.MenuEngine;
import com.cqu.rbac.domain.entity.AuditLog;
import com.cqu.rbac.domain.vo.LoginUser;
import com.cqu.rbac.support.ServiceLocator;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

/**
 * 主菜单（按权限动态构建）：菜单入口根据当前用户的权限动态显示，无权限的入口不可见。
 * <p>视觉：业务功能 / 账户 两个分组，双列排布；副标题为会话概况（按可见权限统计各域数量）。</p>
 */
public class MainScreen extends AbstractScreen {

    private final MenuEngine engine;

    public MainScreen(ConsolePrinter printer, ConsoleReader reader, ServiceLocator locator, MenuEngine engine) {
        super(printer, reader, locator);
        this.engine = engine;
    }

    /** 构建主菜单（动态鉴权 + 分组 + 会话概况副标题） */
    public Menu build() {
        LoginUser me = locator.sessionManager().getLoginUser();
        Menu menu = new Menu("主菜单");

        int index = 1;
        boolean businessSection = false;

        if (me.hasPermission("menu:user")) {
            businessSection = ensureSection(menu, businessSection, "业 务 功 能");
            menu.add(String.valueOf(index++), "用户管理",
                    () -> engine.run(new UserScreen(printer, reader, locator, engine).build()));
        }
        if (me.hasPermission("menu:role")) {
            businessSection = ensureSection(menu, businessSection, "业 务 功 能");
            menu.add(String.valueOf(index++), "角色管理",
                    () -> engine.run(new RoleScreen(printer, reader, locator, engine).build()));
        }
        if (me.hasPermission("menu:permission")) {
            businessSection = ensureSection(menu, businessSection, "业 务 功 能");
            menu.add(String.valueOf(index++), "权限管理",
                    () -> engine.run(new PermissionScreen(printer, reader, locator).build()));
        }
        if (me.hasPermission("menu:resource")) {
            businessSection = ensureSection(menu, businessSection, "业 务 功 能");
            menu.add(String.valueOf(index++), "资源管理",
                    () -> engine.run(new ResourceScreen(printer, reader, locator).build()));
        }
        if (me.hasPermission("resource:check")) {
            businessSection = ensureSection(menu, businessSection, "业 务 功 能");
            menu.add(String.valueOf(index++), "权限校验演示",
                    () -> engine.run(new AuthzTestScreen(printer, reader, locator).build()));
        }
        if (me.hasPermission("menu:audit")) {
            businessSection = ensureSection(menu, businessSection, "业 务 功 能");
            menu.add(String.valueOf(index++), "审计日志",
                    () -> engine.run(new AuditScreen(printer, reader, locator).build()));
        }
        if (me.hasPermission("menu:business")) {
            menu.addSection("虚 拟 业 务");
            // 使用字母键 w，避免新增主菜单项导致既有编号整体后移（回归脚本按编号导航）
            menu.add("w", "业务中心（异步报表任务）",
                    () -> engine.run(new BusinessScreen(printer, reader, locator).build()));
        }

        menu.addSection("账 户");
        menu.add(String.valueOf(index++), "修改本人密码",
                () -> engine.run(new ProfileScreen(printer, reader, locator).build()));
        menu.add(String.valueOf(index++), "我的身份与权限", this::showMyIdentity);
        menu.add(String.valueOf(index++), "切换账号", this::switchAccount);
        menu.addExit("0", "退出登录并关闭程序", () -> locator.authService().logout());

        menu.subtitle(this::statsLines);
        menu.footer(this::recentActivityLines);
        return menu;
    }

    /** 首次遇到业务菜单时插入分组标题 */
    private boolean ensureSection(Menu menu, boolean added, String title) {
        if (!added) {
            menu.addSection(title);
        }
        return true;
    }

    // ---------------- 切换账号 ----------------

    /** 注销当前会话并回到登录页（不关闭程序） */
    private void switchAccount() {
        locator.authService().logout();
        throw new ReloginSignal();
    }

    // ---------------- 会话概况（仪表盘） ----------------

    /**
     * 概况区（每次渲染实时求值，至多 2 行）：
     * 行 1 = 各域计数 + 连接池状态；行 2 = 今日审计脉动条。按当前用户可见权限裁剪，无段可显返回 null。
     * <p>直接走 DAO 统计（不经服务代理），避免渲染触发审计记录；单段失败自动跳过。</p>
     */
    private String statsLines() {
        LoginUser me = locator.sessionManager().getLoginUser();
        List<String> lines = new ArrayList<>();
        String counts = domainCounts(me);
        if (counts != null) {
            lines.add(counts);
        }
        String audit = auditPulse(me);
        if (audit != null) {
            lines.add(audit);
        }
        String tasks = taskPulse(me);
        if (tasks != null) {
            lines.add(tasks);
        }
        return lines.isEmpty() ? null : String.join("\n", lines);
    }

    /** 行 3：后台任务概览（进行中 / 今日完成），需 business:task:list */
    private String taskPulse(LoginUser me) {
        if (!me.hasPermission("business:task:list")) {
            return null;
        }
        try {
            long running = locator.bizTaskService().countRunning();
            long done = locator.bizTaskService().countCompletedToday();
            Theme theme = printer.theme();
            return theme.fg(Theme.MUTED, "后台任务") + " "
                    + theme.fgBold(running > 0 ? Theme.WARN : Theme.PRIMARY, String.valueOf(running))
                    + theme.fg(Theme.MUTED, " 运行中")
                    + sep() + theme.fg(Theme.MUTED, "今日完成") + " "
                    + theme.fgBold(Theme.SUCCESS, String.valueOf(done));
        } catch (Exception e) {
            return null;
        }
    }

    /** 行 1：用户/角色/权限/资源计数（按权限裁剪）+ 连接池状态 */
    private String domainCounts(LoginUser me) {
        StringBuilder sb = new StringBuilder();
        if (me.hasPermission("user:list")) {
            appendStat(sb, "用户", safeCount(() -> locator.userDao().countByCondition(null, null)));
        }
        if (me.hasPermission("role:list")) {
            appendStat(sb, "角色", safeCount(() -> locator.roleDao().count()));
        }
        if (me.hasPermission("permission:list")) {
            appendStat(sb, "权限", safeCount(() -> locator.permissionDao().count()));
        }
        if (me.hasPermission("resource:list")) {
            appendStat(sb, "资源", safeCount(() -> locator.resourceDao().count()));
        }
        String pool = locator.dataSourceManager().poolSummary();
        if (pool != null) {
            appendText(sb, pool);
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    /** 行 2：今日审计脉动——总数/成功/失败 + 10 格成功率条 */
    private String auditPulse(LoginUser me) {
        if (!me.hasPermission("audit:list")) {
            return null;
        }
        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        Long total = safeCount(() -> locator.auditLogDao()
                .countByCondition(null, null, null, todayStart, null));
        Long success = safeCount(() -> locator.auditLogDao()
                .countByCondition(null, null, "SUCCESS", todayStart, null));
        if (total == null) {
            return null;
        }
        long ok = success == null ? 0 : success;
        long fail = Math.max(0, total - ok);
        Theme theme = printer.theme();
        StringBuilder sb = new StringBuilder();
        sb.append(theme.fg(Theme.MUTED, "今日审计")).append(' ')
                .append(theme.fgBold(Theme.PRIMARY, String.valueOf(total)));
        sb.append(sep()).append(theme.fg(Theme.MUTED, "成功")).append(' ')
                .append(theme.fgBold(Theme.SUCCESS, String.valueOf(ok)));
        sb.append(sep()).append(theme.fg(Theme.MUTED, "失败")).append(' ')
                .append(theme.fgBold(Theme.DANGER, String.valueOf(fail)));
        sb.append("  ").append(rateBar(ok, total));
        return sb.toString();
    }

    /** 10 格成功率条：≥90% 绿 / ≥60% 黄 / 其余红；当日无审计为灰色空条 */
    private String rateBar(long success, long total) {
        Theme theme = printer.theme();
        int filled = total == 0 ? 0 : (int) Math.round(success * 10.0 / total);
        Theme.Color color;
        if (total == 0) {
            color = Theme.MUTED;
        } else if (success * 100 >= total * 90) {
            color = Theme.SUCCESS;
        } else if (success * 100 >= total * 60) {
            color = Theme.WARN;
        } else {
            color = Theme.DANGER;
        }
        StringBuilder sb = new StringBuilder(10);
        for (int i = 0; i < 10; i++) {
            sb.append(theme.fg(color, i < filled ? "█" : "░"));
        }
        return sb.toString();
    }

    // ---------------- 最近动态（页脚分区） ----------------

    /**
     * 最近动态：最近 3 条审计（时间 / 用户 / 操作 / 结果）。
     * 需 {@code audit:list} 权限，否则返回 null（整个分区不渲染）；走 DAO 直查，无审计噪音。
     */
    private List<String> recentActivityLines() {
        LoginUser me = locator.sessionManager().getLoginUser();
        if (!me.hasPermission("audit:list")) {
            return null;
        }
        List<AuditLog> logs = safeList(() ->
                locator.auditLogDao().findPage(null, null, null, null, null, 0, 3));
        if (logs == null) {
            return null;
        }
        if (logs.isEmpty()) {
            return List.of(printer.theme().fg(Theme.MUTED, "暂无审计记录"));
        }
        DateTimeFormatter hm = DateTimeFormatter.ofPattern("HH:mm");
        Theme theme = printer.theme();
        List<String> lines = new ArrayList<>();
        for (AuditLog entry : logs) {
            String time = entry.getCreateTime() == null ? "--:--" : entry.getCreateTime().format(hm);
            String user = Theme.padRight(
                    Theme.truncate(entry.getUsername() == null ? "-" : entry.getUsername(), 10), 12);
            String operation = Theme.padRight(
                    Theme.truncate(entry.getOperation() == null ? "-" : entry.getOperation(), 18), 20);
            String result = "FAILURE".equals(entry.getResult())
                    ? theme.fgBold(Theme.DANGER, "FAILURE")
                    : theme.fg(Theme.SUCCESS, "SUCCESS");
            lines.add(theme.fg(Theme.MUTED, time) + "  " + user + operation + result);
        }
        return lines;
    }

    // ---------------- 统计工具 ----------------

    private Long safeCount(Callable<Long> query) {
        try {
            return query.call();
        } catch (Exception e) {
            return null;
        }
    }

    private <T> List<T> safeList(Callable<List<T>> query) {
        try {
            return query.call();
        } catch (Exception e) {
            return null;
        }
    }

    /** 追加"标签 数字"段（标签灰、数字主色加粗） */
    private void appendStat(StringBuilder sb, String label, Long value) {
        if (value == null) {
            return;
        }
        if (sb.length() > 0) {
            sb.append(sep());
        }
        Theme theme = printer.theme();
        sb.append(theme.fg(Theme.MUTED, label)).append(' ')
                .append(theme.fgBold(Theme.PRIMARY, String.valueOf(value)));
    }

    /** 追加纯文本段（连接池状态等，灰色） */
    private void appendText(StringBuilder sb, String text) {
        if (text == null) {
            return;
        }
        if (sb.length() > 0) {
            sb.append(sep());
        }
        sb.append(printer.theme().fg(Theme.MUTED, text));
    }

    private String sep() {
        return printer.theme().fg(Theme.MUTED, " · ");
    }

    // ---------------- 我的身份与权限 ----------------

    private void showMyIdentity() {
        LoginUser me = locator.sessionManager().getLoginUser();
        printIdentity(me);
        printMenuTree(me.getMenus(), "当前账号没有任何菜单权限");
    }
}
