# 基于RBAC的学生成绩管理Web系统 - 项目设计计划（Plan）

> 实验三：Java Web 单体应用开发（2026-2027 学年第一学期）
> 综合运用实验一的业务模型（学生成绩管理系统）+ 实验二的权限模型（RBAC 权限管理系统）
> 实验时间：2026.11.3　地点：DS1402　性质：综合性
> 交付三件套：`20240395严浩睿3-基于RBAC的学生成绩管理系统.docx / .zip / .mp4`

---

## 1. 项目概述

### 1.1 项目定位

把实验一的**学生成绩管理业务**搬到浏览器上，把实验二的 **RBAC 权限体系**作为安全底座，构成一个**单体 Java Web 应用**：

- 页面由服务端 JSP 渲染（Model 2 MVC），**不是前后端分离**；
- 服务端只用 **Servlet / Filter / Listener** 原生技术，**禁用 SpringBoot**；
- 数据持久化走 **JDBC**（HikariCP 连接池 + 自研轻量 JdbcTemplate，延续实验二积累）；
- 前端用 **Bootstrap 5 + ECharts + 原生 JS/fetch** 做响应式界面与图表增强。

### 1.2 角色故事（功能边界）

| 角色 | 能做什么 |
| --- | --- |
| ADMIN（管理员） | 系统管理：用户/角色/权限/资源/审计/异步任务管理；全业务数据管理（学生、教师、课程、教学班） |
| TEACHER（教师） | 我的教学班：查看任教班级、分阶段录入成绩、批量导入成绩、发布成绩、查看班级成绩统计与分布图 |
| STUDENT（学生） | 我的事务：选课/退课、查看自己的成绩单与绩点统计、修改个人资料 |

同一套页面，不同角色登录后**左侧菜单动态变化**（按 RBAC 的 MENU 权限渲染），按钮级操作由权限码控制，数据范围按角色过滤（数据权限）。

---

## 2. 实验要求逐条对照

| 实验要求 | 本项目落点 | 状态 |
| --- | --- | --- |
| 单体 Web 应用，不前后端分离 | JSP 服务端渲染，fetch 仅做局部刷新（进度条/联动下拉），页面主体仍由服务器出 | ✅ |
| 服务端必须 Servlet/Filter/Listener | Servlet=控制器；Filter×4=编码/登录/权限/性能审计；Listener×2=应用初始化+在线会话 | ✅ 强覆盖 |
| 禁用 SpringBoot | 依赖清单无任何 Spring 组件 | ✅ |
| JSP 或 Thymeleaf | JSP + JSTL 3.0 + EL | ✅ |
| HTML/CSS/JS，可用 Bootstrap/Vue，响应式 | Bootstrap 5.3 栅格（本地化静态资源）+ ECharts 5 + 原生 JS | ✅ |
| JDBC 访问数据库，可用第三方框架 | MySQL 8.4 + HikariCP 5.1 + 自研 JdbcTemplate（实验二迁移） | ✅ |
| 综合 实验一业务模型 | 学生/教师/课程/教学班/成绩五实体 + 四分项成绩 + 权重策略全量迁移并落库 | ✅ |
| 综合 实验二权限模型 | RBAC 五实体 + 七表 + PBKDF2 + 权限码校验 + 审计异步事件 + 异步任务全量迁移并 Web 化 | ✅ |
| 界面合理性/方便性/美观性 | 统一布局骨架 + 侧边动态菜单 + 仪表盘 + 模态框 CRUD + 深浅色主题 | ✅ |
| 扩展功能与特色功能 | 见 §7 特色清单（CSV 异步导入、动态菜单、数据权限、在线人数…） | ✅ |
| AI 辅助编程章节 | 报告第 9 点记录 AI 使用全过程（工具、用法、任务、结果、截图） | 报告期完成 |

---

## 3. 技术栈选型及理由

