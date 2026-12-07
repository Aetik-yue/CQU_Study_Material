# -*- coding: utf-8 -*-
"""GradeCloud 期末软件设计报告正文内容源（三后段、四、五）。"""

SEC3_B = """
# 9. 后端微服务架构设计

后端微服务治理与跨服务通信围绕 **Eureka 服务发现、Gateway 路由与治理聚合、OpenFeign + Resilience4j 容错协同、Transactional Outbox 最终一致性** 四大核心支柱展开。

## 9.1 服务注册与发现（gradecloud-registry）

`gradecloud-registry` 基于 `spring-cloud-starter-netflix-eureka-server` 运行于 `:8761`。为提升演示与联调时的实例感知灵敏度，各客户端将 `eureka.instance.lease-renewal-interval-in-seconds` 与 `registry-fetch-interval-seconds` 统一收敛为 `5` 秒，且网关与各业务服务通过 `lb://<service-name>` 逻辑服务名发起通信，消除硬编码 IP 端口耦合。Eureka 注册中心运行态势如图 3-7 所示。

[[FIG 01-eureka.png|图 3-7 Netflix Eureka 服务注册中心运行控制台|13.5]]

## 9.2 跨服务协同：Saga 建号补偿与删除引用守卫

在 `gradecloud-academic` 中，新增学生或教师并同步绑定登录账号时，涉及 `gradecloud_academic` 与 `gradecloud_auth` 两个独立数据库。`StudentService.create` 先通过 `AuthInternalClient.createBoundAccount` 在认证库落库 `sys_user` 与 `sys_user_role`，随后再写本地 `biz_student`；若本地插入因学号冲突或网络异常抛出 `RuntimeException`，`catch` 块立即触发 Saga 补偿操作调用 `authInternalClient.deleteBoundAccount(createdAccountId)`，保证不产生孤儿账号。同样，在删除学生或教学班前，通过 `ScoreInternalClient.countByStudent` / `countByClass` 远程守卫校验成绩库引用计数；若成绩服务不可用（熔断降级返回非 0 码）或存在选课记录（> 0），立即拦截返回 409/503，防止跨库悬空数据。

## 9.3 跨服务最终一致性：Transactional Outbox 与幂等消费

教师调用 `ScoreService.publish` 发布整班成绩时，先对 `biz_score` 执行 `SELECT ... FOR UPDATE` 悲观行锁防止并发双发布，在同一个本地数据库事务内将草稿行翻转为 `status=1` 并调用 `OutboxRelayService.enqueueNotification` 向 `biz_outbox_event` 插入待投递通知记录；事务提交后（`@TransactionalEventListener(phase = AFTER_COMMIT)`），`ScorePublishedListener` 与 `WarningEvaluator` 分别触发即时异步投递及预警评估。`OutboxRelayService` 同时配置了 `@Scheduled(fixedDelay = 5000)` 定时补偿与指数退避重试（2^n 秒，最多 6 次后转入 `DEAD` 人工介入队列），配合 `gradecloud_auth.sys_notification.uk_event_no` 唯一索引防重，实现严格“至少一次投递 + 幂等恰好一次生效”。

## 9.4 网关熔断演练与降级机制

网关 `GovernanceController` 集成 `CircuitBreakerRegistry`（配置 `scoreServiceDrill` 实例：`slidingWindowSize=6`、`minimumNumberOfCalls=3`、`failureRateThreshold=50%`、`waitDurationInOpenState=10s`）。当运维人员在治理中心触发故障注入演练时，网关携带内部签名请求 `gradecloud-score` 的 `/internal/scores/health-probe?simulateFailure=true`，连续失败达到阈值后断路器状态机立即跃迁为 `OPEN`，后续请求在 1～2 ms 内直接抛出 `CallNotPermittedException` 并执行 `onErrorResume` 降级兜底，保护网关响应式线程池不被阻塞。

# 10. 前端界面设计

前端工程 `gradecloud-ui` 延续“学籍公文”设计语言（藏青 `#1D2E4F` 主色、宣纸米白侧边索引栏、朱砂红双线印章排名标签、思源宋体标题及浅/深双主题切换），并在分布式版本中完成了两项重大界面扩展：

第一，**动态菜单路由与 401 单飞续期**：`stores/permission.js` 中的 `ROUTE_MAP` 新增 `'/ops/governance'` 映射；系统登录时按 `/api/auth/me` 下发的菜单树动态调用 `router.addRoute('Layout', ...)` 挂载，非管理员账号在前端路由表中根本不存在治理中心路径。请求拦截器 `src/api/request.js` 采用单飞 `refreshPromise` 锁，确保并发 401 时仅发起一次 `/api/auth/refresh` 轮换，防止触发后端的重放锁定风控。

第二，**微服务集群治理中心（`/ops/governance`）**：采用四宫格 KPI 卡片、Eureka 实例拓扑与 JVM 内存实时表、ECharts 网关路由命中分布柱状图、Resilience4j 熔断器演练面板与 `X-Trace-Id` 全链路调用追踪流，实景界面如图 3-8 所示。

[[FIG 05-ops-governance.png|图 3-8 Spring Cloud 微服务集群治理中心界面|13.6]]

第三，**AI 智能学业诊断抽屉**：在教师端「成绩中心」与学生端「我的成绩」分别新增「AI 学情诊断与评语」及「AI 智能学业诊断」交互式抽屉。教师端展示教学班均值/中位数/标准差/薄弱环节、一键复制全班评语及高风险预警标记（图 3-9）；学生端提供交互式“目标 GPA 动态推演模拟器”与课程 Z-Score 相对位次表（图 3-10）。

[[FIG 10-teacher-ai-diagnosis.png|图 3-9 教师端 AI 教学班学情诊断与评语生成抽屉|13.6]]

[[FIG 12-student-ai-diagnosis.png|图 3-10 学生端 AI 智能学业诊断与目标 GPA 推演抽屉|13.6]]

# 11. 实体类和数据库表的详细设计

## 11.1 包结构与核心领域类图

系统的 Maven 多模块包依赖关系如图 3-11 所示：`gradecloud-common` 位于最底层，`gradecloud-api` 封装共享跨服务 DTO、Feign 契约与拦截器，`registry`、`gateway` 及三个业务微服务按需依赖。系统核心策略模式、门面模式、Outbox 与 AI 诊断领域类关系如图 3-12 所示。

[[FIG 07-pkg-maven.png|图 3-11 GradeCloud Maven 多模块包依赖关系图|13.4]]

[[FIG 08-class-core.png|图 3-12 核心微服务领域模型与设计模式类图|13.6]]

## 11.2 物理三库隔离 ER 图与数据表详细设计

系统在 MySQL 8.4 中严格按照微服务端点拆分为 `gradecloud_auth`（9 表）、`gradecloud_academic`（4 表）与 `gradecloud_score`（4 表，含 Outbox 表）共 17 张表。库内保留清晰的主从逻辑外键关联，跨库仅通过 ID 与唯一事件号关联并由应用层维护一致性，三库物理隔离 ER 图如图 3-13 所示，核心微服务新增及改造表结构如表 3-4 至表 3-6 所示。

[[FIG 09-er-three-db.png|图 3-13 GradeCloud 物理三库隔离实体关系图 (ER)|13.8]]

[[TABLE
T:表 3-4 gradecloud_auth 独立库核心数据表清单（共 9 张表）
w:3.6|3.4|7.0
表名|主键与唯一键|核心字段与分布式改造说明
`sys_user`|`id (PK)`, `uk_username`|`username`, `password (PBKDF2)`, `real_name`, `status`, `last_login_at`
`sys_role` / `sys_permission`|`id (PK)`, `uk_code`|角色继承链与 `data_scope`，权限树新增 `1020 /ops/governance` 治理菜单
`sys_resource`|`id (PK)`, `uk_code`|URL 级权限码映射登记表
`sys_user_role` / `sys_role_permission`|复合主键|用户-角色、角色-权限多对多关联表
`sys_login_token`|`id (PK)`, `uk_token_hash`|存储 Refresh Token 的 SHA-256 哈希与 `revoked` 吊销状态
`sys_audit_log`|`id (PK)`, `idx_created`|集中式跨服务审计日志表，接收三服务异步推送的操作留痕
`sys_notification`|`id (PK)`, **`uk_event_no`**|新增 `event_no` 唯一索引，实现 Outbox 跨库投递幂等去重
]]

[[TABLE
T:表 3-5 gradecloud_academic 独立库核心数据表清单（共 4 张表）
w:3.6|3.4|7.0
表名|主键与唯一键|核心字段与跨库逻辑键说明
`biz_student`|`id (PK)`, `uk_sno`|`sno`, `name`, `gender`, `major`, `admin_class`, `user_id`（逻辑关联认证库）
`biz_teacher`|`id (PK)`, `uk_tno`|`tno`, `name`, `title`, `dept`, `user_id`（逻辑关联认证库）
`biz_course`|`id (PK)`, `uk_cno`|`cno`, `name`, `credit`, `hours`, `course_type (REQUIRED/ELECTIVE/EXPERIMENT)`
`biz_class`|`id (PK)`, `uk_class_no`|`class_no`, `name`, `course_id`, `teacher_id`, `term`, `capacity`, `status`
]]

[[TABLE
T:表 3-6 gradecloud_score 独立库核心数据表清单（共 4 张表）
w:3.6|3.4|7.0
表名|主键与唯一键|核心字段与分布式设计说明
`biz_score`|`id (PK)`, `uk_sc(student_id, class_id)`|四分项成绩、`total`, `grade`, `status (0/1)`, `published_at`；单库窗口函数排名零跨库 JOIN
`biz_warning`|`id (PK)`, `idx_student`|`warning_type (COURSE_FAIL/GPA_LOW)`, `level (HIGH/MID)`, `status (NEW/READ/RESOLVED)`
`biz_task`|`id (PK)`, `uk_task_no`|`task_type`, `status`, `progress`, `total`, `success_count`, `failed_count`, `operator_id`
`biz_outbox_event`|`id (PK)`, **`uk_event_no`**|新增本地事务消息表：`event_type`, `payload_json`, `status (PENDING/SENT/DEAD)`, `retry_count`, `next_retry_at`
]]

# 12. 核心源代码及说明

## 12.1 网关零信任头清洗、HMAC 签发与追踪过滤器

`gradecloud-gateway` 模块的 `GatewaySecurityAndTraceFilter` 在边缘层剥离任何客户端伪造的内部头，验签 JWT 后签发带毫秒时间戳的 `X-Internal-Sign` 下发下游微服务，并在请求结束时采集耗时进入 `GatewayMetricsStore`：

[[CODE:gw-filter]]

## 12.2 零信任 HMAC 校验工具与下游上下文拦截器

`gradecloud-common` 的 `InternalSignUtil.verify` 核验 5 分钟防重放窗口并使用恒定时间摘要比较；`gradecloud-api` 的 `MicroserviceContextInterceptor` 在所有业务微服务端口前置拦截未携带有效签名的请求，彻底阻断绕过网关直连内网端口的越权攻击：

[[CODE:internal-sign]]

业务服务拦截器 `MicroserviceContextInterceptor.preHandle` 校验内部签名核心逻辑如下：

[[CODE:ctx-interceptor]]

## 12.3 教务建档 Saga 补偿与成绩发布 Outbox 落库

`gradecloud-academic` 的 `StudentService.create` 先通过 Feign 创建认证账号再写本地学生记录，本地落库异常时补偿删除远程账号：

[[CODE:saga-student]]

`gradecloud-score` 的 `OutboxRelayService.enqueueNotification` 在成绩发布同一本地事务内写入通知事件，确保跨库消息不丢：

[[CODE:outbox-relay]]

## 12.4 AI 智能目标 GPA 推演与网关熔断演练核心逻辑

`AiDiagnosisService` 基于学生已修总学分与当前加权 GPA 推演下学期所需均绩核心代码：

[[CODE:ai-diagnosis]]

`GovernanceController.circuitDrill` 利用 Reactor `CircuitBreakerOperator` 封装探测调用并在故障时快速降级核心代码：

[[CODE:circuit-drill]]

# 13. 人工智能应用情况

## 13.1 所用 AI 工具与开发辅助流程

在本项目从实验四单体系统向 Spring Cloud 分布式微服务演进及前端智能化升级过程中，全面引入了 **Antigravity 智能编程代理（搭载大语言模型）** 辅助软件工程全周期开发。具体应用方式与产出任务如下：

- **架构拆分与契约建模**：在需求分析阶段，辅助梳理 17 张表向三库三域的拆分边界，生成 `gradecloud-api` 下 25 个跨服务 DTO、`@FeignClient` 接口及 Resilience4j `FallbackFactory` 样板，并编写 PlantUML 源码产出 9 张高清架构图、时序图与 ER 图。
- **核心代码迁移与新模块编码**：辅助完成 `gradecloud-score` 窗口函数 SQL 剥离（消除原跨库 JOIN）、`OutboxRelayService` 本地事务消息表与指数退避调度逻辑、前端 `ops/governance/index.vue` 治理中心页面及 `AiDiagnosisService` 量化诊断引擎初稿编写。
- **自动化脚本与质量验证**：辅助编写 `smoke-microservices.py`（21 项全链路端到端验证）与 `shots.py`（Selenium + Edge Headless 全页截图采集脚本），大幅提升了分布式多节点回归测试效率。

## 13.2 人工审核与优化 AI 成果的典型实录

在工程实践中，AI 生成代码并非直接“免检上线”，必须经过编译校验、实机联调与人工代码评审才能发现深层缺陷。本次开发过程中人工审核并优化 AI 产出成果的典型案例包括：

- **案例 1：修复自动化替换引入的包名重复与过时签名**：AI 批量迁移部分旧服务时，将 `AuditPublisher` 错误替换为 `RemoteRemoteAuditPublisher`（8 处），且 `TokenPayload` 保留了实验四期间裁剪掉 `getUsername()`/`getRoles()` 的旧版本导致网关与单元测试编译失败；人工比对 `gradecloud-common` 与网关调用方后补齐不可变 Getter 并修正全部导入路径。
- **案例 2：定位并根除 Spring Boot `CommonWebConfig` 循环依赖**：初次拉起 `auth`/`academic`/`score` 三个微服务时，容器启动阶段均因 `CommonWebConfig` 构造注入 `ObjectMapper` 同时自身提供 `@Bean Jackson2ObjectMapperBuilderCustomizer` 引发循环依赖阻断；经人工分析启动栈，将构造注入改为 `ObjectProvider<ObjectMapper>` 惰性获取并将自定义器方法声明为 `static`，彻底消除循环依赖。
- **案例 3：通过视觉目检发现并修复序列化与字段映射偏差**：审阅第一批真实页面截图时，发现治理中心追踪流表格“状态码”与“目标路由”列空白、学生 AI 诊断表“Z-Score”列为空。经核查源码，原因分别为前端绑定了 `targetRoute`/`status`（实际后端 `TraceRecord` 字段为 `targetService`/`statusCode`）以及 Jackson 按 JavaBeans 规范将 `getZScore()` 序列化为 `"zscore"`；人工通过 `@JsonProperty("zScore")` 与前端字段对齐后重新打包截图，问题彻底消除。
- **案例 4：修正双角色接口鉴权过窄问题**：AI 初稿为 `/api/ai/diagnosis/student` 标注了单一 `@RequiresPermission("my:score")`，导致拥有 `stats:view` 但无 `my:score` 的教师无法查看所带学生诊断画像；人工核对数据库权限种子表后，改为在 Service 层显式校验 `my:score || stats:view` 并结合 `DataScopeResolver` 核验任教班归属。

AI 辅助开发及系统智能化验证流水线真实审计记录如图 3-14 所示。

[[FIG 14-ai-dev-audit.png|图 3-14 AI 辅助工程验证流水线与人工优化审计实录|13.6]]

# 14. 其他需要论述和补充的内容

首先，针对本机 Java 21（Zulu JDK 21）与 Spring Boot 3.5.7 / Spring Cloud 2025.0.0 的工具链适配，父 POM 显式锁定 `<maven.compiler.release>17</maven.compiler.release>`，使项目同时具备高版本 JDK 运行时性能优势与 Java 17 广泛兼容性；针对 Windows 环境下多进程启动顺序依赖，`start-all.bat` 编写了先探活 `:8761` Eureka 注册中心再并发拉起其余四服务的健康检查等待循环。其次，本项目已按交付规范准备就绪完整中文 Javadoc 注释、`build-all.bat`/`start-all.bat`/`stop-all.bat` 一键运维脚本及排除 `target/node_modules/dist/logs` 的整洁源码压缩包。
"""

