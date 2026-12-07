# 基于RBAC的学生成绩管理Web系统 - 详细实现规范（Implement）

> 本文档是施工级实现指南：所有类、页面、SQL、脚本必须严格按照本文档实现。
> 配套方案见 [plan.md](plan.md)；阶段编号 M0-M8 与 plan §9 一一对应。
> 代码根包：`com.cqu.webgrade`；部署上下文：`/webgrade`；数据库：`webgrade_db`。

---

## 0. 全局约定

1. **编码**：所有源码/页面/SQL/资源 UTF-8；`pom.xml` 显式 `sourceEncoding=UTF-8`。
2. **bat 脚本**：内容纯 ASCII + CRLF 行尾（历史坑：UTF-8 中文内容会炸），注释用英文。
3. **Java 语法**：`maven.compiler.release=17`；不使用任何 Spring 组件。
4. **命名**：
   - 权限码 `模块:操作`（如 `score:edit`）；角色码 `ROLE_ADMIN/ROLE_TEACHER/ROLE_STUDENT`；
   - Servlet 路径 `/<module>`，action 参数名固定 `act`；
   - 视图路径 `/WEB-INF/views/<module>/<page>.jsp`。
5. **错误处理**：Service 抛 `BizException(code,message)`；BaseServlet 统一捕获——AJAX 请求返回 JSON `{ok:false,msg}`，普通请求 setAttribute 后 forward 到错误片段/原页；`web.xml` 配 403/404/500 友好页。
6. **时间**：统一 `LocalDateTime`，JSP 展示用工具类 `DateTimeUtil.fmt()`；MySQL `DATETIME(6)` 可选。
7. **日志**：SLF4J；审计走 EventBus（异步），运行日志走 Logback（`logs/webgrade.log`，滚动）。
8. **每个类/方法必须有中文 Javadoc**（提交 zip 要求带注释）。
9. **CSRF**：所有写操作 POST 必须带 `_csrf`（表单 hidden 或 header `X-CSRF-Token`），由 BaseServlet/JSP 模板统一注入——开发期就带上，避免返工。
10. **新表命名**：沿用 `sys_`（平台）/ `biz_`（业务）前缀；新增 `sys_notification`、`sys_remember_me`。
11. **优先级纪律**：每个创新点标了 P0/P1/P2——P0 完成前不动 P2；砍单时从 P2 往上砍，报告特色章节按实际完成情况写。

---

## M0 环境与工程骨架

### M0.1 安装 Tomcat 10.1

1. 下载 `apache-tomcat-10.1.x Windows 64-bit zip`（10.1 系最新稳定版），解压到：
   `E:\严浩睿的珍藏学习资料\java企业级应用\tools\apache-tomcat-10.1.x`。
2. 校验：`%CATALINA_HOME%\bin\catalina.bat version`（JAVA_HOME=Zulu 21 即可）。
3. `conf/server.xml`：保持 8080；Connector 无需改 URIEncoding（Tomcat 10 默认 UTF-8）。

### M0.2 pom.xml（全文）

```xml
<groupId>com.cqu</groupId>
<artifactId>webgrade</artifactId>
<version>1.0.0</version>
<packaging>war</packaging>
<properties>
  <maven.compiler.release>17</maven.compiler.release>
  <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
  <tomcat.home>${project.basedir}/../tools/apache-tomcat-10.1.x</tomcat.home>
</properties>
<dependencies>
  <!-- Servlet/JSP/JSTL：编译期用，运行期由 Tomcat 提供 -->
  <dependency>jakarta.servlet:jakarta.servlet-api:6.0.0 (provided)</dependency>
  <dependency>org.glassfish.web:jakarta.servlet.jsp.jstl:3.0.1</dependency>
  <dependency>jakarta.servlet.jsp.jstl:jakarta.servlet.jsp.jstl-api:3.0.0</dependency>
  <!-- DB -->
  <dependency>com.mysql:mysql-connector-j:8.4.0</dependency>
  <dependency>com.zaxxer:HikariCP:5.1.0</dependency>
  <!-- 日志 -->
  <dependency>org.slf4j:slf4j-api:2.0.13</dependency>
  <dependency>ch.qos.logback:logback-classic:1.5.6</dependency>
  <!-- Excel 导出（P1，唯一新增第三方 jar） -->
  <dependency>org.apache.poi:poi-ooxml:5.2.5</dependency>
</dependencies>
<build>
  <finalName>webgrade</finalName>
  <plugins>
    maven-compiler-plugin 3.13.0 (encoding UTF-8, parameters true)
    maven-war-plugin 3.4.0 (默认配置即可)
  </plugins>
</build>
```

### M0.3 web.xml（全文骨架）

**Filter 必须在 web.xml 声明以固定顺序（注解顺序不可控）：**

```xml
<web-app xmlns="https://jakarta.ee/xml/ns/jakartaee" version="6.0">
  <listener>com.cqu.webgrade.listener.AppContextListener</listener>   <!-- @WebListener 亦可 -->
  <listener>com.cqu.webgrade.listener.OnlineSessionListener</listener>

  <filter> EncodingFilter    url-pattern /*  </filter>
  <filter> RateLimitFilter   url-pattern /*  init-param: loginLimit=10/min, globalLimit=300/min (P1)</filter>
  <filter> CsrfTokenFilter   url-pattern /*  init-param: safeMethods=GET,HEAD,OPTIONS</filter>
  <filter> LoginFilter       url-pattern /*  init-param: publicPaths=/login,/captcha,/static,/error</filter>
  <filter> PermissionFilter  url-pattern /*  init-param: loginPath=/login,403Path=/error/403</filter>
  <filter> PerformanceFilter url-pattern /*  (排除 /static) </filter>
  <!-- 顺序：Encoding → RateLimit → CSRF → Login → Permission → Performance -->
  <error-page> 403→/WEB-INF/views/error/403.jsp；429→/error/429.jsp；404、500 同理 </error-page>
  <session-config><session-timeout>30</session-timeout></session-config>
  <welcome-file-list>/login 不可用 → 用 index.jsp 重定向 /dashboard</welcome-file-list>
</web-app>
```

