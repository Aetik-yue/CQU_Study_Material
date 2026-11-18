# 基于SpringBoot的前后端分离学生成绩管理系统 - 项目设计计划（Plan）

> 实验四：基于SpringBoot的前后端分离架构Web应用开发（2026-2027 学年第一学期）
> 综合运用实验一的业务模型（学生成绩管理系统）+ 实验二的成果（RBAC 权限管理系统）
> 实验时间：2026.11.24　地点：DS1402　性质：综合性
> 交付三件套：`20240395严浩睿4-基于SpringBoot的前后端分离学生成绩管理系统.docx / .zip / .mp4`
> ⚠️ 本次 MP4 硬性要求：**≤20M、真人配音、禁用 AI 生成视频、QQ 浏览器实测可播放**

---

## 1. 项目概述

### 1.1 项目定位

把实验一的**学生成绩管理业务**与实验二的 **RBAC 权限体系**升级为**前后端分离**架构：

- 后端 **SpringBoot 3.5**：只提供 **RESTful JSON API**（`/api/**`），不再渲染任何页面；
- 前端 **Vue 3 + Element Plus SPA**：独立工程、独立构建（Vite），通过 HTTP + JWT 与后端交互；
- 与实验三（JSP 单体）形成完整的**架构演进叙事**：单体 → 分离、Session → JWT、自研轮子 → Spring 生态。

### 1.2 角色故事（功能边界）

| 角色 | 能做什么 |
| --- | --- |
| ADMIN（管理员） | 系统管理：用户/角色/权限/资源/审计/异步任务/在线文档；全业务数据管理（学生、教师、课程、教学班）；全校统计大屏与学业预警总览 |
| TEACHER（教师） | 我的教学班：查看任教班级、分阶段录入成绩、一键模拟生成、Excel 模板下载与批量导入、发布成绩、班级统计与排名、成绩导出 |
| STUDENT（学生） | 我的事务：选课/退课、查看自己的成绩单（**含每门课名次**）、查看**GPA 与班级排名**、四分项能力雷达、接收成绩发布通知、修改个人资料 |

同一套 SPA，不同角色登录后**左侧菜单与路由动态生成**（按 RBAC 的 MENU 权限），按钮级操作由权限码指令控制，数据范围按角色过滤（数据权限）。

### 1.3 与前三实验的关系（差异化定位）

| 维度 | 实验三（JSP 单体） | 实验四（本项目） |
| --- | --- | --- |
| 架构 | Model 2 单体，服务端渲染 | RESTful API + SPA 前后端分离 |
| 视图技术 | JSP + JSTL + Bootstrap | Vue 3 组件化 + Element Plus + 动态路由 |
| 会话 | HttpSession（有状态） | JWT 双 token（无状态 + Refresh 轮换/吊销） |
| 鉴权织入 | Filter 链 + JDK 动态代理 | HandlerInterceptor + **Spring AOP** 注解切面 |
| 审计 | 自研 EventBus + 观察者 | **Spring Event**（ApplicationEventPublisher + @Async 监听） |
| 权限缓存 | 手写 ConcurrentHashMap | **Spring Cache + Caffeine**（@Cacheable/@CacheEvict） |
| 异步任务 | 自研 TaskExecutor 线程池 | **@Async + ThreadPoolTaskExecutor** |
| ORM | 自研 JdbcTemplate | **MyBatis-Plus**（BaseMapper/分页插件/自动填充） |
| 接口文档 | 无 | **OpenAPI（springdoc）+ Swagger UI 在线调试** |
| 运行监控 | 自研监控页 | **Spring Boot Actuator** |
| 校验 | 手写 GenericUtil | **JSR-380（spring-boot-starter-validation）** |

报告"总体设计思想"以架构演进为主线，明确回答"为什么不是重复实验三"。

---

## 2. 实验要求逐条对照

