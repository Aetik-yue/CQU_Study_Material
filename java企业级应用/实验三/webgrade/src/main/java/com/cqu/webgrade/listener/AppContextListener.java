package com.cqu.webgrade.listener;

import com.cqu.webgrade.config.AppContext;
import com.cqu.webgrade.event.AuditEvent;
import com.cqu.webgrade.event.AuditListener;
import com.cqu.webgrade.event.EventBus;
import com.cqu.webgrade.init.DataInitService;
import com.cqu.webgrade.util.Resources;
import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * 应用上下文监听器（ServletContextListener，Listener 技术落点之一）。
 * <p>
 * 启动：读配置 → 建连接池/上下文 → 幂等建表 → 种子数据 → 注册事件监听者。
 * 关闭：停事件总线 → 停任务池 → 关连接池（顺序保证在途任务完成）。
 * 数据库不可用时 fail-soft：记录错误标记，由 LoginFilter 引导到友好提示页。
 */
@WebListener
public class AppContextListener implements ServletContextListener {

    private static final Logger log = LoggerFactory.getLogger(AppContextListener.class);

    @Override
    public void contextInitialized(ServletContextEvent sce) {
        log.info("========== webgrade 应用启动 ==========");
        try {
            var props = Resources.readProperties("db.properties");
            AppContext.init(props);
            log.info("HikariCP 连接池就绪: {}", props.getProperty("jdbc.url").replaceAll("\\?.*", ""));

            executeSchema();
            syncMenuIcons();
            new DataInitService().initIfEmpty();

            // 注册事件监听者（观察者模式）：审计 + 站内通知 + 预警重算 + WebSocket 推送
            EventBus bus = AppContext.get().eventBus();
            bus.register(new com.cqu.webgrade.event.AuditListener(AppContext.get().auditLogDao()));
            bus.register(new com.cqu.webgrade.event.NotificationListener());
            bus.register(new com.cqu.webgrade.event.WarningListener());
            bus.register(new com.cqu.webgrade.event.NotifyPushListener());

            sce.getServletContext().setAttribute("APP_READY", Boolean.TRUE);
            log.info("========== webgrade 就绪 ==========");
        } catch (Exception e) {
            log.error("应用初始化失败（数据库未启动？请先运行 tools/mysql-start.bat）", e);
            sce.getServletContext().setAttribute("APP_READY", Boolean.FALSE);
            sce.getServletContext().setAttribute("APP_ERROR", e.getMessage());
        }
    }

    /** 执行 classpath 中的幂等建表脚本 */
    private void executeSchema() {
        String script = Resources.readText("sql/schema.sql");
        List<String> statements = Resources.splitSqlScript(script);
        for (String sql : statements) {
            AppContext.get().jdbc().update(sql);
        }
        log.info("schema.sql 执行完成，共 {} 条语句", statements.size());
    }

    /** 菜单图标幂等同步（Tabler Icons）：仅更新占位符/空图标，老库升级生效 */
    private void syncMenuIcons() {
        int fixed = 0;
        for (var en : com.cqu.webgrade.init.MenuIcons.all().entrySet()) {
            fixed += AppContext.get().jdbc().update(
                    "UPDATE sys_permission SET icon=? WHERE permission_code=? AND (icon IS NULL OR icon IN ('#','*',''))",
                    en.getValue(), en.getKey());
        }
        if (fixed > 0) {
            log.info("菜单图标同步完成，更新 {} 条", fixed);
        }
    }

    @Override
    public void contextDestroyed(ServletContextEvent sce) {
        log.info("========== webgrade 应用关闭 ==========");
        try {
            AppContext.get().eventBus().shutdown();
        } catch (Exception ignore) {
            // 上下文可能未初始化
        }
        AppContext.shutdown();
    }
}