SEC4 = """
# 1. 源程序调试过程与典型问题解决

在分布式微服务从零联调到全链路通过的过程中，主要遇到并解决了以下 5 个典型工程问题：

- **问题 1：`CommonWebConfig` 与 Jackson 自动装配循环依赖导致服务启动失败**
  - **现象**：打包后首次启动 `gradecloud-auth`、`gradecloud-academic`、`gradecloud-score` 时控制台均抛出 `Requested bean is currently in creation: Is there an unresolvable circular reference` 异常退出。
  - **根因**：`CommonWebConfig` 构造函数直接注入了 `ObjectMapper`，而其自身内部又定义了 `@Bean Jackson2ObjectMapperBuilderCustomizer jacksonCustomizer()` 参与 `jacksonObjectMapper` 的构建，形成构造期闭环依赖。
  - **解决**：将 `CommonWebConfig` 构造参数改造为 `ObjectProvider<ObjectMapper>`（仅在 `addInterceptors` 执行时获取），同时将 `jacksonCustomizer()` 声明为 `static` 工厂方法切断对配置类实例的依赖。修改后三服务全部在 10 秒内正常启动。

- **问题 2：网关 `spaFallbackRouter` 正则转义与聚合文档路径冲突**
  - **现象**：编译 `gradecloud-gateway` 时 `GatewayConfig.java` 报非法转义字符，且需防止前端 History 通配路由误拦截 `/auth-docs/v3/api-docs` 等 OpenAPI 聚合接口。
  - **解决**：修正字符串内 `favicon\\.ico` 双重反斜杠转义，将 `auth-docs|academic-docs|score-docs` 加入负向前瞻排除列表，并显式补齐根路径 `GET("/")` 映射与含点号静态资源排除规则。

- **问题 3：`AuthController` 登录与 `/me` 响应契约与前端解包偏差**
  - **现象**：`gradecloud-auth` 初版 `/captcha` 与 `/me` 字段扁平返回，与前端 `login/index.vue` 读取 `cid`/`enabled` 及 `stores/auth.js` 读取 `meData.user.realName` 的结构不一致。
  - **解决**：严格对齐前端消费契约，将 `/captcha` 统一输出 `{enabled, cid, image}`，`/me` 输出 `{user:{id, username, realName, roles, dataScope}, permissions, menus}`，使前端无需任何兼容性硬编码即可平滑接入微服务认证中心。

- **问题 4：Visual QA 目检发现治理流表格与 Z-Score 列渲染空白**
  - **现象**：首次通过 Selenium 截取 `05-ops-governance.png` 与 `12-student-ai-diagnosis.png` 后，人工目检发现追踪表格“目标路由”和“状态码”列为空、Z-Score 列无数值、路由柱状图底部标签微重叠。
  - **解决**：在 `StudentDiagnosisVO` 与 `ClassDiagnosisVO` 的 `zScore` 字段补齐 `@JsonProperty("zScore")` 注解；将 `governance/index.vue` 表格列属性由 `targetRoute`/`status` 修正为与后端 `TraceRecord` 一致的 `targetService`/`statusCode`，并为 ECharts X 轴标签增加 `18°` 旋转与底部留白，重跑构建后渲染完美。

- **问题 5：异步线程审计发布上下文缺失与批量重构笔误**
  - **现象**：`ScoreImportAsyncRunner` 运行在 `taskExecutor` 线程池中无法读取 HTTP 请求 `UserContext`，以及 `TaskController` 等 8 个文件出现 `RemoteRemoteAuditPublisher` 拼写重复。
  - **解决**：修正全部导入类名，并在异步任务完成埋点及登录失败路径中显式构造 `AuditLogPushReq` 调用 `RemoteAuditPublisher.dispatch(req)` 异步投递至 `gradecloud-auth` 入库。

# 2. 自动化测试与软件运行结果分析

系统在全部源码定稿后依次执行了 `gradecloud-common` JUnit 单元测试与 `smoke-microservices.py` 分布式全链路端到端回归测试。核心单元测试（`InternalSignAndJwtTest`）3/3 全部通过（验证 JWT 签发回环、篡改拒绝 401、HMAC 签名防篡改与 5 分钟过期拒绝）；全链路端到端回归测试 **21 项断言全部通过（PASS=21, FAIL=0）**，测试结果汇总如表 4-1 所示。

[[TABLE
T:表 4-1 GradeCloud 微服务全链路自动化测试结果汇总（21/21 PASS）
w:1.2|4.8|2.4|5.6
序号|验证测试项|断言结论|实测输出摘要
`1`|Eureka 服务注册中心实例发现|PASS|已注册 `ACADEMIC`、`AUTH`、`GATEWAY`、`SCORE` 共 4 服务
`2-3`|零信任防绕过网关（直连 `:8082`/`:8083` 伪造头）|PASS|均被 `MicroserviceContextInterceptor` 返回 HTTP 403 拒绝
`4-7`|Gateway 静态首页托管与三服务 OpenAPI 聚合文档|PASS|首页及 `/auth-docs`、`/academic-docs`、`/score-docs` 均返回 200
`8-10`|三角色登录、动态菜单树与权限隔离|PASS|ADMIN 含 21 菜单（含 `/ops/governance`），TEACHER/STUDENT 隔离精确
`11-12`|跨三库仪表盘聚合与跨库删除引用守卫|PASS|6 卡片聚合正常；删有成绩学生被远程守卫返回 409 拦截
`13-15`|教学班录分视图、学生排名与 Outbox 成绩发布|PASS|Feign 批量组装姓名正常；发布班级 6 触发 Outbox 与预警评估
`16-17`|AI 学生诊断 GPA 推演与教师班情评语生成|PASS|实测 `gpa=3.0, reqNextGpa=3.98`；班级 `mean=74.9, passRate=86.67%`
`18-21`|治理中心全景、Resilience4j 熔断演练与 Trace 流|PASS|注入 4 次 503 故障后断路器跳变 `OPEN`，快速失败耗时 2ms
]]

除接口级回归外，系统通过 Selenium + Edge Headless 对全部核心业务界面进行了真实浏览器渲染验证。图 4-1 至图 4-7 依次展示了学籍公文登录页、管理员跨三库聚合仪表盘、Resilience4j 熔断演练触发 `OPEN` 降级实测、学业预警中心、DataV 班级对比大屏及学生个人成绩单与 GPA 排名页，各项数据渲染、ECharts 交互与权限定界均与设计预期完全吻合。

[[FIG 03-login.png|图 4-1 学籍公文视觉风格登录页（Spring Cloud 微服务版）|13.2]]

[[FIG 04-admin-dashboard.png|图 4-2 管理员跨三库聚合仪表盘与近 7 日审计趋势图|13.6]]

[[FIG 06-circuit-drill.png|图 4-3 微服务治理中心 Resilience4j 故障注入触发 OPEN 熔断实测图|13.6]]

[[FIG 07-warnings.png|图 4-4 学业预警中心页面（Feign 跨库组装学生与课程信息）|13.6]]

[[FIG 08-stats-bigscreen.png|图 4-5 DataV 班级成绩对比与 Top10 统计分析大屏|13.6]]

[[FIG 11-student-my-scores.png|图 4-6 学生端“我的成绩”单与四分项能力雷达图|13.6]]

[[FIG 13-student-gpa-rank.png|图 4-7 学生端行政班加权 GPA 排名与脱敏邻位对比页|13.4]]
"""