| 实验要求 | 本项目落点 | 状态 |
| --- | --- | --- |
| 结合实验 1 业务模型 | 学生/教师/课程/教学班/成绩五实体 + 四分项权重策略 + 排名全量迁移落库 | ✅ |
| 结合实验 2 成果 | RBAC 五实体七表 + PBKDF2 + 权限码三级鉴权 + 审计异步事件 + 异步任务 + 数据权限全量迁移并 Spring 化 | ✅ |
| 使用 SpringBoot | SpringBoot 3.5 + 9 个 starter，报告专设"SpringBoot 详细使用说明"章节 | ✅ |
| 前后端分离 | REST API + Vue3 SPA 双工程双构建，接口契约（OpenAPI）先行 | ✅ |
| 自选前端技术 | Vue 3 + Vite + Element Plus + Pinia + Axios + ECharts（选型理由见 §3） | ✅ |
| 扩展与特色功能 | 学业预警中心、排名查询、Excel 导入导出、SSE 通知中心、OpenAPI、Actuator 等（§7，23 条） | ✅ |
| 报告 13 项内容 | plan 各章 + 代码逐一映射（§11 预排表） | ✅ |

---

## 3. 技术栈选型及理由

### 3.1 后端

| 分类 | 选型 | 版本（建议，M0 锁定） | 选型理由 |
| --- | --- | --- | --- |
| 语言/编译 | Java（Zulu JDK 21，release=17） | 21 | 本机环境；字节码 17 兼容口径与实验二/三一致 |
| 框架 | SpringBoot | 3.5.x | 课程要求核心；自动装配/embedded Tomcat/Actuator 是报告素材 |
| 数据访问 | MyBatis-Plus（spring-boot3 starter） | 3.5.12+ | 国内企业主流；BaseMapper 零 SQL CRUD + 分页插件 + 字段自动填充；与实验二"自研 JdbcTemplate"形成演进对比 |
| 数据库 | MySQL | 8.4（本机便携版） | 延续实验二/三；utf8mb4；窗口函数支持排名 SQL |
| 连接池 | HikariCP | Boot 内置 | 延续前三实验 |
| 认证 | jjwt（HS256 access + DB 轮换 refresh） | 0.12.6 | 无状态 JWT 是前后端分离标准答案；双 token 讲安全设计 |
| 文档 | springdoc-openapi-starter-webmvc-ui | 2.8.x | Swagger UI 即"前后端交互接口设计"章节的直接素材 |
| 监控 | spring-boot-starter-actuator | Boot 内置 | 健康检查/指标端点，SpringBoot 特色 |
| 校验 | spring-boot-starter-validation | Boot 内置 | JSR-380 注解校验 + 全局异常统一返回 |
| 切面 | spring-boot-starter-aop | Boot 内置 | @RequiresPermission 鉴权切面（对位实验二 JDK 动态代理） |
| 缓存 | spring-boot-starter-cache + Caffeine | Boot 管理 | 权限缓存 @Cacheable，RBAC 变更 @CacheEvict |
| 事件/异步 | spring-boot-starter（Event/@Async） | Boot 内置 | 审计事件异步落库；导入任务线程池 |
| Excel | Apache POI（poi-ooxml） | 5.2.5 | 模板下载 + 解析导入 + 样式导出（延续实验三经验） |
| 密码 | PBKDF2WithHmacSHA256（JDK 自带） | — | 与实验二/三完全一致的 PasswordEncoder，形成"同一安全底座跨三代"叙事 |
| 日志 | SLF4J + Logback | Boot 内置 | logs/gradeboot.log 滚动 |

**明确不引入**：Spring Security（用自研 JWT + 拦截器 + 注解切面，延续实验二风格且报告可控）、Lombok（显式 getter/setter 便于报告展示与 zip 注释要求）、Redis（单体演示无需，Caffeine 足够）。

### 3.2 前端

| 分类 | 选型 | 版本 | 选型理由 |
| --- | --- | --- | --- |
| 框架 | Vue 3（Composition API） | 3.5.x | 国内生态主流、文档全；RBAC 动态路由/按钮指令实现成熟 |
| 构建 | Vite | 7.x | 秒级冷启动；proxy 解决开发期跨域 |
| 组件库 | Element Plus + @element-plus/icons-vue | 2.10.x | 表格/表单/树/上传组件齐全，深浅主题原生支持 |
| 状态 | Pinia | 3.x | 登录态/权限集/未读数三类 store；localStorage 持久化 |
| 路由 | Vue Router | 4.5.x | history 模式 + addRoute 动态路由 + 路由守卫 |
| HTTP | Axios | 1.x | 拦截器注入 Bearer；401 单飞刷新队列重放 |
| 图表 | ECharts | 5.6.x | 直方图/雷达/大屏（延续实验三） |
| 语言 | JavaScript（非 TS） | — | 降低构建摩擦；报告重心在架构而非类型系统 |

