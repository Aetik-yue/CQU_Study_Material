# 《Java 企业级应用》期末软件设计详细实施计划（Plan）

> **软件名称**：基于SpringCloud微服务架构的学生成绩管理系统（工程代号：`GradeCloud`）
> **学号姓名**：20240395 严浩睿　|　**班级**：2024级 计算机科学与技术03班　|　**指导教师**：杨瑞龙
> **学年学期**：2026-2027（1）　|　**业务主题**：与实验四保持一致（学生成绩管理 + RBAC 权限管控）
> **本次目标**：完成完整的分布式微服务项目开发、全链路自动化验证、源码压缩包（`.zip`）与严格符合模板规范的期末软件设计报告（`.docx`），暂不录制视频。

---

## 一、需求解读与交付规范对齐

### 1.1 课程要求逐条拆解
1. **架构升级要求**：在实验四（SpringBoot 单体前后端分离系统 `gradeboot`）基础上，将后端系统彻底改造为**分布式微服务架构**，业务主题与实验四保持一致。
2. **特色与创新要求**：在继承实验四全部核心业务（三角色动态路由 RBAC、四分项策略成绩录入与模拟生成、窗口函数课程排名与脱敏 GPA 排名、学业预警、Excel 异步导入导出、SSE 实时通知、DataV 统计大屏、学籍公文视觉体系）的基础上，新增微服务治理与智能化特色创新功能：
   - **创新 1：微服务集群治理中心（`/ops/governance`）**：实时聚合 Eureka 注册中心实例状态、JVM 内存/CPU 指标、网关动态路由流量统计、Resilience4j 熔断器状态与交互式**容错降级演练台**、以及基于 `X-Trace-Id` 的跨服务全链路调用追踪流；
   - **创新 2：AI 智能学业诊断与评语生成引擎（`/api/ai/diagnosis`）**：基于学生四分项得分分布、Z-Score 相对位次、课程学分权重与短板归因模型，自动生成结构化学业画像、下学期目标 GPA 推演模拟与教师个性化评语建议（支持离线统计规则引擎与可选大模型 API 双模式无缝切换）；
   - **创新 3：本地事务消息表（Transactional Outbox）保障跨库事件最终一致性**：解决成绩服务（`gradecloud_score`）与认证通知服务（`gradecloud_auth`）分库后“成绩发布提交成功但远程通知超时丢失”的分布式一致性难题，配合幂等键 `eventNo` 去重与定时指数退避补偿重发；
   - **创新 4：网关边缘 JWT 验签 + HMAC-SHA256 内部信任签名防绕过机制（Zero-Trust Internal Sign）**：网关统一验签并签发带时间戳窗口的 `X-Internal-Sign` 内部签名头，下游微服务与 OpenFeign 拦截器双向核验，彻底封堵绕过网关直连下游微服务端口伪造 `X-User-Id` 的越权攻击；
   - **创新 5：跨库 SQL JOIN 彻底解耦为 OpenFeign 批量 DTO 聚合 + Caffeine 短时元数据缓存 + Resilience4j 熔断兜底**：三个业务域采用物理三库隔离（Database-per-Service），彻底消除跨库 JOIN，且消除 N+1 远程调用。
3. **文件命名与交付规范**：
   - 期末设计报告：`20240395严浩睿-期末-基于SpringCloud微服务架构的学生成绩管理系统.docx`
   - 源代码压缩包：`20240395严浩睿-期末-基于SpringCloud微服务架构的学生成绩管理系统.zip`（含完整中文 Javadoc 注释、一键启停与回归测试脚本，排除 `target/node_modules/dist/logs` 等构建产物）
