package com.cqu.rbac.cli.menu;

import com.cqu.rbac.cli.console.BackSignal;
import com.cqu.rbac.cli.console.CancelSignal;
import com.cqu.rbac.cli.console.ConsolePrinter;
import com.cqu.rbac.cli.console.ConsoleReader;
import com.cqu.rbac.cli.console.InputClosedException;
import com.cqu.rbac.cli.console.QuitSignal;
import com.cqu.rbac.cli.console.ReloginSignal;
import com.cqu.rbac.cli.console.Theme;
import com.cqu.rbac.cli.session.SessionManager;
import com.cqu.rbac.common.constants.Constants;
import com.cqu.rbac.common.exception.BusinessException;
import com.cqu.rbac.common.exception.GlobalExceptionHandler;
import com.cqu.rbac.domain.vo.LoginUser;

import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * 菜单引擎：负责渲染菜单、读取选项、调度命令、处理返回/退出与异常。
 * <p>视觉结构（自顶向下）：品牌标题面板 → 当前用户行 → 动态副标题（可选）→ 分组菜单（双列，分组间留空行）
 * → 状态栏（仅子菜单）→ 输入提示。整屏在交互式终端上水平居中（由打印器统一控制左边距）。</p>
 * <p>约定：b 返回上级，q 退出整个程序，主菜单 9 切换账号；非法输入提示后重新输入，绝不崩溃；
 * 业务异常统一转为语义色提示（不打印堆栈）。</p>
 */
public class MenuEngine {

    /** 上次登录时间展示格式 */
    private static final DateTimeFormatter LAST_LOGIN_FORMAT = DateTimeFormatter.ofPattern("MM-dd HH:mm");

    /** 页脚动态分区的标题（如主菜单的"最近动态"） */
    private static final String FOOTER_TITLE = "最 近 动 态";

    /** 单次菜单调度的结果 */
    private enum Outcome {
        /** 继续留在当前菜单 */
        CONTINUE,
        /** 退出整个程序 */
        QUIT,
        /** 返回上一级菜单（动作请求，或用户输入 b / 0） */
        BACK
    }

    private final ConsolePrinter printer;
    private final ConsoleReader reader;
    private final SessionManager sessionManager;

    /** 面包屑导航（支持多级菜单嵌套） */
    private final Deque<String> breadcrumb = new ArrayDeque<>();

    /** 全局退出标记：置位后所有嵌套的菜单循环逐层退出 */
    private boolean quitProgram = false;

    /** 切换账号标记：与退出标记同时置位时，主流程回到登录页而非关闭程序 */
    private boolean reloginRequested = false;

    public MenuEngine(ConsolePrinter printer, ConsoleReader reader, SessionManager sessionManager) {
        this.printer = printer;
        this.reader = reader;
        this.sessionManager = sessionManager;
    }

    /** 是否已请求退出程序 */
    public boolean isQuitProgram() {
        return quitProgram;
    }

    /** 是否请求切换账号（与退出标记联合判断） */
    public boolean isReloginRequested() {
        return reloginRequested;
    }

    /** 重置导航状态（切换账号回到登录页前调用） */
    public void resetForRelogin() {
        quitProgram = false;
        reloginRequested = false;
    }

    /**
     * 运行一个菜单（阻塞直至返回/退出）。
     */
    public void run(Menu menu) {
        breadcrumb.addLast(menu.getTitle());
        try {
            while (!quitProgram) {
                render(menu);

                String key = readKey();
                if (key == null || key.isEmpty()) {
                    continue;
                }
                if ("?".equals(key)) {
                    printHelp(menu);
                    reader.pause();
                    continue;
                }
                if ("b".equalsIgnoreCase(key) || "0".equals(key) && menu.find("0") == null) {
                    return;
                }
                if ("q".equalsIgnoreCase(key)) {
                    quitProgram = true;
                    return;
                }

                MenuItem item = menu.find(key);
                if (item == null) {
                    printer.warn("无效选项 [" + key + "]，请重新输入");
                    reader.pause();
                    continue;
                }

                if (item.isBack()) {
                    return;
                }
                Outcome outcome = dispatch(item);
                if (outcome == Outcome.QUIT) {
                    quitProgram = true;
                    return;
                }
                if (outcome == Outcome.BACK) {
                    return;
                }
                if (!quitProgram) {
                    reader.pause();
                }
            }
        } finally {
            breadcrumb.removeLast();
        }
    }