**备选预案**：React 18 + Ant Design（叙事相同）；若 npm 网络异常，`package-lock.json` 提交后可离线重装，或迁移到无中文路径构建（见附录 A 坑 9）。

### 3.3 版本兼容红线（implement M0 统一锁定）

- MyBatis-Plus 必须用 `mybatis-plus-spring-boot3-starter`（旧 starter 与 Boot3 不兼容，启动即报）；
- jjwt 0.12 的 API 与 0.11 完全不同（`Jwts.parser().verifyWith(key)`），文档以 0.12 为准；
- Node ≥ 20（本机 v24），Vite 7 要求 Node 20.19+/22.12+。

---

## 4. 总体架构

### 4.1 软件架构（前后端分离分层）

```
┌──────────────────────── 浏览器 SPA（gradeboot-ui, Vite 构建） ───────────────────────┐
│  Vue Router(动态路由) + Pinia(auth/permission/notify) + Element Plus + ECharts      │
│  Axios 拦截器：请求注入 Bearer ←→ 响应 401 单飞 refresh → 重放                       │
└─────────────────────────────── HTTPS/HTTP · JSON ──────────────────────────────────┘
                                        │  /api/**
┌─────────────────────────────── SpringBoot 后端（gradeboot, :8080） ──────────────────┐
│ 接入层  JwtAuthInterceptor(登录态) → PermissionInterceptor(菜单/URL 级)              │
│         + Spring AOP PermissionAspect(@RequiresPermission 操作级)                    │
│ 控制层  @RestController ×N（统一返回体 Result<T>，@Valid JSR-380 校验）              │
│ 业务层  Service ×模块 ─┬ 策略: ScorePolicy(权重)/SimulateStrategy(生成)/GpaPolicy    │
│                        ├ 事件: ApplicationEventPublisher → @Async AuditListener     │
│                        ├ 任务: @Async ThreadPoolTaskExecutor(Excel 导入)             │
│                        ├ 缓存: @Cacheable authorizationCache(Caffeine)              │
│                        └ 推送: SseEmitter 注册表 + 心跳（成绩发布实时通知）           │
│ 持久层  MyBatis-Plus BaseMapper + 分页插件 + 自动填充 → HikariCP → MySQL(gradeboot_db)│
│ 横切    @RestControllerAdvice 全局异常 · Actuator · springdoc OpenAPI               │
└─────────────────────────────────────────────────────────────────────────────────────┘
```

### 4.2 部署架构（两种形态，报告作对比论述）

```
开发期：Vite Dev Server(:5173) --proxy /api--> SpringBoot(:8080) --JDBC--> MySQL(:3306)
        （前端热更新，跨域由 proxy 化解，前后端可独立重启）
生产形态A（一键演示）：npm run build → dist/ 拷入 SpringBoot static/
        → 单 jar 内嵌 Tomcat 同时服务 SPA 与 API（同源，无 CORS）；
        history 路由 404 由 SPA fallback（forward /index.html）化解
生产形态B（企业正统，报告论述）：Nginx 静态托管 dist + /api 反向代理 → SpringBoot 集群 → MySQL
```

### 4.3 一次典型请求的生命周期

```
学生端点击"我的成绩单" → Vue Router 命中动态路由 /mine/scores（MENU 权限 my:score）
  → Pinia 取 auth store token → Axios GET /api/my/scores?page=1
  → 请求拦截器注入 Authorization: Bearer <accessToken>
  → SpringBoot: JwtAuthInterceptor 验签 → UserContext(ThreadLocal) 注入 LoginUser
  → PermissionInterceptor 校验 MENU 级 → AOP PermissionAspect 校验 my:score
  → MyScoreController → ScoreService.listMine(studentId)（数据权限：强制 student_id=?）
  → MyBatis-Plus 分页插件 SELECT ... JOIN biz_class/biz_course + RANK() 窗口函数取名次
  → Result<PageResult<MyScoreVO>> JSON
  → 前端响应拦截器校验 code → 渲染表格（名次列高亮）→ ElMessage / 组件刷新
  （若 accessToken 过期：响应 401 → 拦截器单飞 POST /api/auth/refresh → 重放原请求）
```

### 4.4 工程结构（双工程）