| 分类 | 选型 | 版本 | 选型理由（报告"技术路线选型"素材） |
| --- | --- | --- | --- |
| 语言/编译 | Java（Zulu JDK 21，`release=17`） | 21 | 本机环境；release 17 保证字节码兼容 |
| 构建 | Maven war 打包 | 3.9.16 | 延续实验二 Maven 工程；war 是标准部署产物 |
| Web 容器 | Apache Tomcat（独立安装） | 10.1.x | jakarta.servlet 6.0 命名空间，未来方向；独立安装的部署流程最"正统"，报告可写完整构建-部署链路 |
| 服务端页面 | JSP + JSTL + EL | JSP 3.1 / JSTL 3.0 | Tomcat 原生支持，无额外模板引擎；Model 2 MVC 最经典 |
| 前端组件库 | Bootstrap | 5.3.x | 栅格响应式 + 组件齐全；官方预编译包本地化引入，演示不依赖网络 |
| 图表 | ECharts | 5.5.x | 成绩分布直方图、趋势折线，canvas 渲染 |
| 数据库 | MySQL | 8.4（本机已有） | 延续实验二；utf8mb4 |
| 连接池 | HikariCP | 5.1.0 | 延续实验二选型 |
| 数据访问 | 自研 JdbcTemplate + TransactionTemplate | 自研 | 实验二迁移；比引 MyBatis 更能体现 JDBC 掌握深度，报告可作设计论述点 |
| 日志 | SLF4J + Logback | 2.0.13 / 1.5.6 | 延续实验二 |
| 密码 | PBKDF2WithHmacSHA256（JDK 自带） | — | 延续实验二 PasswordEncoder，无新依赖 |
| Excel | Apache POI (poi-ooxml) | 5.2.5 | 唯一新增第三方 jar，流式 SXSSF 写 .xlsx |
| 实时推送 | Jakarta WebSocket（@ServerEndpoint） | Tomcat 10.1 内置 | 原生 Java EE 技术家族成员，无新依赖；站内通知的即时层 |

**明确不引入**：Spring/SpringBoot（禁用）、MyBatis（自研 JdbcTemplate 更贴合"原生 JDBC"主题）、Vue（避免被质疑前后端分离，Bootstrap+原生 JS 足够）。

**备选预案**：若老师材料按 `javax.servlet` 教学需要，仅把 import 从 `jakarta.servlet.*` 换成 `javax.servlet.*` 并降级 Tomcat 9——包结构与其余设计完全不变。

---

## 4. 总体架构

### 4.1 分层架构

```
┌────────────────────────────────────────────────────────────┐
│ 表现层  JSP(View, /WEB-INF/views/**)  +  Bootstrap/ECharts │
│    ↑ forward/render              ↑ JSON(局部刷新用)         │
│ 控制层  Servlet×N (BaseServlet 模板方法分发 action)          │
│    ↑                                                          │
│ 过滤层  EncodingFilter → RateLimitFilter → CsrfTokenFilter    │
│         → LoginFilter(含记住我) → PermissionFilter            │
│         → PerformanceFilter（责任链，web.xml 显式定序）        │
│    ↑                                                          │
│ 监听层  AppContextListener(连接池/建表/种子数据/线程池)        │
│         OnlineSessionListener(在线用户)                       │
│         NotifyWebSocket(@ServerEndpoint, 成绩发布即时推送)    │
├────────────────────────────────────────────────────────────┤
│ 业务层  Service×模块 (JDK 动态代理织入审计+授权切面)          │
│         ├ 策略: ScorePolicy(权重计算/分项生成)               │
│         ├ 事件: EventBus → AsyncAuditListener(审计异步落库)  │
│         └ 任务: TaskExecutor(异步导入, BizTask 进度)         │
├────────────────────────────────────────────────────────────┤
│ 持久层  DAO×N → JdbcTemplate → HikariCP → MySQL(webgrade_db) │
└────────────────────────────────────────────────────────────┘
```

### 4.2 一次典型请求的生命周期

```
浏览器 GET /webgrade/scores?act=list
  → Tomcat NIO 接收 → Filter 链依次通过:
     ① EncodingFilter: 请求/响应强制 UTF-8
     ② RateLimitFilter: 滑动窗口限流(登录接口 10 次/分/IP), 超限 429
     ③ CsrfTokenFilter: 写操作校验一次性 token（GET 放行并续发）
     ④ LoginFilter: session 无 currentUser → 尝试记住我 Cookie 自动登录 → 仍无则 302 /login
     ⑤ PermissionFilter: URL 匹配权限码 score:list, 无权限 → 403 页
     ⑥ PerformanceFilter: 计时, 响应后异步写审计(duration_ms)
  → ScoreServlet.doGet → act=list 分发 → ScoreService.listByTeacher(...)
  → ScoreDao → JdbcTemplate(SQL, RowMapper) → List<ScoreVO>  [慢SQL监控埋点]
  → request.setAttribute → forward /WEB-INF/views/score/list.jsp → HTML 响应
```

