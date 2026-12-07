package com.cqu.webgrade.config;

import com.cqu.webgrade.dao.AuditLogDao;
import com.cqu.webgrade.dao.BizTaskDao;
import com.cqu.webgrade.dao.ClassDao;
import com.cqu.webgrade.dao.CourseDao;
import com.cqu.webgrade.dao.NotificationDao;
import com.cqu.webgrade.dao.PermissionDao;
import com.cqu.webgrade.dao.ResourceDao;
import com.cqu.webgrade.dao.RoleDao;
import com.cqu.webgrade.dao.ScoreDao;
import com.cqu.webgrade.dao.SelectDao;
import com.cqu.webgrade.dao.StudentDao;
import com.cqu.webgrade.dao.TeacherDao;
import com.cqu.webgrade.dao.UserDao;
import com.cqu.webgrade.event.EventBus;
import com.cqu.webgrade.jdbc.JdbcTemplate;
import com.cqu.webgrade.jdbc.SlowSqlRecorder;
import com.cqu.webgrade.security.PasswordEncoder;
import com.zaxxer.hikari.HikariDataSource;

import java.util.Properties;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 应用上下文（单例模式）。
 * <p>
 * 由 {@link com.cqu.webgrade.listener.AppContextListener} 在容器启动时初始化，
 * 持有连接池、JdbcTemplate、事件总线、任务线程池以及全部 Service 实例，
 * 全应用通过 {@link #get()} 访问；容器关闭时统一释放资源。
 */
public final class AppContext {

    private static final AtomicBoolean READY = new AtomicBoolean(false);
    private static volatile AppContext instance;

    /** 数据库配置（db.properties） */
    private Properties dbProps;
    /** HikariCP 连接池 */
    private HikariDataSource dataSource;
    /** 自研 JdbcTemplate（含慢 SQL 埋点） */
    private JdbcTemplate jdbc;
    /** 慢 SQL 环形缓冲记录器 */
    private SlowSqlRecorder slowSqlRecorder;
    /** 事件总线（观察者模式） */
    private EventBus eventBus;
    /** 异步导入任务线程池（固定 2 线程） */
    private ExecutorService taskPool;

    /** PBKDF2 密码编码器（单例） */
    private PasswordEncoder passwordEncoder;

    // ===== DAO（无状态，随上下文创建一次） =====
    private UserDao userDao;
    private RoleDao roleDao;
    private PermissionDao permissionDao;
    private ResourceDao resourceDao;
    private AuditLogDao auditLogDao;
    private BizTaskDao bizTaskDao;
    private StudentDao studentDao;
    private TeacherDao teacherDao;
    private CourseDao courseDao;
    private ClassDao classDao;
    private ScoreDao scoreDao;
    private SelectDao selectDao;
    private NotificationDao notificationDao;

    private AppContext() {}

    /** 获取单例（未初始化时抛错，由 fail-soft 流程兜底） */
    public static AppContext get() {
        AppContext ctx = instance;
        if (ctx == null) {
            throw new IllegalStateException("AppContext 尚未初始化（数据库未连接或应用启动失败）");
        }
        return ctx;
    }

    /** 应用是否就绪（连接池已建立） */
    public static boolean isReady() {
        return READY.get();
    }

    /**
     * 初始化上下文：建连接池 → 建 JdbcTemplate → 建事件总线/线程池 → 建 DAO。
     * 仅由 AppContextListener 在启动时调用一次。
     */
    public static void init(Properties dbProps) {
        synchronized (AppContext.class) {
            if (instance != null) {
                return;
            }
            AppContext ctx = new AppContext();
            ctx.dbProps = dbProps;
            ctx.slowSqlRecorder = new SlowSqlRecorder(100);
            ctx.dataSource = buildDataSource(dbProps);
            ctx.jdbc = new JdbcTemplate(ctx.dataSource, ctx.slowSqlRecorder,
                    Long.parseLong(dbProps.getProperty("sql.slow.threshold.ms", "100")));
            ctx.eventBus = EventBus.getInstance();
            ctx.taskPool = Executors.newFixedThreadPool(2, r -> {
                Thread t = new Thread(r, "task-worker-" + r.hashCode());
                t.setDaemon(true);
                return t;
            });
            ctx.passwordEncoder = new PasswordEncoder();
            ctx.initDaos();
            instance = ctx;
            READY.set(true);
        }
    }

    /** 销毁上下文：先停任务池，再关连接池（顺序保证在途任务先结束） */
    public static synchronized void shutdown() {
        AppContext ctx = instance;
        if (ctx == null) {
            return;
        }
        READY.set(false);
        try {
            if (ctx.taskPool != null) {
                ctx.taskPool.shutdownNow();
            }
        } finally {
            if (ctx.dataSource != null) {
                ctx.dataSource.close();
            }
        }
        instance = null;
    }

    /** 根据配置构建 HikariCP 连接池 */
    private static HikariDataSource buildDataSource(Properties p) {
        HikariDataSource ds = new HikariDataSource();
        // 显式指定驱动类：Tomcat 的 DriverManager SPI 看不到 war 内驱动，必须类加载直连
        ds.setDriverClassName(p.getProperty("jdbc.driver", "com.mysql.cj.jdbc.Driver"));
        ds.setJdbcUrl(p.getProperty("jdbc.url"));
        ds.setUsername(p.getProperty("jdbc.username"));
        ds.setPassword(p.getProperty("jdbc.password"));
        ds.setMaximumPoolSize(Integer.parseInt(p.getProperty("pool.maximumPoolSize", "10")));
        ds.setMinimumIdle(Integer.parseInt(p.getProperty("pool.minimumIdle", "2")));
        ds.setConnectionTimeout(Integer.parseInt(p.getProperty("pool.connectionTimeout", "10000")));
        ds.setPoolName("webgrade-pool");
        return ds;
    }

    /** 创建全部 DAO（无状态单实例） */
    private void initDaos() {
        userDao = new UserDao(jdbc);
        roleDao = new RoleDao(jdbc);
        permissionDao = new PermissionDao(jdbc);
        resourceDao = new ResourceDao(jdbc);
        auditLogDao = new AuditLogDao(jdbc);
        bizTaskDao = new BizTaskDao(jdbc);
        studentDao = new StudentDao(jdbc);
        teacherDao = new TeacherDao(jdbc);
        courseDao = new CourseDao(jdbc);
        classDao = new ClassDao(jdbc);
        scoreDao = new ScoreDao(jdbc);
        selectDao = new SelectDao(jdbc);
        notificationDao = new NotificationDao(jdbc);
    }

    // ===== getter =====
    public Properties dbProps() { return dbProps; }
    public HikariDataSource dataSource() { return dataSource; }
    public JdbcTemplate jdbc() { return jdbc; }
    public SlowSqlRecorder slowSqlRecorder() { return slowSqlRecorder; }
    public EventBus eventBus() { return eventBus; }
    public ExecutorService taskPool() { return taskPool; }
    public PasswordEncoder passwordEncoder() { return passwordEncoder; }

    public UserDao userDao() { return userDao; }
    public RoleDao roleDao() { return roleDao; }
    public PermissionDao permissionDao() { return permissionDao; }
    public ResourceDao resourceDao() { return resourceDao; }
    public AuditLogDao auditLogDao() { return auditLogDao; }
    public BizTaskDao bizTaskDao() { return bizTaskDao; }
    public StudentDao studentDao() { return studentDao; }
    public TeacherDao teacherDao() { return teacherDao; }
    public CourseDao courseDao() { return courseDao; }
    public ClassDao classDao() { return classDao; }
    public ScoreDao scoreDao() { return scoreDao; }
    public SelectDao selectDao() { return selectDao; }
    public NotificationDao notificationDao() { return notificationDao; }
}
