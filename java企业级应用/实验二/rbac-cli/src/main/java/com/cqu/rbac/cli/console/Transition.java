package com.cqu.rbac.cli.console;

import com.cqu.rbac.domain.vo.LoginUser;

import java.io.PrintStream;

/**
 * 登录转场动画：登录成功后自动播放「欢迎扫光 → 启动清单 → 渐变进度条」，随后直接进入主菜单（无需回车）。
 * <p>动效手法参考开源 TUI 生态的通用实现——Charm bubbles 的 braille 旋转子、rich 的横向渐变扫光、
 * GitHub Copilot CLI 的单行重绘帧动画——但零第三方依赖，全部基于 ANSI 转义序列自实现：
 * 仅使用 \r 单行重绘与前景色渐变，不触碰滚动区域与绝对光标定位，Windows Terminal 与传统 conhost 均安全。</p>
 * <ul>
 *   <li>仅交互式终端播放；脚本/重定向环境保持旧版静态成功提示，自动化回归输出完全不变</li>
 *   <li>{@code ui.animation=false} 关闭动画（恒为静态提示）；{@code ui.animation=force} 非交互式也播放（自检/录屏用）</li>
 *   <li>动画期间隐藏光标，结束或线程中断时在 finally 中恢复</li>
 * </ul>
 */
public final class Transition {

    /** braille 旋转子帧（bubbles 同款字符集） */
    private static final String[] SPINNER = {"⠋", "⠙", "⠹", "⠸", "⠼", "⠴", "⠦", "⠧", "⠇", "⠏"};
    /** 默认帧间隔（毫秒） */
    private static final long FRAME_MS = 42;
    /** 进度条格数 */
    private static final int BAR_WIDTH = 40;

    private Transition() {
    }

    /**
     * 播放登录成功转场。
     *
     * @param printer 输出器（提供主题与交互式判定）
     * @param enabled ui.animation 开关（false 时恒为静态提示）
     * @param force   非交互式也强制播放（自动化自检用）
     * @param user    登录成功的用户会话
     */
    public static void afterLogin(ConsolePrinter printer, boolean enabled, boolean force, LoginUser user) {
        if (!enabled || !(printer.isInteractive() || force)) {
            printer.blankLine();
            printer.success("登录成功，欢迎 " + user.realNameOrUsername()
                    + "（" + user.roleNamesText() + "）");
            return;
        }

        Theme theme = printer.theme();
        PrintStream out = System.out;
        String margin = printer.margin();
        printer.blankLine();
        out.print("\u001B[?25l");
        try {
            playWelcome(theme, out, user, margin);
            playChecklist(theme, out, user, margin);
            playProgress(theme, out, margin);
        } finally {
            out.print("\u001B[?25h");
            out.flush();
        }
        printer.blankLine();
    }

    /**
     * 退出收尾动画：渐变扫光的告别词（仅交互式播放；脚本/重定向环境零输出，替代最后的"按回车继续"）。
     */
    public static void goodbye(ConsolePrinter printer) {
        if (!printer.isInteractive()) {
            return;
        }
        Theme theme = printer.theme();
        PrintStream out = System.out;
        String margin = printer.margin();
        String text = "✦ 已安全退出 · 感谢使用 RBAC 权限管理系统 ✦";
        out.print("\u001B[?25l");
        try {
            int frames = 9;
            for (int f = 0; f <= frames; f++) {
                out.print("\r" + margin + shimmer(theme, text, (double) f / frames));
                out.flush();
                if (!nap()) {
                    break;
                }
            }
            out.println();
        } finally {
            out.print("\u001B[?25h");
            out.flush();
        }
        printer.blankLine();
    }

    // ---------------- 阶段一：欢迎词渐变扫光 ----------------

    /** 欢迎词整行逐帧重绘，高光窗口从左到右扫过（PRIMARY→ACCENT 渐变底 + 白色高光） */
    private static void playWelcome(Theme theme, PrintStream out, LoginUser user, String margin) {
        String text = "✦ 登录成功 · 欢迎回来，" + user.realNameOrUsername() + " ✦";
        int frames = 9;
        for (int f = 0; f <= frames; f++) {
            out.print("\r" + margin + shimmer(theme, text, (double) f / frames));
            out.flush();
            if (!nap()) {
                break;
            }
        }
        out.println();
    }

    // ---------------- 阶段二：启动清单（spinner → 对勾） ----------------

