# GradeCloud —— 基于 Spring Cloud 微服务架构的学生成绩管理系统

- **课程名称**：《Java 企业级应用》期末软件设计
- **作者信息**：`20240395` · `严浩睿` · `2024级 计算机科学与技术03班`
- **指导教师**：`杨瑞龙`

## 1. 工程模块与端口分配

| 模块 / 目录 | 端口 | 独立数据库 | 职责说明 |
|---|---|---|---|
| `gradecloud/gradecloud-common` | - | - | 统一返回包装 `Result<T>`、`ErrorCode`、JWT、PBKDF2、HMAC-SHA256 内部防绕过签名工具 |
| `gradecloud/gradecloud-api` | - | - | 跨服务 DTO、OpenFeign 客户端、Resilience4j `FallbackFactory`、零信任上下文拦截器与权限切面 |
| `gradecloud/gradecloud-registry` | `8761` | - | Netflix Eureka 服务注册中心 |
| `gradecloud/gradecloud-gateway` | `8080` | - | WebFlux 网关：边缘 JWT 验签、令牌桶限流、HMAC 签发、`X-Trace-Id` 注入、治理中心 `/ops/governance`、OpenAPI 聚合、前端 SPA 托管 |
| `gradecloud/gradecloud-auth` | `8081` | `gradecloud_auth` | 认证授权、PBKDF2 口令防护、JWT 双 Token 轮换与重放检测、RBAC 动态菜单、集中审计日志、SSE 实时通知 |
| `gradecloud/gradecloud-academic` | `8082` | `gradecloud_academic` | 学生/教师/课程/教学班管理、Saga 建号补偿与删除引用远程守卫 |
| `gradecloud/gradecloud-score` | `8083` | `gradecloud_score` | 选退课、四分项策略录分、窗口函数排名、学业预警、Excel 异步导入导出、Transactional Outbox、AI 学业诊断与评语生成 |
| `gradecloud-ui` | `5173`（dev） | - | Vue 3.5 + Vite 7 + Element Plus + ECharts 学籍公文视觉风格前端 |

## 2. 快速构建与运行

1. 启动本地 MySQL 8.4（端口 `3306`，默认 `root/root`），执行初始化建库脚本：
   ```sql
   SOURCE sql/init-databases.sql;
   ```
   各业务微服务首次启动时会自动执行各自库下的 `schema.sql` 与 `data.sql` 初始化演示数据。
2. 构建前后端全量产物（`Vite` 构建前端并拷贝至网关静态资源目录后执行 Maven 打包）：
   ```bat
   gradecloud\build-all.bat
   ```
3. 一键启动与停止 5 服务集群：
   ```bat
   gradecloud\start-all.bat
   gradecloud\stop-all.bat
   ```
4. 端到端全链路自动化回归测试（21 项断言）：
   ```bash
   python gradecloud/smoke-microservices.py
   ```
5. 访问统一入口：`http://localhost:8080`
   - 聚合 Swagger UI：`http://localhost:8080/swagger-ui.html`
   - Eureka 控制台：`http://localhost:8761`