Servlet 一律用 `@WebServlet` 注解注册（顺序无关），`@WebListener` 注册两个 Listener。

### M0.4 三个脚本（tools 目录已有 mysql-start.bat 先跑）

| 脚本 | 逻辑 |
| --- | --- |
| build.bat | `call mvn -q -DskipTests package` → 拷 `target\webgrade.war` 到 `%TOMCAT_HOME%\webapps\`，打印 BUILD OK |
| run.bat | 先 build；若 `webapps\webgrade` 目录存在则删除（清旧部署）；检测 8080 占用则先 stop；`call %TOMCAT_HOME%\bin\catalina.bat start`；`start http://localhost:8080/webgrade/` |
| stop.bat | `call catalina.bat stop`；3 秒后仍占用 8080 则 `taskkill /F /IM java.exe`（提示确认） |

`TOMCAT_HOME` 由脚本内 `set` 指向 tools 下目录，不依赖系统环境变量。

### M0.5 骨架文件

- `AppConstants.java`：常量（session 键 `currentUser`、默认分页 10、权重默认值等）。
- `db.properties`（resources）：`jdbcUrl=jdbc:mysql://127.0.0.1:3306/webgrade_db?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true`、用户名密码、池参数（5-10 连接）。
- `logback.xml`：console + 滚动文件，`com.cqu.webgrade` DEBUG，其余 INFO。
- 空首页 `/` → `index.jsp` 内 `response.sendRedirect("login")`。
- **验收**：`build.bat` 产出 `target/webgrade.war`；`run.bat` 后浏览器见登录占位页；`stop.bat` 干净停机。

---

## M1 基础设施（连接池 / JdbcTemplate / Listener / 建表）

### M1.1 AppContextListener（ServletContextListener，核心）

```java
@WebListener
public class AppContextListener implements ServletContextListener {
  contextInitialized: ① 加载 db.properties → 建 HikariDataSource（单例存 AppContext）
                      ② 执行 schema.sql（幂等 DDL，逐条 Statement）
                      ③ 若 sys_user 空表 → 执行 data.sql 种子数据
                      ④ 启动 AuditWorker 单线程 Executor、TaskExecutor 线程池(2)
                      ⑤ 初始化 PasswordEncoder/PermissionChecker 等单例
  contextDestroyed:   顺序关闭 TaskExecutor → AuditWorker → HikariDataSource
}
```

- `AppContext`（单例）：持有 `HikariDataSource`、`JdbcTemplate`、`EventBus`、`TaskExecutor`、`ServiceFactory`；提供静态 `get()`。
- 建表 SQL 从 **classpath** 读取（打包进 war，部署即初始化，换机器零配置）；解析 `--` 注释按 `;` 拆分逐条执行。
- 连接失败：日志 error + `ServletContextAttribute("appReady", false)`，Filter 层拦下所有请求转发"请先启动 MySQL"错误页。

### M1.2 JdbcTemplate（自实验二 `com.cqu.rbac.jdbc` 迁移，改包名）

原样迁移：`JdbcTemplate`、`RowMapper<T>`、`PreparedStatementSetter`、`TransactionTemplate`、`KeyHolder`。对外方法：

```java
<T> List<T> query(String sql, RowMapper<T> rm, Object... args)
<T> T queryOne(String sql, RowMapper<T> rm, Object... args)          // 无结果返回 null
long insert(String sql, Object... args)                              // 返回自增主键
int update(String sql, Object... args)
```

**慢 SQL 埋点（P0，与迁移同步实现）**：每个执行方法计时，>100ms 记 `log.warn` 并写入 `SlowSqlRecorder`（单例，`ArrayDeque` 定容 100 的环形缓冲：sql 截断 200 字符/耗时/时间/参数个数，`synchronized` 入队）——M7 监控页读取展示。

### M1.3 sql/schema.sql（幂等 DDL）

**RBAC 七表**：与实验二 `sql/schema.sql` 完全一致，仅 `client` 列注释改为 `WEB/CLI`。加列不需修改（沿用原结构）。

**业务六表（新增，全部 `CREATE TABLE IF NOT EXISTS`）：**