```
实验四/
├── plan.md / implement.md          # 本文档与施工规范
├── gradeboot/                      # 后端（Maven，jar 打包，内嵌 Tomcat）
│   ├── pom.xml / build.bat / run.bat / stop.bat
│   ├── sql/schema.sql, data.sql    # 幂等建表 + 种子数据
│   └── src/main/java/com/cqu/gradeboot/...
└── gradeboot-ui/                   # 前端（Vite + Vue3，npm 构建）
    ├── package.json / vite.config.js / build-ui.bat
    └── src/{main.js, router, stores, api, layout, views, components, directives, utils}
```

---

## 5. 功能设计

### 5.1 模块与 API 规划（权威表，权限码=模块:操作）

REST 约定：`GET /api/<模块>` 分页列表（query 参数）、`POST /api/<模块>` 新增、`PUT /api/<模块>/{id}` 修改、`DELETE /api/<模块>/{id}` 删除；特殊动作用 POST 子路径（`/api/scores/publish`）。

| API | 方法 | 权限码 | 可见角色 |
| --- | --- | --- | --- |
| /api/auth/captcha | GET | 公开 | — |
| /api/auth/login · /refresh · /logout | POST | 公开/携带 refresh/登录即可 | — |
| /api/auth/me | GET | 登录即可 | 全部 |
| /api/dashboard/stats | GET | dashboard:view（实现口径：登录级码，三角色全授，按数据范围裁剪） | 全部 |
| /api/students | CRUD | student:list/:create/:update/:delete | ADMIN（TEACHER 仅 :list 只读名册） |
| /api/teachers | CRUD | teacher:list/:create/:update/:delete | ADMIN（TEACHER 仅 :list） |
| /api/courses | CRUD | course:list/:create/:update/:delete | ADMIN（TEACHER 仅 :list） |
| /api/classes | CRUD | class:list/:create/:update/:delete | ADMIN（TEACHER 仅 :list 看任教班） |
| /api/selects | GET/POST/DELETE | select:list/:select/:drop | ADMIN、STUDENT(本人)、TEACHER(仅 :list 管理视图)；GET 子路径 /mine /available 同 select:list |
| /api/classes/{id}/scores | GET/PUT | score:list/:edit | TEACHER(任教)/ADMIN |
| /api/scores/generate · /publish | POST | score:generate/:publish | TEACHER |
| /api/scores/template · /import | GET/POST | score:import | TEACHER |
| /api/scores/export | GET | score:list（实现口径：导出只读复用查询码） | TEACHER |
| /api/tasks/{id} · /api/tasks | GET | rbac:task（本人任务可查） | TEACHER/ADMIN |
| POST /api/tasks/{taskNo}/cancel | POST | rbac:task（本人/ADMIN） | TEACHER/ADMIN |
| /api/stats/class/{id} · /api/stats/radar/{sid} | GET | stats:view | TEACHER/ADMIN |
| /api/stats/bigscreen | GET | stats:view | TEACHER/ADMIN |
| /api/rank/class/{id} | GET | rank:view | TEACHER/ADMIN |
| /api/rank/gpa（我的 GPA 排名） | GET | my:score | STUDENT |
| /api/warnings | GET/PUT | warn:view/:handle | TEACHER/ADMIN |
| /api/my/scores · /api/my/rank | GET | my:score | STUDENT |
| /api/notifications · /api/notifications/stream(SSE) | GET/SSE | notify:view（只看本人） | 全部 |
| /api/auth/sse-token | GET | 登录即可（SSE 专用 5 分钟短时 token） | 全部 |
| /api/profile · /api/profile/password | GET/PUT | profile:view（实现口径：登录级码，三角色全授） | 全部 |
| /api/rbac/users · roles · permissions · resources | CRUD | rbac:user/:role/:perm/:res | ADMIN |
| /api/rbac/audits · /api/rbac/tasks | GET | rbac:audit/:task | ADMIN |
| /actuator/health,metrics | GET | rbac:metrics | ADMIN |
| /swagger-ui.html · /v3/api-docs | GET | rbac:metrics | ADMIN |

> URL 级映射说明：URL → 权限码的映射以 `security/PermissionInterceptor` 代码规则表为**单一事实源**（本表为设计口径）；`sys_resource` 表仅用于 M3 资源管理功能演示与资源级校验，不承载 URL 映射。

