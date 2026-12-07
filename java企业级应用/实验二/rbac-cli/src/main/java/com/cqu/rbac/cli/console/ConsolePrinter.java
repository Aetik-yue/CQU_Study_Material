package com.cqu.rbac.cli.console;

import com.cqu.rbac.common.result.Result;

import java.util.List;

/**
 * 控制台输出器：统一的"圆角面板 + 状态栏 + 带框表格 + 语义色徽标"渲染。
 * <p>设计参考开源 TUI 项目的通用语言（lipgloss 的圆角边框/内边距/对齐、git/gh 的状态色），
 * 使用 ANSI 自行绘制，不依赖第三方库。</p>
 * <ul>
 *   <li>交互式终端启动时探测尺寸（解析 {@code mode con}），面板按宽度自适应（76~96 列）并整体居中；
 *       行级输出的统一左边距由 {@link #margin()} 提供</li>
 *   <li>垂直方向恒顶格渲染（TUI 惯例）：{@code mode con} 在 Windows Terminal 下返回的是缓冲区行数
 *       （含滚动历史）而非视口行数，据此做垂直居中不可靠也不自然，P3 已撤销</li>
 *   <li>非交互式（脚本/重定向）固定 76 列跨度 + 2 列缩进、不输出清屏控制符，自动化测试输出稳定</li>
 *   <li>表格按显示宽度对齐（中文按 2 列），超宽时自动压缩列宽</li>
 * </ul>
 */
public class ConsolePrinter {

    /** 经典布局：面板跨度（边框到边框，= 旧版 78 列整行减 2 列缩进） */
    private static final int DEFAULT_PANEL_SPAN = 76;
    /** 经典布局：表格最大总宽（超过则自动压缩列宽） */
    private static final int DEFAULT_TABLE_MAX_WIDTH = 112;
    /** 单元格最大显示宽度 */
    private static final int MAX_CELL_WIDTH = 30;
    /** 宽终端下面板跨度上限（边框到边框） */
    private static final int MAX_PANEL_SPAN = 96;
    /** 表格总宽上限 */
    private static final int TABLE_WIDTH_CAP = 114;

    private final Theme theme;
    private final boolean clearScreenEnabled;
    /** 是否交互式终端（清屏仅在交互式下生效） */
    private final boolean interactive;

    // ---- 自适应布局（交互式探测终端列数后计算；脚本环境 = 经典布局 + 2 列缩进） ----
    /** 面板跨度（边框到边框，不含左边距） */
    private final int panelSpan;
    /** 左边距（整屏居中偏移；经典布局为 2） */
    private final int leftPad;
    private final int innerWidth;
    private final int contentWidth;
    private final int tableMaxWidth;

    public ConsolePrinter(boolean colorEnabled, boolean clearScreenEnabled) {
        this(colorEnabled, clearScreenEnabled, true);
    }

    public ConsolePrinter(boolean colorEnabled, boolean clearScreenEnabled, boolean trueColor) {
        this.theme = new Theme(colorEnabled, trueColor);
        this.clearScreenEnabled = clearScreenEnabled;
        // ui.forceInteractive=true 仅用于自动化/录屏：stdin 被重定向时仍按交互式终端渲染与清屏
        this.interactive = System.console() != null || Boolean.getBoolean("ui.forceInteractive");

        int cols = 0;
        if (interactive) {
            int[] size = detectTerminalSize();
            if (size != null) {
                cols = size[0];
            }
        }
        int span;
        int pad;
        int tableMax;
        if (cols >= 90) {
            span = Math.min(cols - 2, MAX_PANEL_SPAN);
            pad = Math.max(0, (cols - span) / 2);
            tableMax = Math.min(cols - pad - 1, TABLE_WIDTH_CAP);
        } else if (cols > 0) {
            span = DEFAULT_PANEL_SPAN;
            pad = Math.max(0, (cols - span) / 2);
            tableMax = Math.min(cols - pad - 1, DEFAULT_TABLE_MAX_WIDTH);
        } else {
            span = DEFAULT_PANEL_SPAN;
            pad = 2;
            tableMax = DEFAULT_TABLE_MAX_WIDTH;
        }
        this.panelSpan = span;
        this.leftPad = pad;
        this.innerWidth = span - 2;
        this.contentWidth = span - 4;
        this.tableMaxWidth = tableMax;
    }