4. **报告版式与章节硬性规范**（严格对齐 `学号姓名-期末-软件名称_（期末软件设计报告模板）-_202.doc`）：
   - **保留原模板结构**：完整保留封面信息表、说明栏、成绩栏、教师评价栏（含手写签名图片）、页眉（`期末软件设计报告`）及五大主章节表格框；
   - **正文排版规范**：正文汉字一律 **宋体小四（12pt）**，英文/数字 **Times New Roman 12pt**，行间距 **1.5 倍行距**，段首缩进 **2 个汉字（24pt）**；
   - **图表规范**：**图片居中，底部附楷体编号与标题**（如 `图 3-1 ...`，置入 `cantSplit` 防跨页断离框）；**表格居中，顶部附楷体编号与标题**（如 `表 3-1 ...`，设置 `keep_with_next` 防表题孤行）；
   - **内容完整性（五大块 + 14 个细化小节全覆盖）**：
     - **一、软件的功能介绍和特色**：1. 软件功能；2. 创新点和特色
     - **二、开发和运行环境**：开发/运行平台、工具链、Spring Cloud 组件矩阵、多库多端口拓扑
     - **三、设计说明**：3. 总体设计思想；4. 设计模式的使用；5. 程序的结构或者架构（代码组织、软件架构、部署架构、模块划分）；6. 程序主要执行流程图；7. 前后端交互接口设计；8. 安全设计；9. **后端微服务架构设计**；10. **前端界面设计**；11. **实体类和数据库表的详细设计（包图、类图、数据表相关图）**；12. 核心源代码及说明（模块、包、类）；13. **人工智能应用情况（含工具、方法、任务结果、AI辅助开发截图、人工评审优化实录）**；14. 其他需要论述和补充的内容
     - **四、软件开发结果及分析，源程序调试过程（遇到的主要问题、截图、文字）**
     - **五、总结及分析（心得体会、成败之处、经验收获、建议、将来计划和展望）**

---

## 二、分布式微服务总体架构设计

### 2.1 Maven 多模块工程划分（父子 7 模块 + 独立前端工程）

```text
期末软件设计/
├── plan.md                                      # 本实施计划与架构规范
├── README.md                                    # 项目总览与快速启动指南
├── sql/                                         # 分布式三库初始化与幂等种子脚本
│   └── init-databases.sql                       # 创建 gradecloud_auth / academic / score 三库
├── gradecloud/                                  # 后端 Maven 多模块父工程 (Spring Boot 3.5.7 + Spring Cloud 2025.0.0)
│   ├── pom.xml                                  # 父 POM：统一版本仲裁与构建配置
│   ├── build-all.bat / start-all.bat / stop-all.bat / smoke-microservices.py
│   ├── gradecloud-common/                       # 公共内核：Result、异常、JWT、HMAC内部签名、Trace上下文、PBKDF2
│   ├── gradecloud-api/                          # OpenFeign 契约模块：跨服务 DTO + @FeignClient + Resilience4j FallbackFactory
│   ├── gradecloud-registry/                     # 服务注册与发现中心 (:8761, Netflix Eureka Server)
│   ├── gradecloud-gateway/                      # 响应式 API 网关 (:8080, Spring Cloud Gateway WebFlux + 边缘鉴权/限流/追踪/治理聚合/Swagger聚合/SPA托管)
│   ├── gradecloud-auth/                         # 认证权限与通知审计服务 (:8081, DB: gradecloud_auth, 9 张 sys_* 表)
│   ├── gradecloud-academic/                     # 教务基础数据服务 (:8082, DB: gradecloud_academic, 4 张 biz_* 表)
│   └── gradecloud-score/                        # 成绩计算、预警、异步任务与AI诊断服务 (:8083, DB: gradecloud_score, 4 张表含本地消息表)
├── gradecloud-ui/                               # 前端工程 (Vue 3.5 + Vite 7 + Element Plus + Pinia + ECharts，新增微服务治理中心与AI学业诊断)
└── report/                                      # 报告自动化构建流水线（PlantUML 图、真实浏览器截图、模板渲染、PDF 逐页校验）
```

### 2.2 微服务端口、职责与物理分库映射表

| 模块名称 | 服务名 (`spring.application.name`) | 端口 | 独立数据库 | 核心职责 |
| --- | --- | --- | --- | --- |
| `gradecloud-registry` | `gradecloud-registry` | `8761` | 无状态内存注册表 | Eureka 服务注册、心跳续约、故障剔除、服务发现清单分发与可视化控制台 |
| `gradecloud-gateway` | `gradecloud-gateway` | `8080` | 无状态响应式边缘层 | 统一对外入口、`lb://` 负载均衡路由、边缘 JWT 验签、`X-Internal-Sign` 签发、`X-Trace-Id` 注入、令牌桶限流、集群治理指标聚合、OpenAPI 文档聚合、SPA 托管 |
| `gradecloud-auth` | `gradecloud-auth` | `8081` | `gradecloud_auth`（9 表） | 验证码、PBKDF2 登录与锁定、JWT 双 Token 轮换与重放检测、RBAC 用户/角色/权限/资源 CRUD、集中式分布式审计日志、SSE 实时通知推送、个人中心 |
| `gradecloud-academic` | `gradecloud-academic` | `8082` | `gradecloud_academic`（4 表） | 学生名册、教师名册、课程目录、教学班排课 CRUD、跨服务绑定账号 Saga 协同与补偿、删除引用完整性远程守卫、教务元数据批量查询内部接口 |
| `gradecloud-score` | `gradecloud-score` | `8083` | `gradecloud_score`（4 表） | 选课/退课、四分项策略成绩录入（CAS）、模拟生成、成绩发布 + Outbox 本地消息表投递、窗口函数课程排名、学分加权 GPA 排名、统计分析/雷达图/大屏、学业预警、Excel 异步导入导出、多服务聚合仪表盘、AI 学业诊断 |