```sql
biz_student(id PK AI, sno VARCHAR(20) UNIQUE NOT NULL, name VARCHAR(50) NOT NULL,
  gender VARCHAR(4), major VARCHAR(50), admin_class VARCHAR(50), phone VARCHAR(20),
  status TINYINT DEFAULT 1, user_id BIGINT NULL, create_time, update_time)
biz_teacher(id PK AI, tno VARCHAR(20) UNIQUE NOT NULL, name VARCHAR(50) NOT NULL,
  title VARCHAR(50), dept VARCHAR(50), user_id BIGINT NULL, status, create_time, update_time)
biz_course(id PK AI, course_no VARCHAR(20) UNIQUE NOT NULL, course_name VARCHAR(80) NOT NULL,
  credit DECIMAL(3,1), hours INT, course_type VARCHAR(10) /*必修/选修/实验*/,
  status, create_time, update_time)
biz_class(id PK AI, class_no VARCHAR(30) UNIQUE NOT NULL, class_name VARCHAR(80),
  course_id BIGINT NOT NULL, teacher_id BIGINT NOT NULL, term VARCHAR(20),
  capacity INT DEFAULT 60, status, create_time, update_time)
biz_score(id PK AI, student_id BIGINT NOT NULL, class_id BIGINT NOT NULL,
  ordinary DECIMAL(5,1) NULL, mid DECIMAL(5,1) NULL, experiment DECIMAL(5,1) NULL,
  final_exam DECIMAL(5,1) NULL, total DECIMAL(5,1) NULL, grade_level CHAR(2) NULL,
  status TINYINT DEFAULT 0 /*0草稿1已发布*/, publish_time DATETIME NULL,
  ordinary_time/mid_time/experiment_time/final_time DATETIME NULL,
  UNIQUE KEY uk_stu_class(student_id, class_id))
biz_task(id PK AI, task_type VARCHAR(30), task_name VARCHAR(100),
  status VARCHAR(10) DEFAULT 'PENDING' /*PENDING/RUNNING/SUCCESS/FAILED*/,
  progress INT DEFAULT 0, total_rows INT DEFAULT 0, ok_rows INT DEFAULT 0,
  fail_rows INT DEFAULT 0, result_msg VARCHAR(500), creator VARCHAR(50),
  create_time, finish_time DATETIME NULL)
```

索引：`biz_score(class_id)`、`biz_score(student_id)`、`biz_class(teacher_id)`、`biz_task(status)`。

**创新点两张新增表：**

```sql
sys_notification(id PK AI, user_id BIGINT NOT NULL, title VARCHAR(100) NOT NULL,
  content VARCHAR(500), notify_type VARCHAR(10) DEFAULT 'INFO' /*INFO/WARN/SUCCESS*/,
  biz_type VARCHAR(30) /*SCORE_PUBLISH/TASK_FINISH/WARNING*/, biz_id BIGINT NULL,
  is_read TINYINT DEFAULT 0, create_time DATETIME NOT NULL, KEY idx_user_read(user_id, is_read))
sys_remember_me(id PK AI, token_hash CHAR(64) NOT NULL UNIQUE /*SHA-256(token)*/,
  user_id BIGINT NOT NULL, expires_at DATETIME NOT NULL, create_time DATETIME NOT NULL)
```

### M1.4 sql/data.sql（种子数据，仅当 sys_user 为空时执行）

- 账号（PBKDF2 哈希在程序里算，data.sql 只给明文占位 → **由 InitService 在步骤③程序化插入**，PBKDF2 无法写死在 SQL）：admin/Admin@123、t001/Teacher@123、s001/Student@123；绑定 biz_teacher/biz_student 对应记录。
- 权限树：目录 `MENU:/xxx` + 操作码，共约 30 条（对应 plan §5.1 权威表）；角色 3 条；角色-权限绑定；用户-角色绑定。
- 演示数据：8 门课、4 名教师、30 名学生（随机姓名复用实验一 RandomUtil 词库）、6 个教学班（t001 占 3 个）、选课（每班 15-25 人）、分项成绩（用策略随机生成，部分班已发布部分草稿——方便演示发布流程）。
- **实现**：`DataInitService`（复用实验一 DataInitService 逻辑改造为 JDBC 版），在 Listener 步骤③调用。

**验收**：首次启动日志出现"schema 执行 N 条/种子数据完成"；重复重启不重复插数。

---

## M2 域模型与 DAO

### M2.1 实体（domain/entity，12 个）

| 实体 | 字段要点 |
| --- | --- |
| User | id/username/password/salt/realName/email/phone/status/loginFailCount/lockUntil + 角色 List\<Role\> + 权限码 Set\<String\>（登录时装配） |
| Role / Permission / Resource / AuditLog / BizTask | 沿用实验二字段 |
| Student / Teacher / Course / ClassRoom | 对应 biz_* 全字段 |
| Score | studentId/classId + 四分项 BigDecimal(可为 null=未录) + total/gradeLevel/status + 四个录入时间；`calcTotal()` 用 ScorePolicy 计算 |

DTO/VO：`PageVO<T>`（pageNo/pageSize/total/rows/pages）；`LoginUser`（session 持有：id/username/realName/roles/permissionCodes）；各统计 VO（`ClassStatVO`、`ScoreDistVO`）按需建。

### M2.2 DAO（dao + dao/impl，10 个）

```
UserDao      findByUsername / updateFail / resetFail / pageAll / insert / updateStatus...
RoleDao / PermissionDao / ResourceDao / AuditLogDao / BizTaskDao   （实验二迁移+Web化）
StudentDao   page(keyword, adminClass, pageNo, size) / insert / update / delete / findBySno
TeacherDao / CourseDao / ClassDao(含按 teacherId 过滤) / ScoreDao(见下) / SelectDao
ScoreDao     upsert(INSERT..ON DUPLICATE KEY UPDATE) / listByClass(classId) / listByStudent(studentId)
             / publish(classId, list) / classStat(classId) /*聚合: avg/max/min/及格率/分布*/ 
SelectDao    select(studentId, classId) / drop(...) / listByStudent / listByClass / countOfClass
```

