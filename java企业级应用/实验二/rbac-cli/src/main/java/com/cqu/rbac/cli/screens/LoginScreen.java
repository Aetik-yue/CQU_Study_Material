package com.cqu.rbac.cli.screens;

import com.cqu.rbac.cli.console.ConsolePrinter;
import com.cqu.rbac.cli.console.ConsoleReader;
import com.cqu.rbac.cli.console.InputClosedException;
import com.cqu.rbac.cli.console.Theme;
import com.cqu.rbac.cli.console.Transition;
import com.cqu.rbac.common.constants.Constants;
import com.cqu.rbac.common.exception.BusinessException;
import com.cqu.rbac.domain.dto.LoginDTO;
import com.cqu.rbac.domain.vo.LoginUser;
import com.cqu.rbac.support.ServiceLocator;

/**
 * 登录页（品牌首页）：字符画 LOGO + 系统信息 + 登录表单。
 * <p>登录成功/失败、账号锁定等均会由认证服务的审计切面自动记录。</p>
 */
public class LoginScreen extends AbstractScreen {

    public LoginScreen(ConsolePrinter printer, ConsoleReader reader, ServiceLocator locator) {
        super(printer, reader, locator);
    }

    /**
     * 展示登录页。
     *
     * @return true 表示登录成功
     */
    public boolean show() {
        String lastUsername = lastLoginUsername();
        for (int attempt = 1; attempt <= Constants.MAX_LOGIN_ATTEMPTS; attempt++) {
            render(attempt);

            String prompt = lastUsername == null ? "用户名" : "用户名（回车使用 " + lastUsername + "）";
            String username;
            try {
                username = reader.readString(printer.prompt(prompt));
            } catch (InputClosedException e) {
                return false; // 输入流结束（脚本模式）：安静退出
            }
            if ("q".equalsIgnoreCase(username)) {
                return false;
            }
            if (username.isEmpty()) {
                if (lastUsername == null) {
                    printer.warn("用户名不能为空");
                    reader.pause();
                    continue;
                }
                username = lastUsername;
            }

            String password = reader.readPassword(printer.prompt("密　码"));
            if (password.isEmpty()) {
                printer.warn("密码不能为空");
                reader.pause();
                continue;
            }

            try {
                LoginUser user = locator.authService().login(new LoginDTO(username, password));
                // 转场动画：交互式自动播放后直接进入主菜单（无需回车）；
                // ui.animation=false 关闭 / force 非交互式也播放（自检用）
                String animMode = locator.config().getString("ui.animation", "true").trim().toLowerCase();
                Transition.afterLogin(printer, !"false".equals(animMode), "force".equals(animMode), user);
                return true;
            } catch (BusinessException e) {
                printer.blankLine();
                printer.error(e.getMessage());
                printer.info("本会话已尝试 " + attempt + "/" + Constants.MAX_LOGIN_ATTEMPTS + " 次");
                reader.pause();
            }
        }
        printer.blankLine();
        printer.error("连续失败次数过多，程序退出");
        return false;
    }

    /** 上次成功登录的用户名（登录页回填；查询失败返回 null，不影响登录） */
    private String lastLoginUsername() {
        try {
            return locator.auditLogDao().findLastLoginUsername();
        } catch (Exception e) {
            return null;
        }
    }

    /** 渲染登录界面：品牌面板 + 系统信息 + 提示 */
    private void render(int attempt) {
        printer.clearScreen();
        printer.logoPanel();
        printer.blankLine();

        Theme theme = printer.theme();
        String leftPlain = "默认账号 admin / admin123";
        String rightPlain = "MySQL 8 · HikariCP · PBKDF2";
        int pad = printer.contentWidth() + 2 - Theme.displayWidth(leftPlain) - Theme.displayWidth(rightPlain);
        printer.line(printer.margin() + theme.fg(Theme.MUTED, leftPlain) + Theme.repeat(' ', Math.max(1, pad))
                + theme.fg(Theme.MUTED, rightPlain));

        if (attempt > 1) {
            printer.warn("登录失败，请重试（第 " + attempt + "/" + Constants.MAX_LOGIN_ATTEMPTS + " 次）");
        } else {
            printer.info("输入 q 可退出程序");
        }
        printer.blankLine();
    }
}