### 4.3 工程结构（Maven）

```
webgrade/
├── pom.xml                          # war 打包
├── build.bat / run.bat / stop.bat   # 一键构建/部署启动/停止（纯 ASCII + CRLF）
├── sql/schema.sql, sql/data.sql     # 幂等建表 + 种子数据
├── src/main/java/com/cqu/webgrade/
│   ├── config/       # AppConstants, DbConfig(读 classpath db.properties)
│   ├── listener/     # AppContextListener, OnlineSessionListener
│   ├── filter/       # Encoding/Login/Permission/PerformanceFilter, XssRequestWrapper
│   ├── servlet/      # auth/ dashboard/ biz/ rbac/ task/ 各 Servlet
│   ├── service/      # 业务接口 + impl（代理工厂织入切面）
│   ├── dao/          # DAO 接口 + impl(JdbcTemplate)
│   ├── domain/       # entity/ dto/ vo/
│   ├── jdbc/         # 自研 JdbcTemplate 等（实验二迁移）
│   ├── security/     # PasswordEncoder, PermissionChecker, SessionAuth
│   ├── strategy/     # ScorePolicy 系（权重/分项生成）
│   ├── event/        # EventBus, AuditEvent, AsyncAuditListener
│   ├── task/         # TaskExecutor, CsvImportTask
│   └── util/         # CsvUtil, Pagination, IpUtil, DateTimeUtil
├── src/main/resources/  # db.properties, logback.xml
└── src/main/webapp/
    ├── WEB-INF/web.xml               # Filter 顺序/Listener/JSP 保护
    ├── WEB-INF/views/**              # 全部 JSP（防直接访问）
    └── static/ css/ js/ lib/(bootstrap, echarts, icons)
```

---

## 5. 功能设计

### 5.1 模块与 URL 规划（权威表，权限码=模块:操作）