- 全部继承/复用 `BaseDao<T>(JdbcTemplate)` 模板（实验二 BaseDao 迁移）；
- **数据权限在 Service 层拼条件，DAO 只收参数**，保持 DAO 中立。

### M2.3 自研注解 ORM（P2，业务五表渐进升级）

- `jdbc/orm/` 包：`@Table("biz_student")`、`@Id`、`@Column("sno")`、`@Transient` 四注解 + `TableMeta`（反射扫描实体字段一次，缓存列名↔字段映射）+ `OrmDao<T>` 基类；
- `OrmDao` 内部仍走 JdbcTemplate 执行**注解自动生成的** `insert/update/deleteById/findById`；分页、统计、多表 join 等复杂查询继续手写 SQL——报告论述"渐进式自研：同一持久层两个抽象层次"；
- 业务五实体（Student/Teacher/Course/ClassRoom/Score）加注解并让对应 DAO 继承 `OrmDao`；RBAC 实体不动；
- 落地时机：M4 业务 CRUD 稳定后替换，回归 M4 用例确认无行为变化。

**验收**：写一个 `DaoSmokeTest`（普通 main，非 JUnit）跑 CRUD 断言，M2 完成时全部通过后删除/保留均可。

---

## M3 认证、鉴权与安全加固（Servlet/Filter/Listener 首个完整闭环）

### M3.0 安全四件套总览（本阶段核心特色，P0×2 + P1×2）

| 组件 | 形态 | 优先级 |
| --- | --- | --- |
| 图形验证码 CaptchaServlet | Servlet（Java2D） | P0 |
| CSRF Token | Filter + JSP 模板注入 | P0 |
| 接口限流 RateLimitFilter | Filter（滑动窗口） | P1 |
| 记住我 RememberMe | LoginFilter 内置逻辑 + sys_remember_me | P1 |

### M3.1 图形验证码（CaptchaServlet，GET /captcha）

- Java2D 自绘：`BufferedImage 100x36`，4 位字符池去掉 `0O1lI` 易混淆字符，随机前景色/±6° 旋转/3 条干扰弧线/轻噪点；`ImageIO.write(resp, "jpeg")`，`Cache-Control: no-store`；
- 字符串存 `session.setAttribute("captcha", code)`（小写比较），**校验成功或用后即失效**（防重放）；
- 登录页 `<img src="captcha" onclick="this.src='captcha?t='+Date.now()">`；
- AuthServlet 登录 POST 首步校验（先验证码再账号密码，错误统一提示"验证码或账号密码错误"，不泄露哪步错）。

### M3.2 CSRF Token（CsrfTokenFilter，P0）

- 生成：GET 请求且 session 无 `_csrf` 时生成 128bit 随机串存 session（登录前后各一次，`request.changeSessionId()` 同步轮换防会话固定）；
- 校验：POST/PUT/DELETE 一律比对（表单 `_csrf` 参数或 header `X-CSRF-Token`），失败 → 403 + 审计 FAILURE；
- 放行：`/captcha`、静态资源（只读）；
- 注入：`layout/main.jsp` 与 `login.jsp` 顶部 `<meta name="_csrf" content="${sessionScope._csrf}">`——表单用 hidden 字段，fetch 统一从 meta 读放 header（`static/js/app.js` 提供 `csrfHeaders()`）。

### M3.3 接口限流（RateLimitFilter，P1）

- `ConcurrentHashMap<String, ArrayDeque<Long>>`：key=`rule|ip`，滑动窗口（Deque 存毫秒时间戳，剔除窗口外，size≥上限拒绝）；
- 规则：`/login` POST 10 次/分/IP；其余 300 次/分/IP；超限 → 429 页/JSON + 审计 FAILURE（模块=安全）；
- 定期清理：每 1000 次请求或 60s 全表扫一遍过期 key，防内存膨胀；
- 报告画"滑动窗口示意 + 与固定窗口对比"一段。

### M3.4 登录流程（AuthServlet，GET=登录页 POST=提交）

```
POST /login (username, password, captcha, remember)
 → ① RateLimit 已由 Filter 拦 ② 验证码校验 ③ UserService.login: PBKDF2 校验
    失败: failCount+1; ≥5 次 → lockUntil=now+15min（沿用实验二规则）; 审计 FAILURE
    成功: resetFail; request.changeSessionId(); 装配 LoginUser(id, roles, permissionCodes)
          session.setAttribute("currentUser", loginUser) → 审计 SUCCESS
 → 勾选 remember: RememberMeService.issue(userId) → 256bit 随机 token,
    HttpOnly Cookie "rm_token" (7天), 库存 SHA-256(token) + expires_at
 → 重定向 /dashboard
/logout: 记住我 token 作废删除 → session.invalidate() → /login
```

**RememberMeService（P1）**：`issue/verify/revoke`；LoginFilter 在 session 无 currentUser 时读 Cookie → SHA-256 查表未过期 → 装配 LoginUser 自动登录（`changeSessionId()` + token 轮换：删旧存新）+ 审计"自动登录"；`sys_remember_me` 定时清理过期行（复用限流的清理线程思路，或每次 verify 时顺带删）。

登录页 JSP：居中卡片布局，产品名"基于RBAC的学生成绩管理Web系统"，验证码图，记住我复选框，演示账号提示块（admin/t001/s001）。

### M3.5 LoginFilter