    /** 逐项启动清单：每项先以 braille 旋转子加载数帧，完成后定格为绿色对勾 */
    private static void playChecklist(Theme theme, PrintStream out, LoginUser user, String margin) {
        String[] steps = {
                "验证身份凭证",
                "加载角色与权限（" + user.getPermissions().size() + " 项）",
                "初始化动态菜单",
                "建立审计会话"
        };
        boolean live = true;
        for (String label : steps) {
            if (live) {
                for (int f = 0; f < 4; f++) {
                    out.print("\r" + margin + theme.fgBold(Theme.PRIMARY, SPINNER[f]) + " " + label + "…");
                    out.flush();
                    if (!nap()) {
                        live = false;
                        break;
                    }
                }
            }
            // 行尾多补空格，盖掉 spinner 帧残留的「…」
            out.println("\r" + margin + theme.fgBold(Theme.SUCCESS, "√") + " " + label + "  ");
        }
    }

    // ---------------- 阶段三：渐变进度条填充 + 扫光 ----------------

    /** 进度条从 0% 逐格填充至 100%，再做一遍从左到右的扫光后定格 */
    private static void playProgress(Theme theme, PrintStream out, String margin) {
        for (int filled = 0; filled <= BAR_WIDTH; filled += 2) {
            int pct = filled * 100 / BAR_WIDTH;
            out.print("\r" + margin + bar(theme, filled, -1) + " " + String.format("%3d%%", pct));
            out.flush();
            if (!nap(28)) {
                break;
            }
        }
        for (int s = 0; s <= 5; s++) {
            out.print("\r" + margin + bar(theme, BAR_WIDTH, (double) s / 5) + " 100%");
            out.flush();
            if (!nap()) {
                break;
            }
        }
        out.println("\r" + margin + bar(theme, BAR_WIDTH, -1) + " 100%");
    }

    // ---------------- 渲染工具 ----------------

    /**
     * 渐变扫光文本：底色为 PRIMARY→ACCENT 横向插值，高光窗口（宽度约 0.22）中心随 phase 移动，
     * 窗口内的字符向白色（TEXT）混合，形成一道亮带扫过整行的效果。
     */
    private static String shimmer(Theme theme, String text, double phase) {
        int columns = Math.max(1, Theme.displayWidth(text) - 1);
        Theme.Color[] stops = {Theme.PRIMARY, Theme.ACCENT};
        StringBuilder sb = new StringBuilder(text.length() * 4);
        int col = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            double t = Math.min(1, (double) col / columns);
            Theme.Color base = ramp(stops, t);
            double glow = Math.max(0, 1 - Math.abs(t - phase) / 0.22);
            Theme.Color mixed = glow > 0 ? base.mix(Theme.TEXT, glow * 0.8) : base;
            sb.append(theme.fg(mixed, String.valueOf(c)));
            col += Theme.isWide(c) ? 2 : 1;
        }
        return sb.toString();
    }

    /**
     * 进度条：已填充部分为 PRIMARY→ACCENT 渐变（phase ≥ 0 时叠加扫光高光），未填充部分为暗色 ░。
     * 每帧输出宽度恒定（BAR_WIDTH 格 + 百分比），保证 \r 重绘不留残影。
     */
    private static String bar(Theme theme, int filled, double phase) {
        Theme.Color[] stops = {Theme.PRIMARY, Theme.ACCENT};
        StringBuilder sb = new StringBuilder(BAR_WIDTH * 4);
        for (int i = 0; i < BAR_WIDTH; i++) {
            double t = (double) i / (BAR_WIDTH - 1);
            if (i < filled) {
                Theme.Color base = ramp(stops, t);
                double glow = phase >= 0 ? Math.max(0, 1 - Math.abs(t - phase) / 0.25) : 0;
                Theme.Color mixed = glow > 0 ? base.mix(Theme.TEXT, glow * 0.85) : base;
                sb.append(theme.fg(mixed, "█"));
            } else {
                sb.append(theme.fg(Theme.BORDER, "░"));
            }
        }
        return sb.toString();
    }

    /** 多色标插值（与 Theme.interpolate 同算法；Color.mix 为包内可见） */
    private static Theme.Color ramp(Theme.Color[] stops, double t) {
        double scaled = Math.max(0, Math.min(1, t)) * (stops.length - 1);
        int idx = (int) scaled;
        if (idx >= stops.length - 1) {
            return stops[stops.length - 1];
        }
        return stops[idx].mix(stops[idx + 1], scaled - idx);
    }

    // ---------------- 帧间隔 ----------------

    private static boolean nap() {
        return nap(FRAME_MS);
    }

    /** 帧间隔；线程被中断时恢复中断标记并返回 false（动画立即定格收尾，不再阻塞） */
    private static boolean nap(long ms) {
        try {
            Thread.sleep(ms);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