| URL | Servlet | 权限码 | 可见角色 |
| --- | --- | --- | --- |
| /login /logout | AuthServlet | 公开 | — |
| /dashboard | DashboardServlet | （登录即可） | 全部 |
| /students | StudentServlet | student:list / :create / :update / :delete | ADMIN |
| /teachers | TeacherServlet | teacher:list / :create / :update / :delete | ADMIN |
| /courses | CourseServlet | course:list / :create / :update / :delete | ADMIN |
| /classes | ClassServlet | class:list / :create / :update / :delete | ADMIN |
| /selects | CourseSelectServlet | select:list / :select / :drop | ADMIN、STUDENT(本人) |
| /scores | ScoreServlet | score:list / :edit / :publish / :generate | TEACHER |
| /scores/import | ScoreImportServlet | score:import | TEACHER |
| /stats | StatsServlet | stats:view | TEACHER、ADMIN |
| /stats/bigscreen | StatsServlet(act=bigscreen) | stats:view | TEACHER、ADMIN |
| /warnings | WarningServlet | warn:view | TEACHER、ADMIN |
| /notifications | NotificationServlet | （登录即可，只看本人） | 全部 |
| /captcha | CaptchaServlet | 公开（登录页用） | — |
| /admin/metrics | MetricsServlet | rbac:metrics | ADMIN |
| /ws/notify/{userId} | NotifyWebSocket | （握手校验 session 登录态） | 全部 |
| /my/scores | MyScoreServlet | my:score | STUDENT |
| /profile | ProfileServlet | （登录即可） | 全部 |
| /admin/users | UserServlet | rbac:user | ADMIN |
| /admin/roles | RoleServlet | rbac:role | ADMIN |
| /admin/permissions | PermissionServlet | rbac:perm | ADMIN |
| /admin/resources | ResourceServlet | rbac:res | ADMIN |
| /admin/audit | AuditServlet | rbac:audit | ADMIN |
| /admin/tasks | TaskServlet | rbac:task | ADMIN |
| /api/** | ApiServlet 系 | 同所属模块权限（fetch 局部刷新用） | — |

### 5.2 RBAC 三级控制

1. **菜单级**：MENU 类型权限的 `path` 即 URL；登录后按用户权限集合渲染左侧菜单——无权限的菜单根本不出现。
2. **URL 级**：PermissionFilter 把 URL 前缀映射到权限码（§5.1 表），无码访问返回 403 页。
3. **按钮/数据级**：
   - 按钮：JSP 里 `SessionAuth.has(session,"score:edit")` 决定按钮是否渲染；
   - 数据范围（数据权限迁移）：TEACHER 只能查改自己任教班级的成绩（SQL 强制 `teacher_id=?` 过滤）；STUDENT 只能看自己的成绩与选课（`student_id=?` 过滤）；越权 ID 直接 403——**管理员给权限≠能看到全部数据**，这是实验二数据权限思想在业务上的落地，报告重点论述。

### 5.3 业务流程（实验一迁移）

- 成绩四分项：平时 / 期中 / 实验 / 期末，权重 20%+20%+20%+40%（策略类可配，实验类课程可用不同权重策略演示扩展性）；
- 分阶段录入：教师可按阶段录分、一键"模拟生成"（迁移实验一的随机生成策略，便于演示）、全部录入后计算总分并"发布"；发布后学生端可见；
- 统计：总分直方图（ECharts）、平均分/及格率/优秀率卡片、分数段人数表。

---

## 6. 数据库设计（单库 webgrade_db）

### 6.1 表清单

| 表 | 说明 | 来源 |
| --- | --- | --- |
| sys_user / sys_role / sys_permission / sys_resource / sys_user_role / sys_role_permission / sys_audit_log | RBAC 七表，结构沿用实验二 | 实验二迁移 |
| biz_student | 学号(sno UNIQUE)、姓名、性别、专业、行政班、手机、状态、user_id(绑定登录账号,可空) | 实验一 Student |
| biz_teacher | 工号(tno UNIQUE)、姓名、职称、院系、user_id | 实验一 Teacher |
| biz_course | 课程号(UNIQUE)、课程名、学分、学时、类型(必修/选修/实验) | 实验一 Course |
| biz_class | 教学班号(UNIQUE)、班名、course_id、teacher_id、学期、容量、状态 | 实验一 ClassRoom |
| biz_score | student_id+class_id UNIQUE、四分项、总分、等级(A/B/C/D/F)、状态(0草稿/1已发布)、各分项录入时间 | 实验一 Score |
| biz_task | 异步任务：类型、状态(排队/运行/成功/失败)、进度、总数/成功数/失败数、结果摘要 | 实验二 BizTask |

关系：`biz_class` →1 course / 1 teacher；`biz_score` →1 student / 1 class；`biz_student.user_id` → sys_user（STUDENT 角色账号绑定学生实体，同理教师）。业务表与 RBAC 表同库，外键用逻辑关联（不设物理 FK，保持与实验二风格一致，便于幂等重建）。

### 6.2 种子数据（data.sql / 首次启动自动执行）

- 3 个演示账号：admin/Admin@123（ADMIN）、t001/Teacher@123（TEACHER，绑定教师"张伟"）、s001/Student@123（STUDENT，绑定学生"李明"）；
- 权限树 + 三角色绑定（§5.1 全部权限码）；
- 演示业务数据：8 门课、4 名教师、30 名学生、6 个教学班（每班 15-25 人）、成绩已分阶段生成——保证首次打开每个页面都有数据、图表好看。

---

## 7. 特色功能清单（报告"创新点"素材，共 23 条）

优先级：**P0 必做核心**；P1 尽量完成；P2 时间富余冲刺（砍掉不影响主线）。

### 7.1 架构与安全（继承实验二 + Web 化加固）

| # | 特色 | 一句话描述 | 优先级 |
| --- | --- | --- | --- |
| 1 | 权限驱动动态菜单 | 菜单即 MENU 权限，改库不改动代码即可调菜单 | P0 |
| 2 | 数据权限范围过滤 | 教师只见自己班、学生只见本人，越权 ID 返回 403 | P0 |
| 3 | CSRF Token 防护 | 写操作注入一次性 token，CsrfTokenFilter 统一校验，防跨站伪造 | P0 |
| 4 | 登录图形验证码 | Java2D 自绘 4 位验证码（无第三方），与失败锁定构成安全闭环 | P0 |
| 5 | 接口限流 | Filter+滑动窗口：登录 10 次/分/IP、全站 300 次/分/IP，超限 429 | P1 |
| 6 | 记住我（免登录） | HttpOnly Cookie + 持久化 token（库存哈希、每次轮换）+ 会话固定防护 | P1 |
| 7 | 登录安全 | PBKDF2 加盐 + 连续失败锁定 + 审计留痕（实验二迁移） | P0 |
| 8 | XSS 防护 | HttpServletRequestWrapper 统一转义输入 | P0 |

### 7.2 业务智能与可视化

| # | 特色 | 一句话描述 | 优先级 |
| --- | --- | --- | --- |
| 9 | 可视化统计看板 | 总分直方图、及格率/优秀率卡片、学期趋势 | P0 |
| 10 | 四分项雷达图 | 学生个人能力画像（四分项 vs 班级平均），ECharts radar | P0 |
| 11 | 班级对比大屏 | 同课程多班平均/及格率/Top10 对比，深色全屏 ECharts | P0 |
| 12 | 成绩预警 | 任一科不及格/低分学生自动进预警名单，并推送 WARN 通知 | P1 |
| 13 | 成绩一键模拟生成 | 教师演示：按策略随机生成全班分项成绩（策略模式迁移） | P0 |
| 14 | 深浅色主题 + 响应式 | Bootstrap 5.3 data-bs-theme 切换；栅格适配窄屏 | P0 |

### 7.3 异步与事件驱动（实验二 BizTask/EventBus 体系化）

| # | 特色 | 一句话描述 | 优先级 |
| --- | --- | --- | --- |
| 15 | CSV 批量导入成绩 | 上传 → 异步解析 → 进度条轮询 → 任务结果页 | P0 |
| 16 | Excel 导出 | POI 流式生成带样式 .xlsx 成绩表（冻结首行/斑马纹） | P1 |
| 17 | 站内通知中心 | 发布/导入/预警事件 → 通知落库 → 顶栏红点（轮询+WebSocket 双通道） | P1 |
| 18 | WebSocket 实时推送 | @ServerEndpoint 原生推送，成绩发布瞬间学生端弹 toast | P2 |
| 19 | 异步审计 + 动态代理切面 | Service 调用自动记审计（含耗时），观察者异步落库 | P0 |

### 7.4 工程可观测（突出"自研框架"深度）

| # | 特色 | 一句话描述 | 优先级 |
| --- | --- | --- | --- |
| 20 | 慢 SQL 监控 | JdbcTemplate 内置埋点：>100ms SQL 进环形缓冲，管理页可查 | P0 |
| 21 | 连接池/线程池监控页 | HikariCP MXBean 活跃/空闲/等待 + 导入线程池队列状态 | P0 |
| 22 | 自研注解 ORM | @Table/@Id/@Column + 反射生成基础 CRUD（复杂查询仍手写 SQL） | P2 |
| 23 | 在线用户统计 | HttpSessionListener 维护在线表，管理员实时可见 | P0 |

---

## 8. 设计模式使用点（报告第 4 点素材）

| 模式 | 落点 |
| --- | --- |
| MVC(Model 2) | Servlet=Controller / JSP=View / Service+DAO=Model |
| 责任链 | Filter 链（编码→登录→权限→性能），web.xml 显式定序 |
| 模板方法 | BaseServlet（service→按 act 分发+统一异常→统一审计）；AbstractScorePolicy |
| 策略 | 分项成绩生成策略、总分权重策略（可按课程类型切换） |
| 单例 | EventBus、AppContext（连接池/线程池持有者）、PasswordEncoder |
| 工厂 | ServiceProxyFactory（JDK 动态代理织入审计+授权切面）、ScorePolicyFactory |
| 观察者 | EventBus 发布 AuditEvent → AsyncAuditListener 异步落库 |
| 代理 | Service 层 JDK 动态代理：审计、授权校验与业务解耦 |
| 装饰器 | XssRequestWrapper 包装请求参数转义 |

---

## 9. 里程碑（详细施工步骤见 implement.md）

| 阶段 | 内容 | 验收 |
| --- | --- | --- |
| M0 | 环境：下载 Tomcat 10.1 → tools/；Maven 工程骨架；web.xml；三个 bat | `mvn package` 出 war，空首页可访问 |
| M1 | 基础设施：连接池 + 自研 JdbcTemplate 迁移 + AppContextListener + 幂等建表/种子数据 | 启动日志显示建表成功；账号可查 |
| M2 | 域模型 + DAO（实体 12+，DAO 10） | 单测/控制台烟测 CRUD 通过 |
| M3 | 认证、鉴权与安全加固：登录/登出/锁定 + 验证码 + CSRF + 限流 + 记住我 + LoginFilter/PermissionFilter + 动态菜单 | 三角色登录菜单各异；直打 URL 被拦；CSRF/验证码/限流用例通过 |
| M4 | 业务管理模块：学生/教师/课程/教学班/选课，列表+分页+搜索+模态框 CRUD | 每模块增删改查走通 |
| M5 | 成绩模块：分阶段录入/模拟生成/发布 + 统计页(ECharts) + 雷达图 + 大屏 + Excel 导出 | 教师录分→学生可见；图表正确；xlsx 可下载 |
| M6 | 异步导入：CSV 上传 → TaskExecutor → 进度轮询 → 任务页 | 导入 30 行 CSV 进度条走完且数据正确 |
| M7 | 看板+扩展：仪表盘、通知中心(含 WebSocket P2)、成绩预警、在线用户、审计页、监控页、个人中心、主题切换 | 仪表盘与库一致；通知红点/预警/监控页可用 |
| M8 | 验收交付：全量功能回归 + 报告 + 录像 + 三件套打包 | 按模板章节成稿，MP4≤20M 有真人配音 |

---

## 10. 风险与已知坑（结合本机历史经验）

| 风险 | 规避 |
| --- | --- |
| bat 脚本编码 | 必须 CRLF + 纯 ASCII 内容（历史坑）；UTF-8 输出给 `java` 加 `-Dstdout.encoding=UTF-8` |
| 中文乱码 | JSP 均带 `pageEncoding="UTF-8"`；EncodingFilter 强制 UTF-8；MySQL url 带 `useUnicode&characterEncoding=utf8mb4`；Tomcat 10 默认 URI UTF-8 |
| Filter 顺序 | 注解 @WebFilter 顺序不可控 → 全部在 web.xml 显式声明 |
| 端口冲突 | run.bat 启动前检测 8080；stop.bat 用 `catalina.bat stop` 兜底 taskkill |
| Multipart 解析 | Tomcat 10 内置 `request.getParts()` + `@MultipartConfig`，不引第三方 |
| 大文件/超时 | MP4 ≤20M：720p、约 4-5 分钟、H.264 压缩；录制脚本见 implement M8 |
| 演示环境断网 | Bootstrap/ECharts/字体全部本地化到 static/lib |
| 数据库未启动 | AppContextListener 检测连接失败 → 友好错误页提示先运行 tools/mysql-start.bat |
| WebSocket 部署 | Tomcat 10.1 自带 WebSocket 实现，war 无需额外依赖；@ServerEndpoint 中拿不到注入 → 经 AppContext 单例获取服务 |
| POI 撑大 war | poi-ooxml 使 war +7MB 左右，对 20M 上限无影响（上限只针对 MP4） |
| 抄袭红线 | AI 章节如实记录使用过程；代码注释率保证（zip 要求带注释） |

---

## 11. 报告章节与本项目产出映射（预排）

| 报告要求（第三部分 10 点） | 产出来源 |
| --- | --- |
| 1 软件功能 + 功能组织图 | plan §1/§5 + 功能组织图（PlantUML） |
| 2 创新点或特色 | plan §7 |
| 3 设计思想/技术路线选型 | plan §3/§4 |
| 4 设计模式 | plan §8 + 代码实例 |
| 5 程序结构/架构 | plan §4 + 架构图 |
| 6 主要执行流程图 | implement 请求生命周期 + 登录/导入流程图 |
| 7 组件类关系图 | 类图（PlantUML） |
| 8 核心源代码及说明 | implement 各阶段关键代码摘录 |
| 9 AI 应用情况 | 开发过程实录 + 截图（本计划与 implement 即 AI 辅助产物，可作素材） |
| 10 其他 | 测试结果（M8 回归表） |