- 放行：`/login`、`/error/*`、`/static/*`、`/`；
- 其余：`session.currentUser == null` → 302 `/login`（AJAX 请求判断 `X-Requested-With` 返回 401 JSON）。

### M3.6 PermissionFilter（RBAC 核心）

1. `LoginUser.permissionCodes` 已在登录时装配（角色→权限，含 MENU 权限）；
2. 查静态映射 `UrlPermissionMap`（常量表，编译 plan §5.1 权威表）：`requestURI 去上下文 → 所需权限码`；
3. 未命中映射（如 /dashboard、/profile）→ 放行（仅需登录）；命中且无码 → 403；
4. 403 响应：普通请求 forward `/WEB-INF/views/error/403.jsp`；AJAX 返回 `{ok:false,code:403}`；**同时审计一条 FAILURE（模块=鉴权）**——审计里能看到越权尝试，演示加分。

### M3.7 动态菜单（JSP include）

- `MenuService.buildMenu(Set<String> codes)`：从 `sys_permission` 读 `permission_type=MENU` 的记录（含 path/icon/sort），内存过滤 `codes.contains`，按 parent_id 组树，缓存于应用级（管理员改权限后提供"刷新菜单"动作清缓存）；
- `layout/main.jsp`：顶栏（面包屑+用户名+主题切换+退出）+ 左侧 `<c:forEach>` 渲染菜单树 + 右侧内容区 `<jsp:include page="${contentPage}"/>`；
- 所有业务页 = `layout/main.jsp?contentPage=模块页`（或每页 include header/sidebar 两种方案，**定前者**：MainServlet 风格 PageServlet 不引入，各 Servlet forward 到对应页，页内静态 include 同一 sidebar.jsp/menu.jsp）。

### M3.8 PerformanceFilter + 审计

- `try { chain } finally { cost=ms; 异步 EventBus.post(AuditEvent(module,url,user,cost)) }`；
- `AsyncAuditListener`（EventBus 订阅者）批量落 sys_audit_log（单线程 Executor，队列积压>1000 丢弃并告警）；
- Service 层另有动态代理切面（M2 后启用）：`ServiceProxyFactory.newProxy(service, AuditHandler)` 对**写操作**记审计（用户、对象、结果）——两个审计来源互补：Filter 记页面访问耗时，代理记业务动作。

**验收（M3 拦截矩阵，回归脚本化逐条 curl）**：未登录访问 /students → 302 /login；s001 登录访问 /admin/users → 403 页且审计留痕；t001 登录后菜单无"系统管理"；admin 全菜单可见；POST 无 `_csrf` → 403；验证码错误登录被拒且图刷新；1 分钟内 11 次错密码 → 429；勾选记住我重启浏览器直达工作台且审计有"自动登录"。

---

## M4 业务管理模块（学生/教师/课程/教学班/选课）

### M4.1 BaseServlet（模板方法，所有业务 Servlet 的父类）

```java
public abstract class BaseServlet extends HttpServlet {
  protected final ServiceFactory services = AppContext.get().services();
  // 模板方法：统一编码、统一 act 分发、统一异常→JSON/错误页、统一审计入口
  protected final void service(req, resp) {
    String act = req.getParameter("act", "list");
    try { dispatch(act, req, resp); }
    catch (BizException e) { renderError(req, resp, e); }
    catch (Exception e)   { log.error(...); renderError(req, resp, new BizException("系统繁忙")); }
  }
  protected abstract void dispatch(String act, HttpServletRequest req, HttpServletResponse resp)
      throws Exception;
}
```

子类在 `dispatch` 里 switch act；写方法带 `@Handled(code=...)` 元信息由代理记审计（简单实现：dispatch 内显式调用 `AuditHelper.log(...)` 亦可，**二选一，选代理方案**以支撑设计模式章节）。

### M4.2 各 Servlet 的 action 清单（统一风格：列表=forward JSP；写操作=redirect 防重复提交；查询参数用 GET 保留搜索条件）

| Servlet | act |
| --- | --- |
| StudentServlet /students | list（分页+关键词+行政班筛选）/ create 表单 / save / edit / update / delete(逻辑删 status=0) / detail(含成绩概览) |
| TeacherServlet /teachers | 同上风格 |
| CourseServlet /courses | 同上风格 |
| ClassServlet /classes | list(按教师筛选) / save(选课容量校验) / detail(选课名单+入口：录成绩/导出) |
| CourseSelectServlet /selects | my(STUDENT 我的选课) / select(选课:容量已满/重复选课校验) / drop(退课:成绩已发布禁退) / listByClass(ADMIN 班级选课名单) |

### M4.3 页面（JSP）清单与交互

每个模块页结构统一：**搜索栏（表单 GET）+ 数据表（Bootstrap table-striped）+ 分页组件（自制 tag 或 include pagination.jsp）+ 新增/编辑用 Modal + 删除二次确认**。

```
views/
├── auth/login.jsp
├── dashboard/index.jsp           （M7）
├── student/list.jsp form.jsp     form.jsp 供 Modal include
├── teacher/list.jsp form.jsp
├── course/list.jsp form.jsp
├── class/list.jsp form.jsp detail.jsp（名单+录成绩入口）
├── select/my.jsp classSelects.jsp
├── score/list.jsp edit.jsp import.jsp（M5/M6）
├── stats/class.jsp my.jsp（M5）
├── profile/index.jsp
├── rbac/ user/list.jsp role/list.jsp perm/tree.jsp res/list.jsp audit/list.jsp task/list.jsp
└── error/403.jsp 404.jsp 500.jsp
```