    /**
     * 探测终端尺寸：Windows 下解析 {@code mode con} 输出（兼容中英文与 GBK/UTF-8 编码）；
     * 非 Windows 或探测失败返回 null（回退经典布局）。
     */
    private static int[] detectTerminalSize() {
        if (!System.getProperty("os.name", "").toLowerCase().contains("win")) {
            return null;
        }
        try {
            Process process = new ProcessBuilder("cmd", "/c", "mode", "con").redirectErrorStream(true).start();
            byte[] bytes = process.getInputStream().readAllBytes();
            if (!process.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return null;
            }
            for (String encoding : new String[]{"GBK", "UTF-8"}) {
                String text = new String(bytes, java.nio.charset.Charset.forName(encoding));
                java.util.regex.Matcher cols = java.util.regex.Pattern
                        .compile("(?im)^\\s*(?:列|Columns)[\\s\\u3000]*[:：][\\s\\u3000]*(\\d+)")
                        .matcher(text);
                java.util.regex.Matcher rowsM = java.util.regex.Pattern
                        .compile("(?im)^\\s*(?:行|Lines)[\\s\\u3000]*[:：][\\s\\u3000]*(\\d+)")
                        .matcher(text);
                if (cols.find() && rowsM.find()) {
                    return new int[]{Integer.parseInt(cols.group(1)), Integer.parseInt(rowsM.group(1))};
                }
            }
        } catch (Exception ignored) {
            // 探测失败：按经典布局渲染
        }
        return null;
    }

    /** 主题（供 ConsoleReader 等组件复用配色） */
    public Theme theme() {
        return theme;
    }

    /** 面板内容区宽度（随终端宽度自适应） */
    public int contentWidth() {
        return contentWidth;
    }

    /** 是否交互式终端 */
    public boolean isInteractive() {
        return interactive;
    }

    /** 左边距（所有行级输出的统一前缀；经典布局为 2 空格） */
    public String margin() {
        return Theme.repeat(' ', leftPad);
    }

    // ---------------- 基础输出 ----------------

    /** 清屏（仅交互式 + 开启时生效；光标回原点，垂直方向恒顶格渲染） */
    public void clearScreen() {
        if (interactive && clearScreenEnabled) {
            System.out.print("\u001B[2J\u001B[H");
            System.out.flush();
        }
    }

    /** 空行 */
    public void blankLine() {
        System.out.println();
    }

    /** 原始行输出 */
    public void line(String text) {
        System.out.println(text == null ? "" : text);
    }

    /** 分区横线 */
    public void divider() {
        System.out.println(margin() + theme.fg(Theme.BORDER, Theme.repeat('─', innerWidth)));
    }

    // ---------------- 面板（圆角边框） ----------------