    /**
     * 执行菜单项。
     */
    private Outcome dispatch(MenuItem item) {
        try {
            if (item.getAction() != null) {
                item.getAction().run();
            }
            if (item.isExit()) {
                return Outcome.QUIT;
            }
        } catch (QuitSignal e) {
            return Outcome.QUIT;
        } catch (ReloginSignal e) {
            // 切换账号：置位标记并逐层退出菜单栈，主流程回到登录页
            reloginRequested = true;
            quitProgram = true;
            return Outcome.QUIT;
        } catch (BackSignal e) {
            // 动作主动结束当前层级（如删除对象后关闭工作台）
            return Outcome.BACK;
        } catch (CancelSignal e) {
            printer.warn("操作已取消");
        } catch (InputClosedException e) {
            // 输入流结束（脚本结束）：安静退出
            return Outcome.QUIT;
        } catch (BusinessException e) {
            // 认证类异常用红色（权限拒绝），普通业务规则用黄色提示
            if (e instanceof com.cqu.rbac.common.exception.AuthException) {
                printer.error(e.getMessage());
            } else {
                printer.warn(e.getMessage());
            }
        } catch (Exception e) {
            // 未预期异常：记日志 + 友好提示，不打印堆栈
            printer.error(GlobalExceptionHandler.handle(e));
        }
        return Outcome.CONTINUE;
    }

    /** 读取选项编号（捕获 EOF） */
    private String readKey() {
        try {
            return reader.readString(printer.prompt("请输入选项编号："));
        } catch (InputClosedException e) {
            quitProgram = true;
            return null;
        }
    }

    // ---------------- 渲染 ----------------

    /** 渲染菜单：品牌面板 + 用户行 + 动态副标题 + 分组菜单 + 页脚动态分区 + 状态栏 */
    private void render(Menu menu) {
        printer.clearScreen();
        printer.panelTop("◆ " + Constants.APP_NAME, String.join(" / ", breadcrumb));

        LoginUser user = sessionManager.getLoginUserOrNull();
        if (user != null) {
            printer.panelLine(userLine(user));
        }

        String subtitle = menu.getSubtitle();
        if (subtitle != null && !subtitle.isEmpty()) {
            for (String line : subtitle.split("\n")) {
                printer.panelLine(" " + Theme.truncate(line, printer.contentWidth() - 2) + " ");
            }
        }

        renderItems(menu);

        List<String> footer = menu.getFooter();
        if (footer != null && !footer.isEmpty()) {
            printer.panelBlank();
            printer.panelDivider(FOOTER_TITLE);
            for (String line : footer) {
                printer.panelLine(" " + Theme.truncate(line, printer.contentWidth() - 2) + " ");
            }
        }

        printer.panelBottom();

        if (breadcrumb.size() > 1) {
            printer.statusBar("输入编号执行操作", "b 返回上级 · q 退出程序 · ? 帮助");
        } else {
            printer.statusBar("", "q 退出程序 · ? 帮助");
        }
        printer.blankLine();
    }

    /** 当前菜单的帮助面板：按键 → 功能对照表 + 快捷键说明 */
    private void printHelp(Menu menu) {
        printer.title("帮助 · " + menu.getTitle());
        List<String[]> rows = new java.util.ArrayList<>();
        for (MenuItem item : menu.getItems()) {
            if (!item.isSection()) {
                rows.add(new String[]{item.getKey(), item.getTitle() + (item.isExit() ? "（退出程序）" : "")});
            }
        }
        rows.add(new String[]{"b", "返回上级菜单"});
        rows.add(new String[]{"q", "退出整个程序"});
        rows.add(new String[]{"?", "显示本页帮助"});
        printer.table(new String[]{"按键", "功能"}, rows);
        printer.info("提示：直接输入编号回车执行；非法输入会被提示后重新输入");
    }