- **防重复提交**：写成功用 PRG 模式 + flash message（session 一次性属性 `flashMsg`）；
- **分页**：`PageVO` + `pagination.jsp`（页码窗口 ±2，保留查询参数）；
- **XSS**：`XssRequestWrapper`（装饰器）在 EncodingFilter 中包装，参数值做 HTML 转义（白名单放行密码字段原样）。

### M4.4 数据权限落地

- TEACHER 访问 /classes、/scores：Service 强制 `teacherId = currentTeacher.id`（查自己的 user_id→biz_teacher）；
- STUDENT 访问 /my/**：Service 强制 `studentId = currentStudent.id`；
- 越权参数（如改 URL 传他人 classId）→ `BizException(403,"无权访问该数据")`。

**验收**：admin/t001/s001 三角色各走一遍 5 模块；t001 只见自己 3 个教学班；s001 选课/退课/容量满提示/已发布禁退。

---

## M5 成绩模块（策略模式 + ECharts）

### M5.1 策略包（strategy/，实验一迁移+扩展）

```java
public interface ScorePolicy { BigDecimal calcTotal(BigDecimal[] parts); String name(); }
public interface StageGenerator { BigDecimal generate(); String stage(); }  // 平时/期中/实验/期末随机生成
```

- 实现：`DefaultScorePolicy`（20/20/20/40）、`ExperimentScorePolicy`（30/10/40/20，实验课课程类型自动套用 → **ScorePolicyFactory 按 course_type 产出**）；
- 分项生成器沿用实验一四策略语义（区间随机，改为 BigDecimal 一位小数）；
- Score 实体 `calcTotal(policy)` 空分项跳过，全齐才算总分并定等级（A≥90/B≥80/C≥70/D≥60/F）。

### M5.2 ScoreServlet /scores

| act | 行为 |
| --- | --- |
| list | 按我的教学班列出（班级下拉筛选），显示录入进度（如 18/25 项齐） |
| edit | 单班成绩矩阵页：行=学生、列=四分项，单元格行内编辑，保存=逐行 upsert |
| generate | 一键模拟生成该班缺失分项（StageGenerator），提示"演示功能" |
| publish | 校验该班全部四分项齐 → 批量算总分/等级 → status=1，学生端立即可见；审计+flash |

### M5.3 StatsServlet /stats（ECharts 数据接口）

- `/stats?act=class&classId=` 页面：指标卡片（平均分/最高/最低/及格率/优秀率）+ 直方图（0-10…90-100 十段）+ 分数段表格；数据接口 `/api/stats/class` 返回 JSON `{cards:{...}, dist:[{range,count}]}`，前端 fetch + ECharts 渲染（**服务端聚合 SQL，前端只画图**，不算分离）；
- `/stats?act=term`：多班平均分对比折线。

### M5.4 四分项雷达图（P0，ECharts radar）

- 接口 `/api/stats/radar?studentId=&classId=`：返回 `{indicators:["平时","期中","实验","期末"], student:[...], classAvg:[...]}`（聚合 SQL 一次取本班均值 + 本人四分项，缺项 null 前端跳过）；
- 页面：`my/score.jsp`（学生本人，课程下拉切换班级）与 `class/detail.jsp`（教师点学生名弹 Modal）；两图叠加（本人实色 + 班级均值虚线 `areaStyle` 半透明）；
- 权限：学生只能查自己（数据权限），教师限自己班。

### M5.5 班级对比大屏（P0，`/stats?act=bigscreen`）

- 深色全屏页（`data-bs-theme="dark"`，无侧边栏布局 `blank.jsp`），顶部课程下拉 + 进入全屏按钮（`requestFullscreen()`）；
- 四宫格 ECharts：①同课程各班平均分柱状（含及格率副轴折线）②各班四分项均值雷达叠加 ③Top10 学生总分条形 ④分数段堆叠柱；
- 数据接口 `/api/stats/bigscreen?courseId=` 聚合返回（TEACHER 限自己任教班，ADMIN 全量）。

### M5.6 Excel 导出（P1，POI SXSSF）

- ScoreServlet 加 `act=exportXls`：`SXSSFWorkbook(100)` 流式写该班成绩矩阵——表头样式（加粗/底色/冻结首行/列宽）+ 数据斑马纹 + 末行班级统计；`Content-Disposition: attachment; filename*=UTF-8''<URLEncode 中文名>.xlsx`；
- 类名/列名与页面一致（学生名/学号/四分项/总分/等级/状态）；教师限自己班；
- 防内存：SXSSF 滑窗 + `dispose()`；导出动作写审计（模块=成绩，操作=EXPORT）。

**验收**：t001 对 3 个班录分→生成→发布；s001 登录"我的成绩"看到已发布记录且与录入一致；图表与 SQL 手工核对一致；雷达图双系列叠加正常；大屏四宫格在 1366×768 与全屏下布局不破；导出 xlsx 用 WPS/Excel 打开样式正确且文件名中文不乱码。

---

## M6 异步任务：CSV 批量导入成绩

### M6.1 流程

```
/scores/import 页面: 选择班级 + 上传 CSV(模板可下载: 学号,平时,期中,实验,期末)
 → ScoreImportServlet(@MultipartConfig): 校验文件(≤1MB, .csv) + 权限 score:import + 数据权限
   → 存临时文件 → TaskExecutor.submit(CsvImportTask) → 立即返回 {taskId}
 → 前端 setInterval 800ms fetch /api/task/{id} → {progress, okRows, failRows, status}
   → 进度条(Bootstrap progress) 走完展示逐行失败明细
TaskExecutor(固定2线程): 每行解析校验(学号存在?属于该班?0-100?) 
   → ScoreDao.upsert; 每 10 行更新 biz_task.progress; 完成/失败落 finish_time/result_msg
```

- `/admin/tasks`（ADMIN）与"我的任务"列表：类型/进度/结果/耗时；
- 审计：任务创建/完成各一条；
- ServletContext 销毁时 `TaskExecutor.shutdown + awaitTermination(5s)`，未完成任务标记 FAILED。

**验收**：30 行 CSV 导入进度条动画、错误行(非法分数/不存在学号)明细展示、成功行落库；导入期间系统其他页面不卡（异步生效证明）。

---

## M7 看板、通知与扩展

### M7.1 站内通知中心（P1，EventBus 体系化的核心展示）

- 表 `sys_notification`（M1 已建）+ `NotificationDao`（pageByUser/unreadCount/markRead/markAllRead/batchInsert）；
- `NotificationListener implements EventListener`（EventBus 订阅者，**与审计监听者并列**——观察者模式一对多）：
  - `ScorePublishEvent` → 给该班全部选课学生批量发 INFO 通知（内容含课程/班名）；
  - `TaskFinishEvent` → 给任务发起人发 SUCCESS/FAILED 通知；
  - `WarningRaisedEvent` → 给学生发 WARN 通知（联动 M7.3）；
- `NotificationServlet /notifications`：act=list（分页）/ markRead / markAllRead；顶栏铃铛 + 未读数红点，`app.js` 每 30s fetch `/api/notify/unread`（WebSocket 可用时由推送替代，见 M7.2）；
- 通知即事件驱动演示链：**发布成绩 → 三个监听者（审计/通知/预警）各自独立响应**，报告画订阅关系图。

### M7.2 WebSocket 实时推送（P2，与轮询双通道）

- `ws/NotifyWebSocket`：`@ServerEndpoint("/ws/notify/{userId}")`；`onOpen` 校验 HTTP session 登录态（握手拦截器或 query 带 token——**实现取简：连接成功后第一条消息发送 session 票据校验**，不合法即关闭）；
- `WsSessionManager`（单例）：`userId → Set<Session>` 并发集合，`sendTo(userId, json)`/`broadcast(json)`，发送失败清理死连接；
- 发布事件桥接：`NotifyPushListener`（EventBus 订阅）调 `WsSessionManager.sendTo(...)` 推 `{type:"notification", title}`；
- 前端：`main.jsp` 建连 `ws://<host>/webgrade/ws/notify/<userId>`，`onmessage` 弹 Bootstrap toast + 红点+1；断线 10s 重连，连续失败降级为纯轮询；
- 报告论述：通知落库保证可靠（离线可补看），WebSocket 保证即时，轮询兜底——三通道互补。

### M7.3 成绩预警（P1）

- `WarningService`：规则①任一已发布 total<60 ②班级平均分<60 的学生/班级；发布成绩事件触发重算（EventBus 订阅 `ScorePublishEvent`）→ 生成 `WarningRaisedEvent`；
- `WarningServlet /warnings`（权限 `warn:view`，TEACHER 限自己班）：卡片（预警人数/涉及班级）+ 名单表（学生/班级/分项/总分）+ "发送提醒"按钮（批量 WARN 通知，防重发：同一 biz_id 7 天内只发一次）；
- 无独立表：实时聚合查询（视图级），状态由数据推导——报告论述"计算型指标 vs 落库指标"取舍。

### M7.4 运行监控页（P0，`/admin/metrics`，权限 `rbac:metrics`）

- `MetricsServlet`：只读聚合接口，页面三块：
  ① HikariCP：`HikariDataSource.getHikariPoolMXBean()` 取 active/idle/waiting/total/threads；
  ② 慢 SQL：`SlowSqlRecorder` 环形缓冲表（时间/耗时/SQL/参数数），>100ms 高亮；
  ③ 异步任务池：TaskExecutor 队列长度/活跃数/完成任务数 + EventBus 监听者数量；
- 15s 自动刷新（fetch 局部刷新，体现 AJAX）；演示"导入成绩时监控页实时变化"——录视频素材。

### M7.5 DashboardServlet /dashboard

- 顶部欢迎条 + 时间；卡片：我的权限数/所教班级数/学生数（按角色）；待办：草稿成绩班级数（TEACHER）、未读通知数（全员）、预警数（TEACHER/ADMIN）；
- ADMIN 附加：在线人数（`OnlineSessionListener` 维护 `Map<sessionId, LoginUser>`，应用级并发安全）、最近 10 条审计、任务概览。

### M7.6 OnlineSessionListener

`HttpSessionListener`（created/destroyed 维护在线表）+ `HttpSessionAttributeListener`（currentUser 绑定/解绑填充/移除用户名）。

### M7.7 其余

- RBAC 五个管理页（用户启用禁用/重置密码/分配角色；角色分配权限树勾选；权限树管理；资源管理；审计查询：模块/操作人/结果筛选+分页）——复用 M4 列表模式；
- 个人中心：改资料、改密码（旧密码校验）；
- 主题切换：顶栏按钮切换 `<html data-bs-theme="dark">` 存 localStorage；菜单图标用 Bootstrap Icons（本地）。

**验收**：双浏览器登录不同账号，在线人数=2；审计页能筛出越权与登录失败记录；t001 发布成绩后 s001 顶栏红点 +1（WebSocket 在线弹 toast，离线登录后可看通知列表）；预警名单与 SQL 手工核对一致；监控页显示连接池与慢 SQL 数据且导入任务时实时变化。

---

## M8 验收与交付

### M8.1 全量功能回归清单（录成表格进报告"实验结果"）

| 组 | 用例数 | 覆盖 |
| --- | --- | --- |
| 认证与拦截 | 18 | 登录/登出/错密码/锁定/验证码(错误+刷新+重放)/CSRF(缺token+伪token)/限流429/记住我(勾选+重启+轮换+作废)/AJAX401/未登录跳转/三角色越权 403×6/审计留痕 |
| RBAC 管理 | 10 | 用户/角色/权限/资源 CRUD + 动态菜单刷新生效 |
| 业务管理 | 15 | 五模块 CRUD/分页/搜索/容量校验/PRG |
| 成绩与统计 | 18 | 录入/生成/发布/学生可见/等级正确/直方图/雷达图数值/大屏四宫格/数据权限/xlsx 导出(打开+文件名+权限) |
| 异步任务 | 6 | 正常导入/异常行/进度/超限拒绝/任务列表/审计 |
| 通知与预警 | 8 | 发布→学生通知/导入完成→发起人通知/红点计数/标记已读/预警名单正确/重复提醒抑制/离线补看/WebSocket 在线即时 |
| 看板与监控 | 10 | 卡片数值/在线人数/连池指标/慢SQL 记录/任务池状态/监控页自动刷新/主题/个人中心/改密/403-404-429-500 友好页 |

回归方式：浏览器手工 + `curl` 脚本（拦截矩阵）；全部记录到报告。

### M8.2 报告（docx，按实验三模板四部分）

- 用模板原文档（`学号姓名3-实验题目（实验报告模板）_-_2026秋版.docx`）改，保留页眉/封面表格；命名 `20240395严浩睿3-基于RBAC的学生成绩管理系统.docx`；
- 第三部分 10 点按 plan §11 映射填充；图表用 PlantUML（功能组织图/架构图/ER 图/类图/登录与导入流程图，复用实验二 diagram 管线）；截图 30+ 张（每页面浅色+关键操作深色）；
- AI 章节：如实记录（本 plan/implement 由 AI 生成+人工确认、代码生成、报错修复、测试用例），配对话截图；
- 工具链沿用实验二：python-docx 生成/修改 + Word 导 PDF + PyMuPDF 目检。

### M8.3 MP4（≤20M，真人配音）

- 时长 4-5 分钟，脚本：①30s 系统定位与架构一句话 ②登录（验证码+失败锁定）与三角色动态菜单 ③安全拦截瞬间（越权 403/审计留痕）④业务 CRUD + 成绩录入→发布（学生端 toast 通知弹出）⑤统计三连：直方图→雷达图→深色大屏 ⑥CSV 异步导入进度条 + 监控页连池/慢 SQL 实时变化 ⑦预警名单与审计收尾；
- 录制：OBS 1280×720 / 30fps；配音本人真人（要求硬性）；导出 H.264 + AAC，码率 ≈450kbps 控制 ≤20M；**QQ 浏览器实测可播**。

### M8.4 源码 zip（需加注释）

- 内容：`webgrade/`（源码+pom+sql+bat+README，**排除 target/、logs/、.idea/**）；
- 注释要求：每类中文 Javadoc、关键方法注释、复杂 SQL 行注释；
- README.md：一键跑通指南（mysql-start → build → run → 演示账号表）。

---

## 附录A 关键坑清单（开发期贴墙）

1. bat 必须 CRLF+纯 ASCII；`java` 输出乱码加 `-Dstdout.encoding=UTF-8`。
2. Filter 顺序只能靠 web.xml；`@WebFilter` 顺序不可信。
3. JSP 中文：每页 `pageEncoding="UTF-8"`；响应头由 EncodingFilter 统一设。
4. `request.getParts()` 需 Servlet 上 `@MultipartConfig`，且 `location` 目录须存在。
5. HikariCP `connectionTimeout` 适当调大；MySQL 未启动时 Listener 必须 fail-soft 而非抛死。
6. PBKDF2 迭代次数/盐长度与实验二保持一致，避免两套实现。
7. ECharts 数据接口返回的 `BigDecimal` 需序列化为数值而非字符串。
8. session 里只放 `LoginUser`（不可变快照），权限变更重新登录生效——文档与演示口径一致。
9. 多浏览器演示用例（在线人数/角色对比）提前装好 Edge+Chrome 两个环境。
10. 每完成一个 M 阶段：`git commit`；交付前打 tag。
11. WebSocket：`ws://` 与页面同源；`@ServerEndpoint` 里无 Filter 链——登录态必须自己校验；Tomcat 自带实现，war 不需要 websocket-api 依赖（provided 冲突反而报错）。
12. POI：SXSSF 的 `dispose()` 必须调用否则临时文件残留；`filename*=UTF-8''` 编码中文文件名（Edge/Chrome/QQ 浏览器实测）。
13. 记住我 Cookie 必须 `HttpOnly`；token 只存哈希；登出务必 revoke——否则"退出后 Cookie 仍能自动登录"是安全演示事故。
14. CSRF token 在 `changeSessionId()` 后要重新生成并同步，否则登录后第一次提交必 403（开发期最先遇到的坑）。