    /**
     * 面板顶边：{@code ╭─ 标题 ───────────── 右侧信息 ─╮}
     *
     * @param leftTitle  左侧标题（可为空）
     * @param rightText  右侧信息（可为空）
     */
    public void panelTop(String leftTitle, String rightText) {
        String title = leftTitle == null ? "" : leftTitle;
        String right = rightText == null ? "" : rightText;

        if (title.isEmpty()) {
            System.out.println(margin() + theme.fg(Theme.BORDER, "╭" + Theme.repeat('─', innerWidth) + "╮"));
            return;
        }

        int titleWidth = Theme.displayWidth(title);
        int rightWidth = Theme.displayWidth(right);
        // 内宽 = "─ " + 标题 + " " + 填充 + [右侧 " " + right + " "] + "─"
        int fill = rightWidth == 0
                ? innerWidth - (2 + titleWidth + 1) - 1
                : innerWidth - (2 + titleWidth + 1) - (1 + rightWidth + 1) - 1;
        if (fill < 1) {
            // 标题过长：截断标题，优先保证边框闭合
            title = Theme.stripAnsi(title);
            int maxTitle = Math.max(4, innerWidth - 8 - rightWidth);
            title = Theme.truncate(title, maxTitle);
            titleWidth = Theme.displayWidth(title);
            fill = rightWidth == 0
                    ? innerWidth - (2 + titleWidth + 1) - 1
                    : innerWidth - (2 + titleWidth + 1) - (1 + rightWidth + 1) - 1;
            fill = Math.max(1, fill);
        }

        StringBuilder sb = new StringBuilder(margin());
        sb.append(theme.fg(Theme.BORDER, "╭─ "));
        sb.append(theme.fgBold(Theme.TEXT, title));
        sb.append(theme.fg(Theme.BORDER, " "));
        sb.append(theme.fg(Theme.BORDER, Theme.repeat('─', fill)));
        if (rightWidth > 0) {
            sb.append(theme.fg(Theme.BORDER, " "));
            sb.append(theme.fg(Theme.MUTED, right));
            sb.append(theme.fg(Theme.BORDER, " "));
        }
        sb.append(theme.fg(Theme.BORDER, "─╮"));
        System.out.println(sb);
    }

    /** 面板分隔线：{@code ├─ 分组名 ──────────┤}（分组名为主色加粗小标题） */
    public void panelDivider(String label) {
        if (label == null || label.trim().isEmpty()) {
            System.out.println(margin() + theme.fg(Theme.BORDER, "├" + Theme.repeat('─', innerWidth) + "┤"));
            return;
        }
        String text = label.trim();
        int fill = Math.max(1, innerWidth - (2 + Theme.displayWidth(text) + 1));
        StringBuilder sb = new StringBuilder(margin());
        sb.append(theme.fg(Theme.BORDER, "├─ "));
        sb.append(theme.fgBold(Theme.PRIMARY, text));
        sb.append(theme.fg(Theme.BORDER, " " + Theme.repeat('─', fill) + "┤"));
        System.out.println(sb);
    }

    /**
     * 面板内容行：{@code │ 内容 ... │}（内容可含 ANSI，按显示宽度补齐）。
     */
    public void panelLine(String content) {
        String text = content == null ? "" : content;
        int pad = Math.max(0, contentWidth - Theme.displayWidth(text));
        StringBuilder sb = new StringBuilder(margin());
        sb.append(theme.fg(Theme.BORDER, "│ "));
        sb.append(text);
        sb.append(Theme.repeat(' ', pad));
        sb.append(theme.fg(Theme.BORDER, " │"));
        System.out.println(sb);
    }

    /** 面板空行 */
    public void panelBlank() {
        panelLine("");
    }

    /** 面板底边：{@code ╰────────╯} */
    public void panelBottom() {
        System.out.println(margin() + theme.fg(Theme.BORDER, "╰" + Theme.repeat('─', innerWidth) + "╯"));
    }

    /**
     * 登录页品牌面板：RBAC 字符画 LOGO（真彩渐变）+ 中英文副标题，整体居中。
     */
    public void logoPanel() {
        panelTop(null, null);
        panelBlank();
        for (String logoLine : Banner.logoLines()) {
            String colored = theme.gradient(logoLine, Theme.PRIMARY, Theme.ACCENT);
            panelLine(Theme.center(colored, contentWidth));
        }
        panelBlank();
        panelLine(Theme.center(theme.fgBold(Theme.TEXT, Banner.subtitleCn()), contentWidth));
        panelLine(Theme.center(theme.fg(Theme.MUTED, Banner.subtitleEn()), contentWidth));
        panelBlank();
        panelBottom();
    }

    // ---------------- 语义化输出（徽标） ----------------

