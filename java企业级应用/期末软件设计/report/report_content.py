# -*- coding: utf-8 -*-
"""GradeCloud 期末软件设计报告正文内容源（一、二、三前段）。"""

SEC1 = """
# 1. 软件功能

基于 Spring Cloud 微服务架构的学生成绩管理系统（工程代号 **GradeCloud**）在实验四前后端分离单体架构的基础上，完成了面向分布式服务治理与数据域隔离的全面演进。系统围绕高校教务成绩管理的核心业务闭环，面向超级管理员（ADMIN）、授课教师（TEACHER）及在校学生（STUDENT）三类角色，提供从基础档案维护、教学班排课、在线选退课、策略化分项录分、窗口函数排名、多维统计分析、学业预警、Excel 异步导入导出到微服治理与 AI 学业诊断的完整能力。

系统在服务维度划分为五大独立运行节点：服务注册中心（`gradecloud-registry`，:8761）、响应式 API 网关（`gradecloud-gateway`，:8080）、认证授权与通知审计服务（`gradecloud-auth`，:8081）、教务主数据服务（`gradecloud-academic`，:8082）与成绩计算、预警及 AI 诊断服务（`gradecloud-score`，:8083）。三类角色的功能划分如表 1-1 所示，系统整体功能组织结构如图 1-1 所示。

[[TABLE
T:表 1-1 三角色核心业务与治理功能矩阵
w:2.4|3.6|8.0
角色|代表权限域|主要软件功能
超级管理员 (ADMIN)|`rbac:*`、`biz:*`、`ops` 治理|全量用户/角色/权限/资源 CRUD、动态菜单树与接口资源分配、集中式审计日志追溯、全校师生课程与教学班档案管理（含 Saga 绑定登录账号）、全校成绩与预警监管、**Spring Cloud 微服务集群治理中心**（实例拓扑、路由流量图、Resilience4j 熔断演练、`X-Trace-Id` 追踪）
授课教师 (TEACHER)|`score:*`、`stats:view`、`warn:*`|查看本人任教教学班及学生名册、四分项成绩行内录入（平时/期中/实验/期末 CAS 更新）、正态分布模拟生成、一键发布成绩并触发 Outbox 通知与预警评估、SXSSF 样式化成绩单导出、Excel 模板异步导入与任务取消、班级排名与统计分析、**AI 教学班学情诊断与评语生成**
在校学生 (STUDENT)|`select:*`、`my:score`、`notify:view`|自主选课与草稿期退课、个人成绩单与课程名次查询、个人四分项能力雷达图（对比班级均值）、行政班加权 GPA 排名与脱敏邻位对比、个人学业预警查看、SSE 实时站内通知接收、**AI 智能学业诊断与目标 GPA 推演模拟器**
]]

[[FIG 01-func-org.png|图 1-1 GradeCloud 微服务系统功能组织图|13.6]]

# 2. 创新点和特色

相比传统单体式或简单 CRUD 型教务管理系统，GradeCloud 在分布式微服务治理、数据一致性保障及智能化服务方面实现了五项核心创新：

- **创新 1：嵌入式微服务集群治理中心（`/ops/governance`）**：在 Spring Cloud Gateway 本地聚合 Eureka `DiscoveryClient` 注册表、各实例 Actuator 健康与 JVM 已用内存指标、网关动态路由命中统计、`X-Trace-Id` 环形调用链追踪流以及 Resilience4j 熔断器状态机，并在前端提供交互式**故障注入与熔断演练台**，可实时观测 `CLOSED -> OPEN` 熔断切换与毫秒级快速失败降级。
- **创新 2：AI 智能学业诊断与教师评语生成引擎（`/api/ai/diagnosis/**`）**：面向学生端构建了基于四分项分布归因、课程 Z-Score 相对位次计算与学分加权目标 GPA 推演的量化诊断模型；面向教师端自动计算教学班均值/中位数/标准差/薄弱分项，结合个体差异一键生成针对性评语与高风险标记（`HIGH_RISK` / `BORDERLINE` / `EXCELLENT`）。
- **创新 3：本地事务消息表（Transactional Outbox）保障跨库最终一致性**：针对成绩域（`gradecloud_score`）与通知域（`gradecloud_auth`）物理分库后的双写一致性难题，成绩发布在本地同一事务中落库 `biz_outbox_event`，提交后由监听器立即异步投递，配合定时指数退避补偿与通知表 `uk_event_no` 唯一键实现幂等消费，彻底消除跨库通知丢失与重复推送。
- **创新 4：边缘 JWT 验签 + 零信任 HMAC-SHA256 防绕过网关签名（Zero-Trust Internal Sign）**：网关在边缘层剥离客户端伪造的 `X-User-*` 头，验签 JWT 后使用共享内部密钥对 `caller|userId|username|timestamp` 计算 HMAC-SHA256 签名（5 分钟防重放窗口）；所有下游微服务拦截器强制校验 `X-Internal-Sign`，直接访问 `:8082` 或 `:8083` 伪造身份头将被立即返回 HTTP 403 拦截。
- **创新 5：彻底消除跨库 SQL JOIN，以 OpenFeign 批量聚合 + Caffeine 短时缓存 + Resilience4j 兜底替代**：严格践行 Database-per-Service 原则，原本横跨用户、教务、成绩表的 SQL JOIN 全部解耦为单库窗口函数计算（`RANK() OVER` / `ROW_NUMBER() OVER`）与批量 `ids` OpenFeign 组装，既杜绝 N+1 远程调用，又通过 `FallbackFactory` 保障非核心依赖异常时不拖垮主流程。
"""