### 5.2 RBAC 三级控制（实验二模型，Spring 化重写）

1. **菜单级**：登录后 `GET /api/auth/me` 返回 MENU 权限树 → 前端 permission store 生成**动态路由**（addRoute）与侧边菜单——无权限的页面在路由表中根本不存在（比实验三"藏菜单"更强，直输 URL 也没路由可跳）；
2. **URL 级**：后端 PermissionInterceptor 按 §5.1 映射校验，无权限返回 403 JSON `{code:403}`；
3. **按钮/数据级**：
   - 按钮：前端 `v-permission="'score:edit'"` 指令，无权限的按钮不渲染；
   - 数据范围（ALL/SELF/NONE 迁移）：TEACHER 强制 `teacher_id=?`、STUDENT 强制 `student_id=?`，越权 ID 直接 403；
   - 操作级：Service/Controller 方法上 `@RequiresPermission("score:edit")` 由 **Spring AOP 切面**强制校验（对位实验二 JDK 动态代理，报告重点对照）。

### 5.3 认证设计（JWT 双 token）

- **登录**：验证码校验 → PBKDF2 比对 → 签发 accessToken（HS256，2h，claims：uid/username/roles）+ refreshToken（7 天，随机 256bit，**只存 SHA-256 哈希**入库 sys_login_token）；
- **续期**：401 → 前端单飞 POST /api/auth/refresh → 旧 refresh 旋转作废、签发新对（防重放）；**60 秒幂等窗口**：窗口内旧 refresh 复用返回**同一新对**（多标签页良性并发），logout/窗口过期/跨重启后复用判真重放 → 吊销全部会话并 423（implement.md 坑 28）；
- **注销**：吊销 refresh 记录 + 前端清 Pinia/localStorage；
- **锁定**：连续 5 次失败锁 10 分钟（实验二迁移）；验证码失败同样计数；
- **SSE 鉴权**：EventSource 不能带 header → `/api/notifications/stream?access_token=<短时JWT>`，仅校验 access token 有效性（报告安全设计章节论述取舍）。

### 5.4 业务流程（实验一迁移 + 排名增强）

- 成绩四分项：平时/期中/实验/期末，权重 20%+20%+20%+40%（策略类，实验课可切策略演示）；
- 分阶段录入 → 一键模拟生成（迁移实验一随机策略）→ 全部录入后计算总分与等级 → 教师发布 → 学生端可见并收到 SSE 通知；
- **课程排名**：`RANK() OVER (ORDER BY total DESC)` 计算教学班内名次，学生成绩单显示"第 N 名 / 共 M 人"（发布后才可见，草稿期隐藏）；
- **GPA 排名**：绩点映射（90-100→4.0 …），按学分加权求 GPA，行政班内排名；学生可见自己名次与相邻区间（隐私口径：学生只见自己，管理员见全表）；
- 统计分析：总分直方图、平均分/及格率/优秀率卡片、分数段人数表、四分项雷达（个人 vs 班级均值）、班级对比大屏（深色全屏）。

---

## 6. 数据库设计（单库 gradeboot_db）

### 6.1 表清单（16 张）

| 表 | 说明 | 来源 |
| --- | --- | --- |
| sys_user / sys_role / sys_permission / sys_resource / sys_user_role / sys_role_permission / sys_audit_log | RBAC 七表，结构沿用实验二/三 | 实验二迁移 |
| biz_student / biz_teacher / biz_course / biz_class / biz_score / biz_task | 业务六表，结构沿用实验三 | 实验一迁移 |
| sys_login_token | refreshToken 哈希、过期时间、旋转/吊销标记（**新增**） | JWT 双 token |
| sys_notification | 站内通知：user_id、title、content、type、已读标记（**新增**） | 通知中心 |
| biz_warning | 学业预警快照：student_id、类型(课程不及格/GPA 偏低)、级别、内容、处理状态（**新增**） | 预警中心 |

关系与实验三一致：biz_class →1 course/1 teacher；biz_score UNIQUE(student_id, class_id)；biz_student.user_id → sys_user。逻辑外键不设物理 FK，便于幂等重建。**DDL 全文见 implement.md M1。**

### 6.2 种子数据