    /** 横幅（品牌 + 单行面板，兼容旧调用） */
    public void banner(String text) {
        panelTop("◆ " + text, null);
        panelBottom();
    }

    /** 分区标题：{@code ▌ 标题} */
    public void title(String text) {
        System.out.println();
        System.out.println(margin() + theme.fg(Theme.ACCENT, "▌") + " " + theme.fgBold(Theme.TEXT, text));
    }

    /** 成功（绿色 √） */
    public void success(String text) {
        System.out.println(margin() + theme.fgBold(Theme.SUCCESS, "√ ") + theme.fg(Theme.SUCCESS, text));
    }

    /** 失败/错误（红色 ×） */
    public void error(String text) {
        System.out.println(margin() + theme.fgBold(Theme.DANGER, "× ") + theme.fg(Theme.DANGER, text));
    }

    /** 警告/提示（黄色 !） */
    public void warn(String text) {
        System.out.println(margin() + theme.fgBold(Theme.WARN, "! ") + theme.fg(Theme.WARN, text));
    }

    /** 普通信息（灰色 ·） */
    public void info(String text) {
        System.out.println(margin() + theme.fg(Theme.MUTED, "· " + text));
    }

    /** 键值对行 */
    public void keyValue(String key, String value) {
        System.out.println(margin() + " " + theme.fg(Theme.MUTED, key + "：") + (value == null ? "-" : value));
    }

    /** 菜单项行（兼容旧调用） */
    public void menuLine(String key, String title) {
        System.out.println(margin() + "  " + theme.fgBold(Theme.PRIMARY, key) + ". " + title);
    }

    /** 统一返回体输出：成功绿色 / 失败红色 */
    public void printResult(Result<?> result) {
        if (result == null) {
            return;
        }
        if (result.isSuccess()) {
            success(result.getMessage());
        } else {
            error(result.getMessage());
        }
    }

    /**
     * 底部状态栏：左侧说明（可空）+ 右侧快捷键，整行与面板同宽。
     */
    public void statusBar(String left, String right) {
        String leftText = left == null || left.isEmpty() ? "" : "· " + left;
        String rightText = (right == null || right.isEmpty()) ? "" : "· " + right;
        int pad = Math.max(1, panelSpan - Theme.displayWidth(leftText) - Theme.displayWidth(rightText));
        System.out.println(margin() + (leftText.isEmpty() ? "" : theme.fg(Theme.MUTED, leftText))
                + Theme.repeat(' ', pad)
                + (rightText.isEmpty() ? "" : theme.fg(Theme.MUTED, rightText)));
    }

    /**
     * 输入提示文本：{@code » 提示语 }（供 ConsoleReader 原样打印）。
     */
    public String prompt(String label) {
        return margin() + theme.fgBold(Theme.PRIMARY, "» ") + theme.fg(Theme.MUTED, label + " ");
    }

    // ---------------- 表格 ----------------

    /**
     * 输出带边框的对齐表格：圆角外框 + 表头分隔线，中文按 2 列宽对齐。
     *
     * @param headers 表头
     * @param rows    数据行（每行长度应与表头一致；缺失列按空串处理）
     */
    public void table(String[] headers, List<String[]> rows) {
        if (headers == null || headers.length == 0) {
            return;
        }
        int[] widths = computeWidths(headers, rows);

        // 顶边
        StringBuilder top = new StringBuilder(margin());
        top.append(theme.fg(Theme.BORDER, "┌"));
        for (int i = 0; i < widths.length; i++) {
            top.append(theme.fg(Theme.BORDER, Theme.repeat('─', widths[i] + 2)));
            top.append(theme.fg(Theme.BORDER, i == widths.length - 1 ? "┐" : "┬"));
        }
        System.out.println(top);

        // 表头
        System.out.println(buildRow(headers, widths, true));

        // 表头分隔线
        StringBuilder sep = new StringBuilder(margin());
        sep.append(theme.fg(Theme.BORDER, "├"));
        for (int i = 0; i < widths.length; i++) {
            sep.append(theme.fg(Theme.BORDER, Theme.repeat('─', widths[i] + 2)));
            sep.append(theme.fg(Theme.BORDER, i == widths.length - 1 ? "┤" : "┼"));
        }
        System.out.println(sep);

        // 数据行
        if (rows != null) {
            for (String[] row : rows) {
                System.out.println(buildRow(row, widths, false));
            }
        }

        // 底边
        StringBuilder bottom = new StringBuilder(margin());
        bottom.append(theme.fg(Theme.BORDER, "└"));
        for (int i = 0; i < widths.length; i++) {
            bottom.append(theme.fg(Theme.BORDER, Theme.repeat('─', widths[i] + 2)));
            bottom.append(theme.fg(Theme.BORDER, i == widths.length - 1 ? "┘" : "┴"));
        }
        System.out.println(bottom);
    }