SEC2 = """
# 1. 开发和运行平台

本系统基于前后端分离的分布式微服务架构开发，全套后端采用 Java 17 语言规范（在 Zulu JDK 21 环境下编译运行）与 Spring Boot 3.5.7 / Spring Cloud 2025.0.0 技术体系构建，前端基于 Node.js 24 与 Vue 3.5 生态构建，数据库采用 MySQL 8.4 社区版实行物理三库隔离部署。详细环境与软件版本清单如表 2-1 所示。

[[TABLE
T:表 2-1 开发和运行环境配置清单
w:3.2|4.2|6.6
类别|软件 / 组件名称|版本与说明
操作系统与运行环境|Windows 11 x64 / Zulu JDK 21|编译目标字节码 `--release 17`，多 JVM 独立进程运行
后端核心框架|Spring Boot / Spring Cloud|Spring Boot `3.5.7`、Spring Cloud `2025.0.0`（Release Train）
服务注册与网关|Netflix Eureka / Spring Cloud Gateway|Eureka Server (`:8761`)、WebFlux Reactive Gateway (`:8080`)
服务调用与容错|OpenFeign / Resilience4j|声明式内部 RPC、CircuitBreaker 滑动窗口熔断降级
持久层与数据库|MyBatis-Plus / MySQL|MyBatis-Plus `3.5.12`、MySQL `8.4.11`（物理三库隔离）
安全与文档工具|JJWT / SpringDoc / Apache POI|JJWT `0.12.6`、SpringDoc `2.8.9` OpenAPI 聚合、POI `5.2.5`
前端技术栈|Node.js / Vue / Vite / Element Plus|Node `v24.15.0`、Vue `3.5.13`、Vite `7.0.0`、Element Plus `2.10.0`、ECharts `5.6.0`
构建与验证工具|Maven / PlantUML / Python + Selenium|Maven `3.9.16`（阿里云镜像）、PlantUML 绘图、Python `3.11.7` 自动化冒烟与 Edge Headless 截图
]]

# 2. 微服务节点端口与数据库拓扑

五个后端微服务进程、监听端口、对应独立数据库及核心职责映射如表 2-2 所示。所有客户端与浏览器流量统一经由网关 `:8080` 接入，内部服务通过 Eureka 服务名 `lb://` 进行负载均衡发现与 OpenFeign 通信。

[[TABLE
T:表 2-2 GradeCloud 微服务进程、端口与物理分库映射表
w:2.8|1.2|2.8|7.2
微服务模块|端口|独立数据库|核心职责与对外能力
`gradecloud-registry`|`8761`|无（内存注册表）|Netflix Eureka 服务注册中心、实例心跳续约（5s）、状态面板
`gradecloud-gateway`|`8080`|无（响应式边缘层）|统一入口、边缘 JWT 验签、令牌桶限流、HMAC 签发、`X-Trace-Id` 注入、集群治理中心、OpenAPI 聚合、前端 SPA 托管
`gradecloud-auth`|`8081`|`gradecloud_auth`（9 表）|图形验证码、PBKDF2 登录防护、JWT 双 Token 轮换与重放检测、RBAC 动态菜单权限、集中审计日志、SSE 实时通知
`gradecloud-academic`|`8082`|`gradecloud_academic`（4 表）|学生/教师名册、课程与教学班管理、Saga 绑定登录账号协同与补偿、删除前跨服务引用守卫、批量元数据内部接口
`gradecloud-score`|`8083`|`gradecloud_score`（4 表）|选课/退课、四分项策略录分（CAS）、模拟生成、成绩发布 + Outbox 消息投递、窗口排名、学业预警、Excel 异步导入导出、AI 学业诊断
]]
"""