SEC5 = """
# 1. 心得体会与成败总结

通过本次将实验四单体应用彻底重构为 Spring Cloud 分布式微服务架构的完整工程实践，深入体会到了“单体拆分并非简单的包移动，而是数据边界、一致性模型与安全边界的重新塑造”。项目最终交付了涵盖 7 个 Maven 模块、5 个独立运行服务节点、物理三库 17 张表、前端完整管理与治理界面以及 21 项自动化端到端测试全绿的完整作品。

**成功之处**主要体现在三点：其一，坚持“零跨库 JOIN”与 Database-per-Service 原则，用单库窗口函数加 OpenFeign 批量汇聚与 Caffeine 缓存替代联表查询，使三业务域具备完全独立部署与扩缩容的基础；其二，通过网关边缘 JWT + 零信任 `X-Internal-Sign` HMAC 签名，真正解决了微服务拆分后内网旁路越权隐患；其三，围绕教学与运维真实痛点打造了嵌入式治理演练台与 AI 学业诊断引擎，使架构升级具有清晰可见的业务与运维价值。

**不足与反思**方面：其一，当前网关令牌桶限流与 `LoginGuard` 计数仍基于单机 JVM 内存（`ConcurrentHashMap` 与 Caffeine），在网关或认证服务横向多实例扩容时需迁移至 Redis + Lua 分布式限流；其二，Outbox 本地消息表目前采用 5 秒轮询调度补偿，高并发下数据库扫描仍有一定压力，在生产环境中可结合 Debezium CDC 或专业消息队列（RocketMQ/RabbitMQ）进一步降低延迟；其三，AI 学业诊断当前以可解释的统计学规则引擎为主，尚未持久化历史诊断快照对比多学期演化曲线。

# 2. 经验收获与未来展望

本次开发最大的工程经验是“自动化回归验证 + 真实界面目检”的双重质量闭环：无论是启动阶段的 Bean 循环依赖问题，还是截图目检中捕获的 `zScore` 大小写序列化与列字段映射偏差，都充分说明端到端真机实测不可替代。在后续演进规划中，计划继续完善以下工作：（1）引入 Spring Cloud Config / Nacos 动态配置中心与 Prometheus + Grafana 指标大盘；（2）使用 Redis 替换内存限流与登录计数状态，支持多实例水平扩展；（3）为 AI 学业诊断引擎接入异步大模型流式生成接口并保留离线统计学引擎作为降级兜底，实现多学期学业轨迹追踪与智能学习路径规划。
"""