- 账号：admin/Admin@123（ADMIN）、t001/Teacher@123（TEACHER，绑定教师"张伟"）、s001/Student@123（STUDENT，绑定学生"李明"）；
- 权限树 + 三角色绑定（§5.1 全部权限码）+ 数据范围（TEACHER=SELF、STUDENT=SELF、ADMIN=ALL）；
- 演示数据：8 门课、2 名教师、30 名学生（2 个行政班）、6 个教学班、成绩已生成且已发布（保证排名/雷达/预警/大屏首开有数据）、若干通知与预警样例。

---

## 7. 特色功能清单（报告"创新点"素材，共 23 条）

优先级：**P0 必做核心**；P1 尽量完成；P2 时间富余冲刺。**P0 完成前不动 P2；砍单从 P2 往上砍。**

### 7.1 架构与安全（实验二成果的 Spring 化演进）

| # | 特色 | 一句话描述 | 优先级 |
| --- | --- | --- | --- |
| 1 | JWT 双 token 无状态认证 | access 2h + refresh 7d 轮换/吊销，401 单飞静默续期 | P0 |
| 2 | Spring AOP 注解鉴权 | @RequiresPermission 切面，对位实验二 JDK 动态代理 | P0 |
| 3 | 权限缓存 Spring Cache + Caffeine | @Cacheable 用户权限集，RBAC 变更 @CacheEvict 即时失效 | P0 |
| 4 | 数据权限范围过滤 | 教师只见自己班、学生只见本人，越权 403 | P0 |
| 5 | 动态路由 + 按钮指令 | 前端路由按 MENU 权限生成，v-permission 控按钮 | P0 |
| 6 | 全局异常 + 统一返回体 + JSR-380 | @RestControllerAdvice + Result<T> + @Valid | P0 |
| 7 | 登录安全闭环 | 验证码 + PBKDF2 + 失败锁定 + 审计留痕（实验二迁移） | P0 |
| 8 | CSRF 防护 | JWT 无 Cookie 天然免疫 CSRF，报告论述取舍理由 | —（论述点） |
| 9 | SSE 通道鉴权 | EventSource 无 header 的 token query 方案与安全取舍 | P1 |

### 7.2 业务智能与可视化（实验一业务 + 新料）

| # | 特色 | 一句话描述 | 优先级 |
| --- | --- | --- | --- |
| 10 | **课程排名查询** | RANK() 窗口函数，学生成绩单显示"第 N 名/共 M 人" | P0 |
| 11 | **GPA 与班级排名** | 学分加权绩点 + 行政班排名，学生可见自己名次与区间 | P0 |
| 12 | **学业预警中心** | 不及格/GPA 偏低自动预警快照 + 处理状态流转 + 推送 | P0 |
| 13 | 四分项雷达图 | 个人能力画像（四分项 vs 班级均值），ECharts radar | P0 |
| 14 | 可视化统计 + 班级对比大屏 | 直方图/卡片/分数段表；深色全屏对比大屏 | P0/P1 |
| 15 | 成绩一键模拟生成 | 策略模式随机生成全班分项（实验一迁移，演示利器） | P0 |
| 16 | 深浅色主题 + 响应式 | Element Plus dark 主题切换 | P1 |

### 7.3 异步与事件驱动（实验二 BizTask 的 Spring 化）

| # | 特色 | 一句话描述 | 优先级 |
| --- | --- | --- | --- |
| 17 | **Excel 模板导入导出** | POI 模板下载 → 上传校验 → @Async 导入 → 进度轮询 | P0 |
| 18 | Spring Event 异步审计 | ApplicationEventPublisher + @Async 监听落库（含耗时） | P0 |
| 19 | @Async 任务线程池 | ThreadPoolTaskExecutor + 任务表进度/结果摘要 | P0 |
| 20 | SSE 通知中心 | 成绩发布即时推送 + 未读红点 + 心跳保活 | P1 |

### 7.4 工程化与可观测（SpringBoot 特色）

| # | 特色 | 一句话描述 | 优先级 |
| --- | --- | --- | --- |
| 21 | OpenAPI 接口文档 | springdoc + Swagger UI 全接口在线调试（报告 §7 素材） | P0 |
| 22 | Actuator 健康与指标 | /actuator/health,metrics，管理员可见 | P0 |
| 23 | JUnit5 + MockMvc 核心用例 | 登录/鉴权/成绩发布核心链路自动化测试 | P1 |

---

## 8. 设计模式使用点（报告第 4 点素材）