SEC3_A = """
# 3. 总体设计思想

系统演进遵循**高内聚、低耦合、数据库按服务隔离（Database-per-Service）与零信任边界防御**四大架构原则：

第一，**领域限界上下文拆分**：将原单体系统内耦合在一起的 17 张表按业务演化速率与一致性边界拆分为三大自治微服务域——认证授权与通信基础设施域（`gradecloud-auth`）、教务主数据域（`gradecloud-academic`）与高频事务计算域（`gradecloud-score`）。每个微服务独占一个物理 MySQL Schema 与独立连接池，严禁任何跨库 SQL JOIN 或直连他库表的行为。

第二，**契约下沉与共享内核分离**：将统一返回包装 `Result<T>`、错误码枚举 `ErrorCode`、分页模型、JWT/PBKDF2/HMAC 签名工具等无状态基础组件收敛至 `gradecloud-common`；将跨服务 DTO、OpenFeign 客户端接口、Resilience4j `FallbackFactory` 以及通用拦截器/切面/异常处理器收敛至 `gradecloud-api`，保证三业务服务仅通过强类型契约交互，避免代码重复。

第三，**区分强一致编排与最终一致事件**：对于“新增学生并同步创建绑定登录账号”等强实时协同动作，采用轻量级 **Saga 编排补偿**（先远程创建账号，若本地建档失败则立即补偿删除远程账号）；对于“成绩发布通知学生”及“学业预警推送”等允许毫秒至秒级异步到达的跨库通知场景，采用 **Transactional Outbox 本地事务消息表**，杜绝分布式事务阻塞核心录分链路。

# 4. 设计模式的使用

为保持分布式改造后的代码可维护性与扩展性，系统在各微服务中合理运用了多种经典面向对象与微服务设计模式，如表 3-1 所示。

[[TABLE
T:表 3-1 系统核心设计模式应用清单
w:2.6|3.4|8.0
设计模式|核心类 / 接口|系统中的职责与收益
策略模式 + 简单工厂|`ScorePolicy`、`DefaultScorePolicy`、`ExperimentScorePolicy`、`ScorePolicyFactory`|根据课程类型（必修/选修 20/20/20/40，实验课 15/15/30/40）动态选择加权算法与等级映射，新增计分策略无需改动 `ScoreService`
模板方法模式|`AbstractScorePolicy`|将四分项空值校验、加权求和与 A/B/C/D/F 等级判定骨架固定在抽象父类中，子类仅覆写 `weights()` 数组
门面模式 (Facade)|`AcademicMetaFacade`|收口 `gradecloud-score` 对 `gradecloud-academic` 的所有 OpenFeign 批量查询与空集合容错转换，使业务 Service 脱离 RPC 细节
代理与切面模式 (AOP)|`MicroservicePermissionAspect`、`@RequiresPermission`|通过 Spring AOP `@Around` 环绕拦截控制器/服务方法，统一核验 `UserContext` 中的操作权限码与数据范围
本地事务消息表 (Outbox)|`BizOutboxEvent`、`OutboxRelayService`|将业务状态变更与跨服务通知事件在同一本地数据库事务中持久化，配合调度器与 `eventNo` 幂等键实现可靠投递
断路器与降级工厂|`FallbackFactory` (`*ClientFallbackFactory`)|为所有 OpenFeign 客户端与网关探测提供统一熔断降级兜底（如审计旁路静默降级、统计仪表盘返回空占位而非级联崩溃）
]]

# 5. 程序的结构或者架构

## 5.1 代码组织结构

后端工程 `gradecloud` 采用 Maven 多模块聚合结构（1 个父 POM + 7 个子模块），前端工程 `gradecloud-ui` 独立维护并在构建后将静态产物嵌入网关 `static/` 目录统一托管。整体代码目录树如下：

[[CODE
期末软件设计/
├── sql/init-databases.sql                 # 三库建库脚本 (gradecloud_auth/academic/score)
├── gradecloud/                            # Maven 父工程 (Spring Boot 3.5.7 + Cloud 2025.0.0)
│   ├── pom.xml                            # 版本仲裁与公共插件配置
│   ├── build-all.bat / start-all.bat / stop-all.bat / smoke-microservices.py
│   ├── gradecloud-common/                 # Result, ErrorCode, JWT, PBKDF2, InternalSignUtil
│   ├── gradecloud-api/                    # OpenFeign 接口, DTO, FallbackFactory, 零信任拦截器
│   ├── gradecloud-registry/               # Netflix Eureka 注册中心 (:8761)
│   ├── gradecloud-gateway/                # WebFlux 网关 (:8080), 限流/鉴权/治理/OpenAPI/SPA
│   ├── gradecloud-auth/                   # 认证授权, RBAC, 审计, SSE 通知 (:8081)
│   ├── gradecloud-academic/               # 学生, 教师, 课程, 教学班, Saga 协同 (:8082)
│   └── gradecloud-score/                  # 选课, 成绩, 排名, 预警, Excel, Outbox, AI 诊断 (:8083)
└── gradecloud-ui/                         # Vue 3.5 + Vite 7 + Element Plus + ECharts 前端工程
]]

## 5.2 软件总体架构与部署架构

系统的逻辑分层与微服务通信总体架构如图 3-1 所示，展示了用户请求经由前端 SPA 进入 Spring Cloud Gateway 边缘层，再通过 Eureka 负载均衡路由至三大业务微服务的完整关系。物理节点进程分布与三库隔离部署拓扑如图 3-2 所示，5 个独立 JVM 进程与 MySQL 8.4 内的 3 个独立 Schema 严格隔离，确保任一业务域的数据库压力或结构演进不会耦合影响其他域。

[[FIG 02-architecture.png|图 3-1 GradeCloud 微服务软件总体架构图|13.8]]

[[FIG 03-deploy.png|图 3-2 GradeCloud 多库物理隔离部署拓扑图|13.5]]

# 6. 程序主要执行流程图

系统的核心运行时序与容错流程如图 3-3 至图 3-5 所示。图 3-3 刻画了端到端请求的零信任防绕过鉴权与全链路追踪流程；图 3-4 展示了教师发布成绩后，通过 Transactional Outbox 本地消息表与 `ScorePublishedEvent` 实现预警评估及 SSE 跨服务推送的最终一致性时序；图 3-5 展示了网关及 Feign 在下游故障或超时场景下 Resilience4j 滑动窗口熔断状态机的流转路径。

[[FIG 04-seq-auth-trace.png|图 3-3 端到端请求与零信任 HMAC 防绕过鉴权时序图|13.8]]

[[FIG 05-seq-outbox.png|图 3-4 成绩发布 Transactional Outbox 跨服务最终一致性时序图|13.8]]

[[FIG 06-flow-circuit.png|图 3-5 Resilience4j 熔断降级与容错演练流程活动图|12.6]]

# 7. 前后端交互接口设计

前端全部 HTTP 请求通过全局封装的 `axios` 实例（`src/api/request.js`）以 `/api` 前缀发往网关 `:8080`。网关在 `application.yml` 中通过有序路由谓词将路径精准分发至对应微服务；针对 `/api/classes/{id}/scores` 与 `/api/classes/**` 存在路径前缀重叠的跨服务归属问题，通过设置 `order: -20` 使教学班成绩子路径优先命中 `gradecloud-score`。网关路由规则与主要业务接口清单如表 3-2 和表 3-3 所示。

[[TABLE
T:表 3-2 Spring Cloud Gateway 动态路由表
w:1.6|2.6|5.2|4.6
优先级|路由 ID|路径谓词 (Path)|目标微服务 URI
`-20`|`score-class-scores`|`/api/classes/*/scores/**`|`lb://gradecloud-score`
`-10`|`auth-service`|`/api/auth/**, /api/rbac/**, /api/profile/**, /api/notifications/**`|`lb://gradecloud-auth`
`0`|`academic-service`|`/api/students/**, /api/teachers/**, /api/courses/**, /api/classes/**`|`lb://gradecloud-academic`
`0`|`score-service`|`/api/selects/**, /api/scores/**, /api/my/**, /api/rank/**, /api/stats/**, /api/warnings/**, /api/tasks/**, /api/dashboard/**, /api/ai/**`|`lb://gradecloud-score`
`10`|`*-docs`|`/auth-docs/**, /academic-docs/**, /score-docs/**`|RewritePath 后分别转发各服务 `/v3/api-docs`
]]

[[TABLE
T:表 3-3 核心前后端 RESTful 交互接口清单
w:1.8|4.2|2.4|5.6
方法|接口路径|所属服务|功能与核心权限码
`POST`|`/api/auth/login`、`POST /api/auth/refresh`|`auth`|登录签发双 Token、60s 幂等窗口轮换刷新（白名单）
`GET`|`/api/auth/me`、`GET /api/notifications/stream`|`auth`|获取权限码快照与动态菜单树；建立 SSE 实时通知流
`CRUD`|`/api/students/**`、`/api/classes/**`|`academic`|学生/教师/课程/教学班管理（`student:*`、`class:*`）
`PUT`|`/api/scores/{scoreId}`、`POST /api/scores/publish`|`score`|四分项 CAS 录分（`score:edit`）、发布成绩并写入 Outbox（`score:publish`）
`POST`|`/api/scores/import`、`GET /api/tasks/{taskNo}`|`score`|Excel 异步导入提交与进度轮询/协作式取消（`score:import`、`rbac:task`）
`GET`|`/api/ai/diagnosis/student`、`/api/ai/diagnosis/class/{id}`|`score`|学生 AI 学业诊断及目标 GPA 推演、教师 AI 学情评语生成
`GET/POST`|`/api/governance/overview`、`/api/governance/circuit-drill`|`gateway`|微服务集群拓扑/追踪查询、Resilience4j 熔断降级演练（ADMIN）
]]

前后端统一使用 `Result<T>{code, message, data}` JSON 信封格式通信（`code=0` 代表成功）。针对前端 JavaScript `Number.MAX_SAFE_INTEGER` 精度边界问题，`CommonWebConfig` 配置了全局 `Long -> String` 序列化，同时对排名、统计计数等需要前端参与算术与图表渲染的字段使用 `@JsonSerialize(using = NumberRawSerializer.class)` 豁免，保证图表组件直接消费 JSON 数值。网关聚合三服务 OpenAPI 文档的 Swagger UI 界面如图 3-6 所示。

[[FIG 02-swagger-gateway.png|图 3-6 Spring Cloud Gateway 聚合三微服务 OpenAPI 文档界面|13.6]]

# 8. 安全设计

微服务化后攻击面由单一入口扩大至多个内网服务实例，为此系统设计了四层纵深安全防御体系：

- **第一层：网关边缘 JWT 验签与单 IP 令牌桶限流**：`GatewaySecurityAndTraceFilter`（`order = -100`）首先为请求注入 16 位 `X-Trace-Id`，并基于内存令牌桶算法执行限流（单 IP 每秒补充 80 令牌，突发容量 160，超限返回 HTTP 429）。对非白名单路径强制校验 `Authorization: Bearer <token>` HS256 签名（SSE 流接口限定使用有效期仅 5 分钟的专用短 Token 以收敛 URL 暴露面）。
- **第二层：零信任 HMAC-SHA256 内部防绕过签名**：网关在透传请求至下游前，首先**剥离客户端可能伪造的全部 `X-User-*` 与 `X-Internal-*` 请求头**，随后使用共享密钥对 `caller|userId|username|timestamp` 计算 `X-Internal-Sign` 签名并注入请求头；下游服务拦截器 `MicroserviceContextInterceptor` 与 OpenFeign 拦截器 `FeignTraceAndSignInterceptor` 均执行相同签名算法及 5 分钟防重放窗口核验（使用 `MessageDigest.isEqual` 恒定时间比较）。若攻击者绕过网关直连 `:8082` 或 `:8083`，即使伪造管理员请求头也会被立即拦截返回 403。
- **第三层：RBAC 操作权限切面与分布式数据权限（DataScope）**：`MicroservicePermissionAspect` 基于 `@RequiresPermission` 注解在方法执行前校验权限码；业务 Service 内部通过 `DataScopeResolver` 强制校验数据归属（例如 `TEACHER` 仅可读写本人任教教学班成绩，`STUDENT` 仅可读取本人 `userId` 关联的学生档案数据），彻底杜绝水平越权（IDOR）。
- **第四层：口令安全、防时序侧信道与集中审计**：用户口令统一采用 `Pbkdf2PasswordEncoder`（随机 16 字节盐值 + 10000 次 PBKDF2WithHmacSHA256 迭代）存储；登录时即使账号不存在也与预置 `DUMMY_HASH` 跑一次同代价比对，消除时序侧信道探测风险；连续失败 5 次由 `LoginGuard` 锁定 10 分钟（HTTP 423）；所有核心写操作及鉴权失败事件通过 `RemoteAuditPublisher` 异步汇入 `gradecloud_auth.sys_audit_log` 集中留痕。
"""

from report_content_b import SEC3_B, SEC4, SEC5  # noqa: E402,F401

