# 基于RBAC的学生成绩管理Web系统

《Java企业级应用》实验三作品：**Java Web 单体应用**（非前后端分离、禁用 SpringBoot），
综合实验一业务模型（学生成绩管理）+ 实验二权限模型（RBAC）。

- 服务端：**Servlet / Filter / Listener** 原生技术 + 自研 JdbcTemplate + HikariCP + MySQL
- 页面：**JSP + JSTL + EL**（Model 2 MVC），前端 Bootstrap 5.3 + ECharts（全部本地化）
- 构建：Maven war 打包，独立 Tomcat 10.1 部署

## 一键跑通

```bat
:: 1. 启动 MySQL（本机便携版，root/root@3306）
tools\mysql-start.bat

:: 2. 构建 + 部署 + 启动 + 打开浏览器（首次自动建库建表+种子数据）
实验三\webgrade\run.bat

:: 3. 停止
实验三\webgrade\stop.bat
```

访问：<http://localhost:8080/webgrade/>

## 在其它环境部署（评阅用）

上面的 `run.bat` 依赖本仓库 `tools/` 下的便携版 Tomcat。若只有本项目源码，按以下步骤部署：

1. **准备环境**：JDK 21、Apache Tomcat 10.1+、MySQL 8.x（端口 3306）
2. **数据库**：无需手工建库建表——应用首次启动会自动创建 `webgrade_db`、执行幂等 DDL 并灌入演示种子数据；
   默认连接 `localhost:3306` / `root` / `root`，如与本机不同请修改 `src/main/resources/db.properties`
3. **构建**：在本目录执行 `mvn clean package`，产物为 `target/webgrade.war`
4. **部署**：把 `webgrade.war` 复制到 Tomcat 的 `webapps/` 目录，启动 Tomcat
5. **访问**：<http://localhost:8080/webgrade/>

> 注意：`build.bat` / `run.bat` / `stop.bat` 中的 `TOMCAT_HOME` 指向本机便携版路径，
> 换到其它环境请按上面手动步骤操作，或把脚本里的 `TOMCAT_HOME` 改成自己的 Tomcat 路径。

## 演示账号

| 账号 | 密码 | 角色 | 能看到什么 |
| --- | --- | --- | --- |
| admin | Admin@123 | 系统管理员 | 全部业务管理 + RBAC 五件套 + 审计 + 运行监控 |
| t001 | Teacher@123 | 教师（张伟） | 我的 3 个教学班：录成绩/发布/统计/导入/预警 |
| s001 | Student@123 | 学生（李明） | 选课大厅/退课、我的成绩+雷达图、站内通知 |

## 功能清单（23 项特色）

**主线**：登录（验证码+失败锁定）→ 权限驱动动态菜单 → 三级 RBAC 控制（菜单/URL/按钮+数据权限）→
学生/教师/课程/教学班/选课 CRUD → 成绩分阶段录入（策略模式加权 20/20/20/40，实验课自动 30/10/40/20）→
一键模拟生成 → 发布（事件驱动：通知+推送+预警三监听者）→ 统计直方图/雷达图/班级对比大屏 → CSV 异步导入（进度条）

**安全**：PBKDF2 密码、图形验证码、CSRF Token、接口限流（滑动窗口）、记住我（token 轮换）、
XSS 转义包装器、会话固定防护、越权审计留痕

**工程**：自研 JdbcTemplate 内置慢 SQL 监控（>100ms 环形缓冲）、HikariCP 连接池监控页（/admin/metrics）、
事件总线（单线程异步）、POI Excel 导出、深浅色主题切换

## 工程结构

```
webgrade/
├── pom.xml                    # war 打包（唯一第三方：HikariCP/MySQL/JSTL/Logback/POI）
├── build.bat / run.bat / stop.bat
├── sql/（打包进 war：resources/sql/schema.sql，幂等 15 条 DDL）
├── src/main/java/com/cqu/webgrade/
│   ├── config/    AppConstants · AppContext(单例) · UrlPermissionMap(URL→权限码权威表)
│   ├── listener/  AppContextListener(建池/建表/种子) · OnlineSessionListener(在线用户)
│   ├── filter/    Encoding → RateLimit → CsrfToken → Login(记住我) → Permission → Performance
│   ├── servlet/   auth/ 业务×5 成绩 统计 RBAC×6 通知 预警 监控 个人中心
│   ├── service/   User/Student/Teacher/Course/Class/Select/Score/Stats/Menu
│   ├── dao/       13 个 DAO → 自研 JdbcTemplate
│   ├── strategy/  ScorePolicy 策略族 + 工厂
│   ├── event/     EventBus(观察者) + 4 监听者 + 4 事件
│   ├── task/      TaskExecutor(异步导入) · CsvImportTask · ExcelExporter
│   ├── ws/        NotifyWebSocket(原生 Jakarta WebSocket) + 会话管理器
│   └── security/  PBKDF2 · RememberMe
└── src/main/webapp/
    ├── WEB-INF/web.xml       # Filter 链显式定序
    ├── WEB-INF/views/**      # 全部 JSP（防直接访问）
    └── static/               # bootstrap/echarts 本地化 + app.css/js
```

## 已知设计取舍

- 选课即 `biz_score` 草稿行（退课删除草稿行，已发布禁退）——合并实验一"选课/成绩"两条数据
- 权限变更后用户重新登录生效（会话持不可变快照 `LoginUser`，避免权限漂移）
- 演示账号密码硬编码于种子服务（教学演示用途，报告已论述）