    /** 计算列宽：内容最长者为准，超过最大表宽时从最宽列开始压缩 */
    private int[] computeWidths(String[] headers, List<String[]> rows) {
        int[] widths = new int[headers.length];
        for (int i = 0; i < headers.length; i++) {
            widths[i] = Math.min(Theme.displayWidth(headers[i]), MAX_CELL_WIDTH);
        }
        if (rows != null) {
            for (String[] row : rows) {
                for (int i = 0; i < widths.length && i < row.length; i++) {
                    widths[i] = Math.max(widths[i], Math.min(Theme.displayWidth(row[i]), MAX_CELL_WIDTH));
                }
            }
        }
        // 总宽 = 3 + Σ(w+3)
        int total = 3 + headers.length * 3;
        for (int w : widths) {
            total += w;
        }
        while (total > tableMaxWidth) {
            int widest = 0;
            for (int i = 1; i < widths.length; i++) {
                if (widths[i] > widths[widest]) {
                    widest = i;
                }
            }
            if (widths[widest] <= 6) {
                break; // 已到最小列宽，无法继续压缩
            }
            widths[widest]--;
            total--;
        }
        return widths;
    }

    /** 构建一行（表头加粗；状态词着色） */
    private String buildRow(String[] cells, int[] widths, boolean header) {
        StringBuilder sb = new StringBuilder(margin());
        sb.append(theme.fg(Theme.BORDER, "│"));
        for (int i = 0; i < widths.length; i++) {
            String cell = i < cells.length && cells[i] != null ? cells[i] : "";
            String plain = Theme.padRight(Theme.truncate(cell, widths[i]), widths[i]);
            String styled;
            if (header) {
                styled = theme.fgBold(Theme.TEXT, plain);
            } else {
                styled = colorizeChip(plain, cell);
            }
            sb.append(" ").append(styled).append(" ");
            sb.append(theme.fg(Theme.BORDER, "│"));
        }
        return sb.toString();
    }

    /** 对"状态/结果"类单元格着色（仅当单元格内容完全等于特定词时；不改变显示宽度） */
    private String colorizeChip(String padded, String rawContent) {
        String content = rawContent == null ? "" : rawContent.trim();
        if ("启用".equals(content)) {
            return padded.replace("启用", theme.fg(Theme.SUCCESS, "启用"));
        }
        if ("禁用".equals(content)) {
            return padded.replace("禁用", theme.fg(Theme.MUTED, "禁用"));
        }
        if ("SUCCESS".equals(content)) {
            return padded.replace("SUCCESS", theme.fg(Theme.SUCCESS, "SUCCESS"));
        }
        if ("FAILURE".equals(content)) {
            return padded.replace("FAILURE", theme.fg(Theme.DANGER, "FAILURE"));
        }
        return padded;
    }

    // ---------------- 宽度工具（向后兼容的静态入口） ----------------

    /** 计算字符串显示宽度（ANSI 不算宽度，CJK 按 2 列） */
    public static int displayWidth(String s) {
        return Theme.displayWidth(s);
    }
}