    /** 当前用户行（左：在线状态+用户+角色；右：版本+上次登录时间） */
    private String userLine(LoginUser user) {
        Theme theme = printer.theme();
        String rightPlain = "v" + Constants.APP_VERSION + " · " + lastLoginText(user);
        String leftPlain = "● " + user.getUsername() + "（" + user.roleNamesText() + "）";

        String leftStyled = theme.fg(Theme.SUCCESS, "●") + " "
                + theme.fgBold(Theme.TEXT, user.getUsername())
                + theme.fg(Theme.MUTED, "（" + user.roleNamesText() + "）");
        String rightStyled = theme.fg(Theme.MUTED, rightPlain);

        int pad = printer.contentWidth() - 2
                - Theme.displayWidth(leftPlain) - Theme.displayWidth(rightPlain);
        if (pad < 1) {
            pad = 1;
        }
        return " " + leftStyled + Theme.repeat(' ', pad) + rightStyled + " ";
    }

    /** 上次登录时间文案（无记录 = 首次登录） */
    private String lastLoginText(LoginUser user) {
        return user.getLastLoginAt() == null
                ? "首次登录"
                : "上次登录 " + user.getLastLoginAt().format(LAST_LOGIN_FORMAT);
    }

    /** 渲染菜单项：按分组标题切分；条目较少且宽度允许时使用双列布局 */
    private void renderItems(Menu menu) {
        int maxCell = 0;
        for (MenuItem item : menu.getItems()) {
            if (!item.isSection()) {
                maxCell = Math.max(maxCell, cellWidth(item));
            }
        }
        maxCell += 2; // 两列之间的间距
        boolean twoColumns = maxCell * 2 <= printer.contentWidth() - 2;

        List<MenuItem> buffer = new ArrayList<>();
        for (MenuItem item : menu.getItems()) {
            if (item.isSection()) {
                flushRows(buffer, maxCell, twoColumns);
                buffer.clear();
                printer.panelBlank();
                printer.panelDivider(item.getTitle());
            } else {
                buffer.add(item);
            }
        }
        flushRows(buffer, maxCell, twoColumns);
    }

    /** 按每行 1/2 个条目输出 */
    private void flushRows(List<MenuItem> items, int cellWidth, boolean twoColumns) {
        int perRow = twoColumns ? 2 : 1;
        for (int i = 0; i < items.size(); i += perRow) {
            StringBuilder content = new StringBuilder(" ");
            for (int col = 0; col < perRow; col++) {
                if (i + col < items.size()) {
                    content.append(cell(items.get(i + col), cellWidth));
                } else {
                    content.append(Theme.repeat(' ', cellWidth));
                }
            }
            printer.panelLine(content.toString());
        }
    }

    /** 单个菜单条目的显示宽度（不含 ANSI）：编号徽章 " n "（3 列）+ 间隔（1 列）+ 标题 */
    private int cellWidth(MenuItem item) {
        return 4 + Theme.displayWidth(item.getTitle());
    }

    /** 单个菜单条目：反色编号徽章 + 标题；返回/退出项使用次要色徽章 */
    private String cell(MenuItem item, int width) {
        Theme theme = printer.theme();
        boolean secondary = item.isBack() || item.isExit();
        String badge = theme.badge(secondary ? Theme.BORDER : Theme.PRIMARY,
                secondary ? Theme.TEXT : Theme.BADGE_TEXT, " " + item.getKey() + " ");
        String styled = badge + " " + theme.fg(secondary ? Theme.MUTED : Theme.TEXT, item.getTitle());
        int pad = width - cellWidth(item);
        return pad <= 0 ? styled : styled + Theme.repeat(' ', pad);
    }
}