### 2.3 网关路由矩阵（精确子路径优先，解决 `/api/classes/{id}/scores` 跨服务归属）

| 优先级 (`order`) | 路由 ID | 路径谓词 (`Path`) | 目标服务 URI | 说明 |
| --- | --- | --- | --- | --- |
| `-20` | `score-class-scores` | `/api/classes/*/scores`, `/api/classes/*/scores/**` | `lb://gradecloud-score` | 教学班成绩录入子路径优先路由至成绩服务 |
| `-10` | `auth-service` | `/api/auth/**`, `/api/rbac/**`, `/api/profile/**`, `/api/notifications/**` | `lb://gradecloud-auth` | 认证、RBAC、个人中心、SSE 通知 |
| `0` | `academic-service` | `/api/students/**`, `/api/teachers/**`, `/api/courses/**`, `/api/classes/**` | `lb://gradecloud-academic` | 学生、教师、课程、教学班主数据 |
| `0` | `score-service` | `/api/selects/**`, `/api/scores/**`, `/api/my/**`, `/api/rank/**`, `/api/stats/**`, `/api/warnings/**`, `/api/tasks/**`, `/api/dashboard/**`, `/api/ai/**` | `lb://gradecloud-score` | 选课、成绩、排名、统计、预警、任务、仪表盘、AI 诊断 |
| Local | `gateway-governance` | `/api/governance/**` | Gateway 本地 Controller | 集群实例矩阵、路由监控、熔断演练、全链路追踪流 |

---

## 三、分阶段执行步骤

1. **阶段 1（已完成）**：审阅报告模板与实验四底座，锁定 Spring Boot `3.5.7` + Spring Cloud `2025.0.0` 技术栈，产出本实施计划。
2. **阶段 2**：搭建 Maven 父工程、`gradecloud-common`（统一响应、异常、JWT、HMAC 内部签名、TraceId、PBKDF2）、`gradecloud-api`（Feign 接口 + DTO + Resilience4j FallbackFactory）、`gradecloud-registry`（Eureka `:8761`）与 `gradecloud-gateway`（Gateway `:8080` + 边缘过滤器链 + 微服务治理接口 + OpenAPI 聚合）。
3. **阶段 3**：完成三大业务微服务拆分与重构（`gradecloud-auth` `:8081`、`gradecloud-academic` `:8082`、`gradecloud-score` `:8083`），编写三套独立数据库 `schema.sql` 与 `data.sql`，落地 Outbox 本地消息表与 AI 学业诊断服务。
4. **阶段 4**：升级前端 `gradecloud-ui`（保持学籍公文视觉语言，新增 `/ops/governance` 微服务治理中心页面、学生端与教师端 AI 智能学业诊断抽屉、微服务架构标识，构建静态产物同步至网关）。
5. **阶段 5**：启动本地 MySQL 8.4，构建全量模块，拉起 Eureka + Gateway + Auth + Academic + Score 五进程微服务集群，执行 JUnit 单元/切片测试与 `smoke-microservices.py` 全链路端到端回归测试（验证三角色登录、跨服务 CRUD、成绩发布 Outbox→SSE 推送、网关防绕过、Resilience4j 熔断降级演练、AI 诊断等）。
6. **阶段 6**：编写 PlantUML 脚本渲染高质量架构图（功能组织图、微服务总体架构图、多库部署拓扑图、端到端请求流与登录鉴权时序图、成绩发布 Outbox 跨服务时序图、Resilience4j 熔断降级流程图、Maven 模块包图、核心微服务类图、三库物理隔离 ER 图），并使用 Selenium + Edge Headless 采集真实运行界面截图（含 Eureka 控制台、微服务治理中心、AI 诊断抽屉、Swagger 聚合文档及核心业务页面）。
7. **阶段 7**：基于官方转换模板 `template_converted.docx` 编写报告生成脚本，严格遵循“宋体小四、1.5 倍行距、首行缩进 2 字符、表题在上、图题在下、保留封面与签名”规范生成 `.docx` 报告，通过 Word COM 导出 PDF 逐页自动校验 + 人工目检页面 PNG，最后打包源码 `.zip` 并完成最终核验。