| 模式 | 落点 |
| --- | --- |
| 前后端分离 + REST | API 契约先行（OpenAPI），双工程独立演进 |
| 代理（Spring AOP） | PermissionAspect 对 @RequiresPermission 方法织入鉴权（vs 实验二手写 JDK 动态代理） |
| 观察者 | ApplicationEventPublisher → AuditEventListener（@Async） |
| 策略 | ScorePolicy（权重）/ SimulateStrategy（生成）/ GpaPolicy（绩点映射），工厂按课程类型切换 |
| 模板方法 | MyBatis-Plus BaseMapper 固定 CRUD 骨架（vs 实验二 AbstractJdbcDao）；AbstractScorePolicy |
| 工厂 | Spring IoC 容器本身（超级工厂）；ScorePolicyFactory |
| 单例 | Spring Bean 默认 singleton 作用域（讲 Bean 生命周期替代手写单例） |
| 建造者 | jjwt 的 `Jwts.builder()` 链式构建 access token（三方库实战落点）；LoginUser/TokenPayload 不可变值对象 |
| 责任链 | 拦截器链 preHandle 顺序：Jwt → Permission（对位实验三 Filter 链） |
| 外观 | AuthorizationFacade：权限聚合/判定/菜单树统一入口（@Cacheable） |

---

## 9. SpringBoot 能力清单（报告"SpringBoot 详细使用说明"素材）

| SpringBoot 能力 | 本项目用法 |
| --- | --- |
| 起步依赖 starter | web/validation/aop/cache/data-mybatis-plus/actuator/test 共 9 个 |
| 自动装配 | DataSource/HikariCP、Jackson（日期格式、Long→String）、WebMvc 定制 |
| 配置体系 | application.yml + `application-dev.yml`/`application-prod.yml`（profile 切换）、@ConfigurationProperties（JwtProperties） |
| 内嵌容器 | 内嵌 Tomcat，jar 一键运行；SPA 静态资源托管 + fallback |
| 依赖注入 | 构造器注入、@Value/@ConfigurationProperties、条件装配 |
| AOP | @Aspect 切面（鉴权）+ @Async（审计/任务线程池隔离） |
| 事件 | ApplicationEventPublisher + @EventListener（审计） |
| 缓存抽象 | @EnableCaching + Caffeine CacheManager + @Cacheable/@CacheEvict |
| 数据访问 | MyBatis-Plus starter、分页插件、字段自动填充、逻辑删除开关 |
| 参数校验 | @Valid + @NotNull/@Size/@Pattern + MethodArgumentNotValidException 统一处理 |
| API 文档 | springdoc 自动生成 OpenAPI 3 文档 + Swagger UI |
| 监控 | Actuator 端点暴露控制（仅 health/metrics，权限保护） |
| 测试 | spring-boot-starter-test：JUnit5 + MockMvc 切片测试 |

---

## 10. 里程碑（详细施工步骤见 implement.md）

| 阶段 | 内容 | 验收 |
| --- | --- | --- |
| M0 | 双工程骨架：后端 SpringBoot 骨架 + 统一返回体/全局异常 + bat 三脚本；前端 Vite 骨架 + 登录空页 + 布局空壳；版本锁定 | 后端 `mvn package` 出 jar 可跑 /api/ping；前端 `npm run dev` 空页可开 |
| M1 | 数据层：schema.sql/data.sql（16 表 + 种子）+ MyBatis-Plus 配置（分页/填充）+ 实体 16 + Mapper + 建库脚本 | 启动自动建库建表灌种子；Swagger 可见 API |
| M2 | 认证鉴权全链路：JWT 双 token + 拦截器 + AOP 切面 + 权限缓存 + 验证码 + 数据权限工具 + CORS；前端登录页 + Axios 拦截器 + 动态路由 | 三角色登录菜单各异；直打 API 被拦；401 静默续期 |
| M3 | RBAC 管理模块：用户/角色/权限/资源/审计/任务 API + 页面（表格+抽屉表单+授权穿梭框） | CRUD 走通；缓存失效验证（改权→越权→授权→放行） |
| M4 | 业务管理模块：学生/教师/课程/教学班/选课 API + 页面 | 每模块增删改查走通；数据权限生效 |
| M5 | 成绩中心：分阶段录入/模拟生成/发布 + 排名（课程名次 + GPA）+ 统计/雷达 + 导出 | 教师录分→学生可见名次；图表正确 |
| M6 | Excel 导入导出 + 异步任务：模板下载→上传→@Async 导入→进度轮询→任务页 | 导入 30 行 xlsx 进度走完且数据正确 |
| M7 | 预警中心 + 通知中心(SSE) + Dashboard + 个人中心 + 大屏 + 主题切换 | 预警流转；发布成绩学生端即时收到红点 |
| M8 | OpenAPI/Actuator 收尾 + JUnit5/MockMvc 用例 + 全量功能回归 | 核心用例绿；回归清单全过 |
| M9 | 验收交付：报告 docx（13 项映射）+ 源码 zip（注释）+ MP4（真人配音 ≤20M）三件套 | 按模板成稿；QQ 浏览器实测可播 |

