package com.cqu.rbac.cli.console;

/**
 * 重新登录信号：「切换账号」动作完成注销后抛出，
 * 由菜单引擎捕获置位标记并逐层退出菜单栈，主流程回到登录页（不关闭程序）。
 */
public class ReloginSignal extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ReloginSignal() {
        super("用户请求切换账号");
    }
}
