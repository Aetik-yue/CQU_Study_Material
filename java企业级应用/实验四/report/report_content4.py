# -*- coding: utf-8 -*-
"""实验四报告内容：第三部分（实验过程或算法，13 项）。

迷你标记（gen_report4 渲染）：
  # / ## / -    标题/小标题/列表项
  [[TABLE ... ]]  表格（首行表头；T: caption；w: 列宽 cm，| 分隔）
  [[CODE ... ]]   字面代码块
  [[CODE:key]]    从源码抽取（gen_report4.code_from_source）
  [[FIG name|caption|width_cm]]
"""

CONTENT = r'''
# 1. 软件功能

本系统是"学生成绩管理 + RBAC 权限"领域的前后端分离 Web 应用：后端 SpringBoot 只提供 `/api/**` RESTful JSON 接口，前端 Vue 3 单页应用独立构建，通过 HTTP + JWT 双 token 与后端交互。系统内置三种角色，同一套 SPA 按权限呈现完全不同的功能面：

[[TABLE
T: 表 1-1 角色与功能边界
w: 2.6|3.2|8.2
角色 | 账号（演示） | 功能边界
ADMIN（管理员） | admin / Admin@123 | 系统管理（用户/角色/权限/资源/审计/异步任务、Swagger 接口文档、Actuator 监控）；全业务数据管理（学生/教师/课程/教学班名册、选课记录）
TEACHER（教师） | t001 / Teacher@123 | 我的教学班：分阶段录入成绩、一键模拟生成、Excel 模板下载/批量导入/导出、成绩发布；班级统计、四分项雷达、班级对比大屏、成绩排名；学业预警处理。名册为只读视角
STUDENT（学生） | s001 / Student@123 | 选课/退课（容量与重复校验）；我的成绩单（含名次）；GPA 排名（邻位姓名脱敏）；通知中心（SSE 实时推送）；个人中心（资料/修改密码）
]]

同一套页面，不同角色登录后左侧菜单与路由**动态生成**（按 RBAC 的 MENU 权限），按钮级操作由 `v-permission` 指令控制，数据范围按角色过滤（教师只见任教班、学生只见本人）——菜单、URL、按钮、数据四级防护与后端三级鉴权（登录态 → URL 级 → 操作级）一一对应。

[[FIG 01-func-org.png|图 1-1 系统功能组织图|14.5]]

系统主要界面如下（三角色实测**全页截图**，页面完整不裁切；学籍公文视觉体系 + 全局深浅主题切换）：

[[FIG s01_login.png|图 1-2 登录页（藏青证书内框 + 校徽圆章 + 米色学籍卡）|12.0]]
[[FIG s03_dashboard.png|图 1-3 管理员仪表盘（公文头卡 + 金顶线统计卡 + 近 7 日趋势）|12.0]]
[[FIG s20_student_dashboard.png|图 1-4 学生仪表盘（按角色差异化裁剪 + 我的学业预警区）|12.0]]
[[FIG s04_users.png|图 1-5 用户管理（公文目录侧栏 + 藏青横带头部 + 表格页）|12.0]]
[[FIG s13_score_center.png|图 1-6 成绩中心（四分项行内编辑、小结行、草稿/已发布状态）|12.0]]
[[FIG s14_score_editing.png|图 1-7 成绩行内编辑即存（blur 触发 PUT，总分/等级由后端重算回显）|12.0]]
[[FIG s19_import_progress.png|图 1-8 Excel 异步导入进度面板（进度轮询 + 成功/失败计数 + 协作式取消）|12.0]]
[[FIG s15_stats.png|图 1-9 班级统计分析（藏青直方图 + 分数段表 + 四分项雷达）|12.0]]
[[FIG s17_bigscreen.png|图 1-10 班级对比大屏（DataV 边框装饰 + Top10 轮播 + 扫描线）|12.0]]
[[FIG s18_warnings.png|图 1-11 学业预警中心（级别/类型/状态筛选与流转处理）|12.0]]
[[FIG s22_rank_gpa.png|图 1-12 学生 GPA 排名（衬线大数字 + 名次圆章 + 邻位脱敏）|12.0]]
[[FIG s21_mine_scores.png|图 1-13 学生我的成绩单（名次列徽章"第 N 名/共 M 人"）|12.0]]
[[FIG s23_select_cards.png|图 1-14 我要选课（容量进度条 + 余量语义色 + 选课/退课）|12.0]]
[[FIG s24_notify_center.png|图 1-15 通知中心（SSE 实时推送 + 未读脉冲 + 已读管理）|12.0]]

# 2. 创新点或特色

本项目的特色按四个层面组织（完整 23 条清单及优先级见 plan.md §7，均经冒烟/JUnit 实证）：

## 2.1 架构与安全层面

- **JWT 双 token 无状态认证 + 60 秒幂等旋转窗口**：access 2h + refresh 7d（只存 SHA-256 哈希）；刷新采用 CAS 旋转 + 幂等窗口——多标签页良性并发复用返回**同一新对**，logout 后/窗口过期/跨重启复用判真重放并吊销全部会话（423 + 安全审计）；
- **三级鉴权 + 双登记纪律**：登录态（JwtAuthInterceptor）→ URL 级（PermissionInterceptor 规则表，特例规则顺序敏感）→ 操作级（`@RequiresPermission` 注解 + Spring AOP 切面）；新增端点必须在规则表与注解**两处同码登记**，并由 `PermissionRulesConsistencyTest` 反射断言把纪律机制化；
- **权限缓存三档失效**：AuthorizationFacade 以 `@Cacheable` 聚合用户权限（角色继承链 ∪），变更时按影响面精确选择 evictUser / evictUsers / evictAllUsers——演示中"授权后同 token 免重登立即生效"（冒烟 check 7 实证）；
- **数据权限**：DataScope 枚举（ALL/SELF/NONE）+ DataScopeResolver 统一判定，教师强制任教班、学生强制本人，越权 403 且审计留痕；
- **登录安全闭环**：Java2D 验证码（一次性消费）+ PBKDF2 加盐哈希 + 5 次失败锁 10 分钟 + 用户不存在时与 DUMMY_HASH 恒定代价比对（消除账号枚举时序侧信道）。

## 2.2 业务智能层面

- **策略模式成绩计算**：DefaultScorePolicy（20/20/20/40）与 ExperimentScorePolicy（15/15/30/40）共用 AbstractScorePolicy 模板方法，按课程类型工厂切换；总分/等级后端重算，前端只读；
- **排名查询（窗口函数）**：`RANK() OVER (PARTITION BY class_id ORDER BY total DESC)` 计算教学班名次；学生成绩单名次与教师端班级排名两条独立查询路径结果一致；**草稿行名次恒为 null**（隐私口径）；
- **GPA 学分加权排名**：十档绩点映射 + 按学分加权，邻位同学姓名脱敏（张*）；
- **学业预警中心**：成绩发布事件扇出驱动 WarningEvaluator——单科 <60 → COURSE_FAIL(HIGH)，行政班 GPA <2.0 → GPA_LOW(MID)，幂等 upsert + 仅新建/级别变化才推送（防重复发布重复 toast）；
- **一键模拟生成**：正态分布（μ=75 σ=12 截断 40-98）生成全班分项，仅作用于草稿行，便于演示与压测。

## 2.3 异步与事件驱动层面

- **四线程池隔离**：audit / task / notify / warn 四池全部 CallerRunsPolicy 降级，队列满不丢任务、不打穿业务；
- **事件三通道**：审计（事务内可吞旁路）、成绩发布与任务完成（AFTER_COMMIT 业务承诺，失败 log.error 但不阻断已提交主流程）；事件体系经终审核实为**无环 DAG**（成绩发布扇出到通知、预警两个叶子消费者）；
- **SSE 通知中心**：注册表 + 30s 心跳 + 账号粒度驱逐（登出/改密即时断流）；EventSource 专用 5 分钟短时 token（URL 暴露面从 2h 收敛到 5min）；
- **Excel 异步导入**：模板下载 → multipart 即返 taskNo → 异步逐行 upsert（失败隔离）→ 进度轮询 → 协作式取消 → 完成通知，全链路冒烟实证（成功 5/失败 3 含三种失败原因）。

## 2.4 工程化层面

- **OpenAPI 十组分组 + Bearer 安全方案**：Swagger UI 可直接带 token 调试受保护接口（接口设计章节素材）；Actuator 健康/指标端点受 rbac:metrics 保护，生产 profile 关闭文档；
- **测试体系**：55 例 JUnit（JWT/策略/GPA/任务 CAS/预警评估/双登记一致性 + 两条 MockMvc 核心链路）+ 7 个冒烟脚本约 108 断言 + 一键回归脚本；
- **学籍公文视觉体系（M11 重构）**：先行版本曾采用"极光渐变 + 玻璃拟态"方案，经"AI 生成 UI 同质化"调研（紫渐变/玻璃卡/均匀卡片海为模型中位数输出的典型特征）后整体重构为公文语言——藏青 #16233C / 金线 #A98B2F / 朱砂印 #A2352C / 米色纸面 #F8F4E9 四色令牌，标题启用思源宋体（离线回退宋体），**零渐变、零玻璃、圆角收敛 0~3px**；登录页为证书式金线内框 + 校徽圆章 + 米色学籍卡；侧栏为米色公文目录（活动项朱砂左条），头部为藏青横带；统计卡金顶线 + 衬线大数字 + 数字滚动；图表统一藏青/金双系列且文字色随主题重绘；大屏换金线 DataV 边框；"已发布 / 名次"以朱砂双线章与金圈章呈现；danger 语义色全套换朱砂印色。EP 主色与派生变量仍按浅/深双套成组覆盖，动效保留 prefers-reduced-motion 降级。

# 3. 总体设计思想

## 3.1 架构演进：四场实验的同一条主线

本实验是课程实验链的第四环，设计思想上刻意采用**架构演进**叙事——同一业务域（学生成绩管理）+ 同一安全底座（RBAC），从控制台到前后端分离逐代升级：

[[TABLE
T: 表 3-1 实验一至实验四架构演进对比
w: 2.2|3.0|3.0|3.4|2.4
维度 | 实验一（控制台） | 实验二（控制台） | 实验三（JSP 单体） | 实验四（本项目）
语言形态 | 纯 Java | Maven + JDBC | Servlet/JSP | SpringBoot 3.5 + Vue 3
视图技术 | ANSI TUI | ANSI TUI | JSP 服务端渲染 | SPA 组件化 + 动态路由
会话认证 | 无 | 进程内登录态 | HttpSession | JWT 双 token
鉴权织入 | 无 | JDK 动态代理 | Filter 链 | 拦截器链 + Spring AOP
ORM | 文件存储 | 自研 JdbcTemplate | 自研 JdbcTemplate | MyBatis-Plus
]]

## 3.2 设计原则

1. **契约先行**：plan.md/implement.md 双文档先行（后者为施工级规范），前后端契约由编排端逐字段钉死（VO 字段名/权限码/错误码），从根上消除并行施工的契约漂移；
2. **安全默认**：越权统一 403 不区分"不存在与无权"（防探测）、草稿数据对学生不可见、密码哈希不进 SQL、审计旁路不阻断业务；
3. **单一事实源**：URL→权限码以规则表为唯一来源；任务/成绩状态字面量收口为枚举；线程池参数配置化；
4. **可验证性**：每个功能点都有对应的冒烟断言或 JUnit 用例，测试数据清理保证种子纯净可重复。

# 4. 设计模式的使用

[[TABLE
T: 表 4-1 设计模式落点（全部有代码实例）
w: 2.8|5.0|5.8
模式 | 落点 | 说明
前后端分离 + REST | API 契约先行（OpenAPI） | 双工程独立构建、独立演进
代理（Spring AOP） | PermissionAspect | @RequiresPermission 注解鉴权，对位实验二 JDK 动态代理
观察者 | 事件三通道 | AuditEventListener / ScorePublishedListener / TaskCompletedListener
策略 | ScorePolicy 家族 + SimulateStrategy + GpaPolicy | 权重策略按课程类型工厂切换；绩点映射可替换
模板方法 | AbstractScorePolicy.total() | 固定"null 检查→加权→setScale"骨架，weights() 为抽象钩子
工厂 | ScorePolicyFactory + Spring IoC | 策略选择；容器作为超级工厂
单例 | Spring Bean 默认 singleton | ConfigManager 等手写单例进化为容器托管
建造者 | jjwt Jwts.builder() + LoginUser/TokenPayload 不可变值对象 | token 链式构建
责任链 | 拦截器链 order 1→2 | JwtAuth → Permission，顺序显式注册
外观 | AuthorizationFacade | 权限聚合/判定/菜单树/缓存失效统一入口
]]

# 5. 程序的结构或者架构

## 5.1 代码组织结构

后端 `gradeboot/`（203 个 Java 文件，约 29,600 行）按领域分包：`common`（统一返回体/错误码）、`config`（MyBatis-Plus/Jackson/异步/OpenAPI 等配置）、`security`（JWT/拦截器/切面/验证码/锁定）、`support`（AuthorizationFacade/MenuNode）、`auth`（登录认证）、`rbac`（用户/角色/权限/资源/审计/任务六模块）、`biz`（学生/教师/课程/教学班/选课/成绩/预警 + DataScopeResolver）、`stats`、`task`（写侧状态机）、`notify`（SSE）、`event`、`excel`、`strategy`。前端 `gradeboot-ui/` 按 `api / components / directives / layout / router / stores / utils / views` 组织，20 个 MENU 路径全部指向真实页面。双工程详细目录树见 gradeboot/README.md。

## 5.2 软件设计架构

[[FIG 02-architecture.png|图 5-1 软件架构图（前后端分离 · SpringBoot 分层）|14.0]]

## 5.3 部署架构

系统支持两种部署形态：开发期 Vite Dev Server（:5173）代理 `/api` 到 SpringBoot（:8080）；生产形态 A 用单 jar 内嵌 Tomcat 同时服务 SPA 静态资源与 API（同源无 CORS，课程演示一键跑通）；生产形态 B 为 Nginx 静态托管 + 反向代理到 SpringBoot 集群的企业形态。

[[FIG 03-deploy.png|图 5-2 部署架构图（开发期 + 生产双形态）|13.5]]

## 5.4 技术选型

[[TABLE
T: 表 5-1 后端技术选型
w: 3.2|3.4|7.4
分类 | 选型（版本） | 选型理由
框架 | SpringBoot 3.5.7 | 课程要求核心；自动装配/内嵌容器/Actuator 提供开箱即用的工程能力
数据访问 | MyBatis-Plus 3.5.12 | 国内企业主流；BaseMapper 零 SQL CRUD + 分页插件 + 字段自动填充；注解 SQL 承载窗口函数
认证 | jjwt 0.12.6 | 无状态 JWT 是前后端分离标准答案；双 token + 轮换/重放检测
缓存 | Caffeine（Spring Cache） | 权限缓存本地化，无需 Redis；@Cacheable/@CacheEvict 声明式失效
接口文档 | springdoc-openapi 2.8.9 | OpenAPI 3 自动生成 + Swagger UI 在线调试
数据库 | MySQL 8.4（便携版） | 延续实验二/三；utf8mb4；窗口函数支持排名 SQL
连接池 | HikariCP（Boot 内置） | 延续前三实验选型
Excel | Apache POI 5.2.5 | 模板下载/解析导入/样式导出
]]
[[TABLE
T: 表 5-2 前端技术选型
w: 3.2|3.4|7.4
分类 | 选型（版本） | 选型理由
框架 | Vue 3.5（Composition API） | 国内生态主流、文档全；RBAC 动态路由/按钮指令实现成熟
构建 | Vite 7.3 | 秒级冷启动；proxy 化解开发期跨域
组件库 | Element Plus 2.14 | 表格/表单/树/上传组件齐全，深浅主题原生支持
状态 | Pinia 3.0 | auth/permission/notify 三 store；localStorage 持久化
路由 | Vue Router 4.6 | history 模式 + addRoute 动态路由 + 路由守卫
HTTP | Axios 1.21 | 拦截器注入 Bearer；401 单飞刷新重放
图表 | ECharts 5.6 | 直方图/雷达/大屏，按需注册控制主包体积
视觉/动效 | 自研设计令牌 + Noto Serif SC + DataV 1.7 + canvas-confetti | 学籍公文设计语言：藏青/金/朱砂/米色令牌、衬线公文标题、印章元素、EP 变量双主题成组覆盖、数字滚动与克制动效；DataV 金线仅按需引入大屏页（懒加载块）
]]

# 6. 程序主要执行流程图

一次典型请求的生命周期：浏览器点击页面 → Vue Router 命中动态路由 → Pinia 取 token → Axios 注入 `Authorization: Bearer` → 后端 JwtAuthInterceptor 验签并构建 LoginUser（权限走 Caffeine 缓存）→ PermissionInterceptor URL 级校验 → @RestController 接收（@Valid 校验）→ Service 业务规则（数据权限过滤/审计发布）→ MyBatis-Plus 分页查询 → MySQL → Result 统一返回体 → 前端响应拦截器按 code 分发（401 触发单飞刷新）。三个核心业务流程的时序如下：

[[FIG 04-seq-login.png|图 6-1 登录与 401 静默续期时序图|12.0]]
[[FIG 05-seq-publish.png|图 6-2 成绩发布事件扇出时序图（AFTER_COMMIT · 无环 DAG）|12.5]]
[[FIG 06-seq-import.png|图 6-3 Excel 批量导入异步任务时序图（协作式取消）|12.5]]

# 7. 前后端交互接口设计

## 7.1 REST 约定

- 统一前缀 `/api`；`GET 分页列表 / POST 新增 / PUT /{id} 修改 / DELETE /{id} 删除`；动作类用 POST 子路径（如 `/api/scores/publish`）；
- 统一返回体 `Result{code, message, data}`（code=0 成功）；分页返回 `PageResult{records, total, size, current}`；
- 错误码收敛于 ErrorCode 枚举：400 参数错误 / 401 未登录 / 403 越权 / 404 不存在 / 405 方法不支持 / 409 冲突（唯一约束/容量满/重复选课）/ 423 登录锁定 / 500 服务异常；框架异常（404/405/请求体解析失败/唯一约束冲突）由 @RestControllerAdvice 统一转为对应 JSON；
- 主键 Long 全局序列化为字符串（防 JS 精度丢失），分页计数/名次等数值语义字段用自研 NumberRawSerializer 字段级豁免（坑 25）。

## 7.2 API 权威表（节选，完整 34 行见 plan.md §5.1）

[[TABLE
T: 表 7-1 核心 API 与权限码（权限码 = 模块:操作）
w: 4.6|1.6|3.4|4.4
端点 | 方法 | 权限码 | 可见角色
/api/auth/captcha · login · refresh · logout | POST | 公开/携带 refresh | —
/api/auth/me | GET | 登录即可 | 全部
/api/auth/sse-token | GET | 登录即可（SSE 5 分钟短 token） | 全部
/api/students | CRUD | student:list/:create/:update/:delete | ADMIN（TEACHER 仅 list）
/api/classes/{id}/scores | GET/PUT | score:list/:edit | TEACHER（任教）/ADMIN
/api/scores/generate · publish | POST | score:generate/:publish | TEACHER
/api/scores/template · import | GET/POST | score:import | TEACHER
/api/rank/class/{id} · /api/rank/gpa | GET | rank:view / my:score | TEACHER·ADMIN / STUDENT
/api/my/scores · /api/my/radar | GET | my:score | STUDENT
/api/stats/class/{id} · bigscreen · radar | GET | stats:view | TEACHER/ADMIN
/api/warnings | GET/PUT | warn:view/:handle | TEACHER/ADMIN
/api/notifications · /stream(SSE) | GET/SSE | notify:view（本人） | 全部
/api/tasks/{taskNo} · cancel | GET/POST | rbac:task（本人/ADMIN） | TEACHER/ADMIN
/api/rbac/users · roles · permissions · resources | CRUD | rbac:user/:role/:perm/:res | ADMIN
/api/rbac/audits · tasks | GET | rbac:audit/:task | ADMIN
/actuator/health,metrics · /swagger-ui.html | GET | rbac:metrics | ADMIN
]]

## 7.3 接口文档与联调

springdoc 自动生成 OpenAPI 3 文档（十组分组 + Bearer 安全方案），Swagger UI 可直接携带 token 在线调试受保护接口——接口契约即文档，前后端联调以 `/v3/api-docs` 为唯一事实源。受 rbac:metrics 保护，评阅时可用 admin 账号登录后通过请求头注入扩展或 curl 访问：

[[FIG s09_swagger.png|图 7-1 Swagger UI 接口文档（Bearer 安全方案）|14.0]]

# 8. 安全设计

## 8.1 三级鉴权与数据权限

菜单级（前端动态路由，无权限页面在路由表中不存在）→ URL 级（规则表前缀映射，特例规则顺序敏感：如 `/api/rank/gpa`→my:score 必须排在 `/api/rank/**`→rank:view 之前）→ 操作级（方法注解 + AOP 切面）；数据级由 DataScopeResolver 强制拼接过滤条件（TEACHER→teacher_id、STUDENT→student_id），越权 ID 直接 403 并记审计。四个端点类型的存在性/越权响应统一为 403，不向未授权用户泄露资源存在性。

## 8.2 JWT 双 token 与重放防护

access（HS256，2h，claims 仅带身份）与 refresh（7d，随机 256bit，只存 SHA-256 哈希）分离；角色权限**不从 JWT 读取**，每次请求经 AuthorizationFacade 从库聚合（角色继承链 ∪），杜绝伪造角色声明。刷新采用 CAS 旋转：并发双花经 60 秒幂等窗口返回同一新对（良性场景不误伤）；真重放（logout 后/窗口过期/跨重启）立即吊销该用户全部会话并 423 + 安全审计。SSE 通道因 EventSource 无法携带请求头，采用独立的 5 分钟短时 token（query 参数），登出/改密时服务端主动驱逐连接。

## 8.3 凭证与传输安全

PBKDF2WithHmacSHA256（10000 迭代 / 16 字节随机盐 / 恒定时间比较，与实验二口径一致）；登录失败 5 次锁 10 分钟；Java2D 验证码一次性消费。JWT 走 Authorization 头不走 Cookie，天然无 CSRF 面；CORS 仅在 dev profile 开启且不允许凭证携带。已知取舍（T1/T4/T10 等）如实登记于 regression-checklist.md：如 PBKDF2 迭代数为与实验二统一的既有取舍（低于 OWASP 建议量级，生产应提升）、access 2h 窗口内角色变更不即时生效等。

[[FIG s01b_captcha.png|图 8-1 登录验证码（Java2D 自绘，一次性消费）|6.0]]

# 9. SpringBoot 的详细使用说明

[[TABLE
T: 表 9-1 SpringBoot 能力清单（14 项，全部落地）
w: 4.6|8.8
能力 | 本项目用法
起步依赖 | web/validation/aop/cache/actuator/test + MyBatis-Plus starter + jjwt + springdoc + POI 共 10 个
自动装配 | DataSource/HikariCP、Jackson（日期格式、Long→String、BigDecimal 数值）、WebMvc 定制
配置体系 | application.yml + application-dev.yml（开发）+ application-prod.yml（生产：关文档/关 CORS）；@ConfigurationProperties 绑定 JwtProperties
内嵌容器 | 内嵌 Tomcat，jar 一键运行；同时托管 SPA 静态资源（生产形态 A）
依赖注入 | 构造器注入、条件装配、同名双 Service 显式 bean 名消歧
AOP | @Aspect 鉴权切面（@RequiresPermission）+ @Async 四线程池
事件机制 | ApplicationEventPublisher + @EventListener（审计）+ @TransactionalEventListener(AFTER_COMMIT)（通知/预警）
缓存抽象 | @EnableCaching + CaffeineCacheManager；@Cacheable/@CacheEvict 三档失效
数据访问 | MyBatis-Plus starter、PaginationInnerInterceptor 分页插件、MetaObjectHandler 字段自动填充、注解 SQL（RANK/FOR UPDATE）
参数校验 | @Valid + JSR-380 注解 + MethodArgumentNotValidException 统一处理
API 文档 | springdoc OpenAPI 3 + Swagger UI + @SecurityScheme Bearer
运行监控 | Actuator health/info/metrics，权限受 rbac:metrics 保护
测试 | spring-boot-starter-test：JUnit5 + MockMvc 两条核心链路集成测试
SQL 初始化 | spring.sql.init 幂等建表 + INSERT IGNORE 种子（密码哈希由 DbSeedRunner 启动回填）
]]

关键配置示例（application.yml 节选与分页插件注册）：

[[CODE:yml-jwt]]
[[CODE:mp-config]]

[[FIG s10_actuator.png|图 9-1 Actuator 健康检查端点（受 rbac:metrics 保护）|12.0]]

# 10. 实体类和数据库表的详细设计

## 10.1 表清单（16 张，单库 gradeboot_db）

[[TABLE
T: 表 10-1 数据库表清单（sys_ 平台域 / biz_ 业务域）
w: 4.4|6.4|2.6
表 | 说明 | 来源
sys_user / sys_role / sys_permission / sys_resource | RBAC 核心四表（角色 parent_id 继承链、权限 parent_id 树、data_scope 数据范围） | 实验二迁移
sys_user_role / sys_role_permission | 多对多关联（复合主键） | 实验二迁移
sys_audit_log | 审计（模块/操作/对象/结果/耗时/IP） | 实验二迁移
sys_login_token | 刷新令牌（SHA-256 哈希、expires_at、revoked） | 新增
sys_notification | 站内通知（类型/已读/read_at） | 新增
biz_student / biz_teacher | 学生/教师名册（sno/tno 唯一，user_id 可绑登录账号） | 实验一迁移
biz_course | 课程（学分/学时/类型） | 实验一迁移
biz_class | 教学班（课程 × 教师 × 学期 × 容量） | 实验一迁移
biz_score | 成绩（选课行）：四分项 + 总分 + 等级 + 状态，UNIQUE(student_id, class_id) | 实验一迁移
biz_task | 异步任务（类型/状态机/进度/计数字段/结果摘要） | 实验二迁移
biz_warning | 学业预警（类型/级别/内容/处理状态） | 新增
]]

设计约定：全部 InnoDB + utf8mb4 + 表/列 COMMENT；平台表与业务表同库，**逻辑外键不建物理 FK**（保持幂等重建能力，与实验二风格一致）；`biz_score` 的 (student_id, class_id) 唯一约束同时承载"选课关系"与 upsert 自然键；状态字段全部约定注释（0/1 语义写在 schema.sql）。

[[FIG 08-er.png|图 10-1 ER 图（16 张表 · 逻辑外键）|14.0]]

## 10.2 核心表字段（成绩表与用户表）

[[TABLE
T: 表 10-2 biz_score 成绩表核心字段
w: 3.4|2.6|8.0
字段 | 类型 | 说明
student_id / class_id | BIGINT | 复合唯一（选课关系）；级联删除由 Service 层保护规则控制
ordinary / mid_term / experiment / final_exam | DECIMAL(5,1) | 四分项成绩，可空（分阶段录入）
total | DECIMAL(5,1) | 总分=策略加权（后端重算，字段级 CAS 更新）
grade | VARCHAR(2) | A/B/C/D/F（computeGrade 边界：90/80/70/60）
status | TINYINT | 0 草稿 / 1 已发布；排名与 GPA 仅统计 status=1
published_at | DATETIME | 发布时间（仅 0→1 过渡行写入，补录发布不刷新旧行）
]]

# 11. 核心源代码及说明

以下摘录 8 段核心代码（完整源码见随附 zip，每个类均有中文 Javadoc）。

## 11.1 操作级鉴权切面（对位实验二 JDK 动态代理）

[[CODE:aspect]]

## 11.2 刷新令牌旋转与重放检测（CAS + 60 秒幂等窗口）

[[CODE:rotate]]

## 11.3 成绩录入的字段级条件更新（防并发丢更新与禁改 TOCTOU）

[[CODE:cas]]

## 11.4 学生名次查询（派生表先算全班窗口，外层过滤本人）

[[CODE:myrank-sql]]

## 11.5 学业预警评估器（发布事件扇出 + 幂等 upsert + 通知抑制）

[[CODE:evaluator]]

## 11.6 前端动态路由生成（按 MENU 权限 addRoute）

[[CODE:ensure-routes]]

## 11.7 Axios 401 单飞刷新（并发 401 只发一次 refresh）

[[CODE:singleflight]]

## 11.8 分页插件与字段自动填充配置

[[CODE:mp-config]]

# 12. 人工智能应用情况

## 12.1 使用什么 AI、如何使用

本项目全程使用 AI 辅助编程（ZCode 智能体 + GLM 系列模型），工作方法为"**文档先行 → 契约钉死 → 并行施工 → 质量门禁**"四段式：

1. **文档先行**：AI 辅助产出 plan.md（设计计划）与 implement.md（施工级规范：全局约定、版本锁定表、每阶段交付物与验收标准、附录 A 坑位清单），后续所有施工只认文档不自由发挥；
2. **契约钉死**：前后端并行施工前，由编排端把 API 契约（端点/方法/参数/VO 字段名/权限码/错误码）逐字段写死进任务提示词，从根上消除并行猜测导致的契约漂移；
3. **并行施工**：每个批次按领域拆给多个 AI 子代理并行实现（如 M3+M4 的后端 11 模块与前端 11 页面同时施工），各子代理只读共享文档、互不干扰；
4. **质量门禁**：每批完成后运行确定性门禁（构建 + 冒烟脚本，退出码说了算），再由四个独立评审子代理按"需求符合度/正确性与安全/代码质量与规范/架构与设计"四维打分，中高危发现经独立复核员复现确认后进入整改循环（≤3 轮），整改声明必须复核员逐条验证（开发过程共抓出 5 处"声明未落"的虚报）；特色功能触发"明显劣于业界方案"标记时，由调研子代理联网查询官方文档与开源实现后整改。

## 12.2 完成了什么任务、得到什么结果

AI 完成了：双文档编制、203 个 Java 文件与全部前端页面的实现、7 个冒烟脚本（约 108 断言）与 55 例 JUnit 的编写、31 条坑位沉淀、以及全程评审-整改闭环。对 AI 生成结果的人工（编排端）判断与修改贯穿始终，典型如：评审员发现 AI 整改"声明已修实际未修"后强制返工；AI 生成的应用代码经真实浏览器截图实测发现 5 个缺陷（名次恒 1/1、登录 redirect 竞态、直方图未渲染等）后修复再回归——这些"AI 生成 → 独立验证 → 修复"的闭环正是本实验"注重对结果的评价和思考"要求的落实。

## 12.3 使用 AI 的截图说明

佐证材料：① plan.md/implement.md 本体即 AI 辅助产物（附录 A 的 31 条坑是"AI 生成结果被判断、修改与完善"的直接证据）；② `test/` 下 7 个冒烟脚本与 `target/` 构建日志；③ git 提交历史（8 个阶段提交 + exp4-final tag）。开发过程的关键评审-整改对话记录由开发者另行截图附于此处。

# 13. 其他需要论述和补充的内容

## 13.1 测试体系与结果

[[TABLE
T: 表 13-1 测试体系（build.bat 已包含单测，冒烟一键回归 run-all-tests.bat）
w: 3.6|4.4|5.4
层次 | 数量 | 覆盖
JUnit 单元/集成 | 55 例 | JWT 签发/过期/篡改、策略与 GPA 边界、任务 CAS 状态机（含 cancel 撞车）、预警评估（含通知抑制）、双登记反射一致性、MockMvc 两条核心链路（认证全链路/录入→发布→学生名次）
冒烟（API 级） | 7 脚本约 108 断言 | 种子守卫（含 RBAC 越权回归）、认证流（401/403/423/幂等窗口/静默续期）、RBAC 缓存失效闭环、数据权限、成绩发布/排名/导出、导入取消/越权、预警/通知/仪表盘/改密踢线
结果 | 全绿 | 测试后种子纯净（3 用户/30 学生/85 已发布/6 班/3 预警/3 通知），可重复执行
]]

## 13.2 已知取舍与边界（T1-T12，详见 regression-checklist.md）

选课并发容量为"查-插无锁"的教学口径（uk_sc 兜底重复选课）；预警 upsert 幂等键无数据库部分唯一索引（MySQL 限制，由发布路径 FOR UPDATE 串行化保护）；PBKDF2 迭代 10000 为与实验二统一的取舍；SSE 多标签页旧连接由登出驱逐 + 心跳回收兜底；存在性枚举 oracle（404/403 区分）在教学演示可接受；前端暂无自动化测试（R1/R2/R8/R10/R12 五项由录屏人工验证）——以上均在代码 Javadoc 与回归清单中如实登记。

## 13.3 与实验三的差异说明

实验三（JSP 单体）与本项目业务域相同，但本实验在架构上完成了"单体 → 前后端分离"的升级：视图从服务端渲染变为 SPA 组件化，会话从 Session 变为 JWT 双 token，鉴权从 Filter 链 + JDK 动态代理变为拦截器链 + Spring AOP，ORM 从自研 JdbcTemplate 变为 MyBatis-Plus，并新增排名窗口函数、GPA 排名、学业预警、SSE 通知、异步导入等特色功能。
'''