---

## 11. 报告章节与本项目产出映射（预排）

| 报告要求（第三部分 13 点） | 产出来源 |
| --- | --- |
| 1 软件功能 + 功能组织图 | plan §1/§5 + 功能组织图（PlantUML） |
| 2 创新点或特色 | plan §7（按实际完成勾选） |
| 3 总体设计思想 | plan §1.3 架构演进叙事 + §4 |
| 4 设计模式的使用 | plan §8 + 代码实例 |
| 5 程序结构/架构（代码组织/软件架构/部署架构/技术选型） | plan §3/§4/§4.4（双工程树）+ §4.2 部署架构图 |
| 6 主要执行流程图 | implement §4.3 生命周期 + 登录/导入/发布推送流程图（PlantUML） |
| 7 前后端交互接口设计 | §5.1 API 权威表 + OpenAPI 导出（Swagger UI 截图） |
| 8 安全设计 | §5.2/§5.3 三级鉴权 + JWT 双 token + PBKDF2 + 数据权限 + SSE 鉴权取舍 |
| 9 SpringBoot 详细使用说明 | plan §9 能力清单 + 关键配置/注解读码 |
| 10 实体类和数据库表设计 | §6 表清单 + implement M1 DDL + 实体清单 |
| 11 核心源代码及说明 | implement 各阶段关键代码摘录（AOP 切面/JWT/动态路由/导入任务） |
| 12 人工智能应用情况 | 开发实录（本 plan/implement 即 AI 辅助产物）+ 工具截图 |
| 13 其他 | M8 回归表 + 测试结果 |

---

## 12. 风险与已知坑（结合本机历史经验）

| 风险 | 规避 |
| --- | --- |
| bat 脚本编码 | 纯 ASCII + CRLF（历史坑）；`java` 输出加 `-Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8` |
| MyBatis-Plus 与 Boot3 | 必须 `mybatis-plus-spring-boot3-starter`；分页插件手动注册 |
| jjwt 0.12 API | 与 0.11 不同：`Jwts.parser().verifyWith(secretKey)`；密钥从 yml 注入 |
| npm 网络与中文路径 | npm install 失败换 npmmirror 源；仍异常则把 gradeboot-ui 迁到无中文临时路径构建（附录 A 坑 9） |
| Vite proxy 域名 | dev 代理 `/api` 与 `/v3/api-docs`；生产同源无 CORS，报告论述两种部署差异 |
| history 路由 404 | 生产形态必须加 SPA fallback（forward /index.html），排除 /api/**、/actuator、/v3/api-docs |
| SSE 与 JWT | EventSource 不能带 header → token 走 query 参数；心跳 30s 防代理断连 |
| Long 精度 | 全部主键 BIGINT 自增，id 传 JS 安全范围内；Jackson 统一 Long→String 兜底 |
| POI | XSSF（模板/导入量小）；导出用 SXSSF + dispose()；中文文件名 `filename*=UTF-8''` |
| 端口冲突 | run.bat 启动前检测 8080；stop.bat 按 PID 兜底 taskkill |
| 演示断网 | 全部依赖本地（npm 包打进 dist；Swagger/ECharts 无外链） |
| MP4 配音 | 720p 4-6 分钟、H.264 压缩 ≤20M；真人配音（禁 AI 音/禁 AI 视频）；QQ 浏览器实测 |
| 抄袭红线 | AI 章节如实记录；每类中文 Javadoc，zip 注释达标 |
| 数据库未启动 | run.bat 先跑 mysql-start.bat 并 ping 3306，失败给出友好提示 |
