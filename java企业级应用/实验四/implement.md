# 基于SpringBoot的前后端分离学生成绩管理系统 - 详细实现规范（Implement）

> 本文档是施工级实现指南：所有类、页面、SQL、脚本必须严格按照本文档实现。
> 配套方案见 [plan.md](plan.md)；阶段编号 M0-M9 与 plan §10 一一对应。
> 后端工程：`gradeboot/`，根包 `com.cqu.gradeboot`，端口 8080；前端工程：`gradeboot-ui/`，dev 端口 5173；数据库：`gradeboot_db`。

---

## 0. 全局约定

1. **编码**：所有源码/页面/SQL/资源 UTF-8；`pom.xml` 显式 UTF-8；前端源文件 UTF-8（无 BOM）。
2. **bat 脚本**：内容纯 ASCII + CRLF 行尾（历史坑），注释用英文。
3. **Java**：`maven.compiler.release=17`（运行于 JDK21）；不使用 Lombok；实体显式 getter/setter。
4. **命名**：
   - 权限码 `模块:操作`（如 `score:edit`）；角色码 `ADMIN/TEACHER/STUDENT`；
   - 后端包：`config/ common/ security/ support/ auth/ rbac/ biz/ stats/ task/ notify/ event/ excel/ strategy/`（support/=组合根与启动引导类，如 AuthorizationFacade）
   - 前端目录：`api/ components/ directives/ layout/ router/ stores/ utils/ views/`
5. **REST 约定**：统一前缀 `/api`；`GET 分页列表 / POST 新增 / PUT /{id} 修改 / DELETE /{id} 删除`；动作类 POST 子路径（`/api/scores/publish`）；成功 `Result{code:0,message:"success",data}`；失败 `code=4xx/5xx`；分页返回 `PageResult{records,total,size,current}`。
6. **错误处理**：Service 抛 `BizException(ErrorCode)`；`@RestControllerAdvice` 全局兜底；`@Valid` 校验失败返回 400 与字段明细。
7. **时间**：实体统一 `LocalDateTime`；Jackson 全局 `yyyy-MM-dd HH:mm:ss`、时区 Asia/Shanghai。
8. **日志**：SLF4J → `logs/gradeboot.log`（按天+10MB 滚动）；审计走 Spring Event 异步落库，不进日志文件噪音。
9. **注释**：每个类/方法中文 Javadoc，复杂 SQL 行注释（zip 提交要求）。
10. **前端约定**：组件 `<script setup>` 组合式 API；store 三件（auth/permission/notify）；请求层一律走 `api/request.js` 封装，禁止裸 axios；**本地持久化一律走 `utils/storage.js`**（JSON 系 readJson/writeJson + raw 系 readRaw/writeRaw，禁止散落裸调 localStorage）。
11. **优先级纪律**：特色功能 P0/P1/P2（plan §7）——P0 未完成前不动 P2；砍单从 P2 往上砍。
12. **每完成一个 M 阶段 `git commit`**；交付前打 tag。

### 0.1 版本锁定表（M0 一次性锁定，后续不得漂移）

| 依赖 | 版本 | 备注 |
| --- | --- | --- |
| spring-boot-starter-parent | 3.5.7 | 若本地仓库已有 3.5.x 就近取用 |
| mybatis-plus-spring-boot3-starter | 3.5.12 | **必须 boot3 starter** |
| mysql-connector-j | parent 管理 | — |
| jjwt-api/impl/jackson | 0.12.6 | 0.12 新 API |
| springdoc-openapi-starter-webmvc-ui | 2.8.9 | Swagger UI |
| poi-ooxml | 5.2.5 | 延续实验三 |
| caffeine | parent 管理 | 权限缓存 |
| node / npm | v24 / 11 | 已装 |
| vue / vite / element-plus / pinia / vue-router / axios / echarts | ^3.5 / ^7 / ^2.10 / ^3 / ^4.5 / ^1 / ^5.6 | package.json 锁定 |

---

## M0 双工程骨架

**目标**：两个工程独立可跑通，版本锁定，bat 三脚本就位。

### M0.1 后端 gradeboot 骨架

`pom.xml`（全文）：

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>
  <parent>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-parent</artifactId>
    <version>3.5.7</version>
    <relativePath/>
  </parent>
  <groupId>com.cqu</groupId>
  <artifactId>gradeboot</artifactId>
  <version>1.0.0</version>
  <properties>
    <java.version>17</java.version>
    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
    <mybatis-plus.version>3.5.12</mybatis-plus.version>
    <jjwt.version>0.12.6</jjwt.version>
    <springdoc.version>2.8.9</springdoc.version>
    <poi.version>5.2.5</poi.version>
  </properties>
  <dependencies>
    <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-web</artifactId></dependency>
    <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-validation</artifactId></dependency>
    <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-aop</artifactId></dependency>
    <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-cache</artifactId></dependency>
    <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-actuator</artifactId></dependency>
    <dependency><groupId>com.baomidou</groupId><artifactId>mybatis-plus-spring-boot3-starter</artifactId><version>${mybatis-plus.version}</version></dependency>
    <dependency><groupId>com.mysql</groupId><artifactId>mysql-connector-j</artifactId><scope>runtime</scope></dependency>
    <dependency><groupId>com.github.ben-manes.caffeine</groupId><artifactId>caffeine</artifactId></dependency>
    <dependency><groupId>io.jsonwebtoken</groupId><artifactId>jjwt-api</artifactId><version>${jjwt.version}</version></dependency>
    <dependency><groupId>io.jsonwebtoken</groupId><artifactId>jjwt-impl</artifactId><version>${jjwt.version}</version><scope>runtime</scope></dependency>
    <dependency><groupId>io.jsonwebtoken</groupId><artifactId>jjwt-jackson</artifactId><version>${jjwt.version}</version><scope>runtime</scope></dependency>
    <dependency><groupId>org.springdoc</groupId><artifactId>springdoc-openapi-starter-webmvc-ui</artifactId><version>${springdoc.version}</version></dependency>
    <dependency><groupId>org.apache.poi</groupId><artifactId>poi-ooxml</artifactId><version>${poi.version}</version></dependency>
    <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-test</artifactId><scope>test</scope></dependency>
  </dependencies>
  <build>
    <finalName>gradeboot</finalName>
    <plugins>
      <plugin><groupId>org.springframework.boot</groupId><artifactId>spring-boot-maven-plugin</artifactId></plugin>
    </plugins>
  </build>
</project>
```

`application.yml`（全文，profile 差异用 `application-dev.yml` 覆盖）：

```yaml
server:
  port: 8080
spring:
  application.name: gradeboot
  datasource:
    url: jdbc:mysql://localhost:3306/gradeboot_db?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true
    username: root
    password: root
    hikari:
      maximum-pool-size: 10
      connection-timeout: 8000
  sql.init:
    mode: always
    schema-locations: classpath:sql/schema.sql
    data-locations: classpath:sql/data.sql
  jackson:
    date-format: yyyy-MM-dd HH:mm:ss
    time-zone: Asia/Shanghai
    generator:
      write-bigdecimal-as-plain: true
mybatis-plus:
  configuration:
    map-underscore-to-camel-case: true
    log-impl: org.apache.ibatis.logging.slf4j.Slf4jImpl
  global-config:
    banner: false
jwt:
  secret: "gradeboot-jwt-secret-key-please-change-2026-cqu-03"
  access-ttl-minutes: 120
  refresh-ttl-days: 7
gradeboot:
  login:
    max-fail: 5
    lock-minutes: 10
  task:
    pool-size: 2
  cors:
    allowed-origin: "http://localhost:5173"
logging:
  file.name: logs/gradeboot.log
  level:
    com.cqu.gradeboot: info
```

骨架类（本阶段 6 个）：

```
GradeBootApplication        # @SpringBootApplication @MapperScan("com.cqu.gradeboot.**.mapper")
common/Result<T>            # code/message/data + ok()/fail() 静态工厂
common/PageResult<T>        # records/total/size/current
common/PageQuery            # page/size/keyword（分页参数基类）
common/ErrorCode            # 枚举：UNAUTHORIZED(401) FORBIDDEN(403) NOT_FOUND(404) BAD_REQUEST(400) METHOD_NOT_ALLOWED(405) LOGIN_LOCKED(423) CONFLICT(409) SERVER_ERROR(500)
common/BizException         # extends RuntimeException，携带 ErrorCode
config/GlobalExceptionHandler  # @RestControllerAdvice：BizException/MethodArgumentNotValidException/兜底
config/PingController       # GET /api/ping → Result.ok("gradeboot ok")（骨架验收用）
```

bat 脚本（纯 ASCII + CRLF）：

```
build.bat   # mvn -q -DskipTests package（输出 target\gradeboot.jar）
run.bat     # 检测 3306（未启动提示先跑 tools\mysql-start.bat）→ mysql -u root -proot -e "CREATE DATABASE IF NOT EXISTS gradeboot_db DEFAULT CHARSET utf8mb4"
            # → chcp 65001 → java -Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8 -jar target\gradeboot.jar
stop.bat    # netstat -ano 找 8080 监听 PID → taskkill /F /PID
build-ui.bat# M0 后启用：cd gradeboot-ui && npm install && npm run build → xcopy dist → ..\gradeboot\src\main\resources\static\  /E /Y
```

**验收**：`mvn package` 出 jar；`run.bat` 启动后 `http://localhost:8080/api/ping` 返回 `{"code":0,...}`；`/swagger-ui.html` 可打开。

### M0.2 前端 gradeboot-ui 骨架

`package.json` scripts：`dev/build/preview`；`vite.config.js`：

```js
export default defineConfig({
  plugins: [vue()],
  server: { port: 5173, proxy: { '/api': 'http://localhost:8080', '/v3': 'http://localhost:8080' } },
  resolve: { alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) } }
})
```

骨架文件：`index.html`、`src/main.js`（挂 ElementPlus + 路由 + pinia + 图标注册）、`src/App.vue`、`router/index.js`（仅 /login）、`views/login/index.vue`（空表单壳）、`layout/MainLayout.vue`（el-container 空壳）、`api/request.js`（axios 实例 baseURL `/api`）。

**验收**：`npm run dev` 打开 5173 登录壳页无报错；proxy 转发 `/api/ping` 成功。

---

## M1 数据层（建表 / 种子 / MyBatis-Plus）

### M1.1 sql/schema.sql（幂等 DDL 全文，`CREATE TABLE IF NOT EXISTS`，utf8mb4/InnoDB）

```sql
-- ========== RBAC 七表（沿用实验二/三结构） ==========
sys_user            (id PK AI, username UK, password, real_name, email, phone, status TINYINT, last_login_at, created_at, updated_at)
sys_role            (id PK AI, code UK, name, parent_id, data_scope VARCHAR(10), status, remark, created_at, updated_at)
sys_permission      (id PK AI, code UK, name, type VARCHAR(10), parent_id, path, icon, sort INT, status, created_at)
sys_resource        (id PK AI, code UK, name, url, method, status, created_at)
sys_user_role       (user_id, role_id, PK(user_id,role_id))
sys_role_permission (role_id, permission_id, PK(role_id,permission_id))
sys_audit_log       (id PK AI, user_id, username, module, operation, target, result TINYINT, error_msg VARCHAR(500), ip VARCHAR(45), duration_ms INT, created_at, KEY idx_created(created_at), KEY idx_user(user_id))
-- ========== 新增三表 ==========
sys_login_token     (id PK AI, user_id, token_hash CHAR(64) UK, expires_at, revoked TINYINT, created_at, KEY idx_user(user_id))
sys_notification    (id PK AI, user_id, title VARCHAR(100), content VARCHAR(500), type VARCHAR(10), is_read TINYINT, created_at, KEY idx_user_read(user_id,is_read))
biz_warning         (id PK AI, student_id, class_id NULL, course_id NULL, warning_type VARCHAR(20), level VARCHAR(10), content VARCHAR(200), status VARCHAR(10), created_at, KEY idx_student(student_id))
-- ========== 业务六表（沿用实验三结构） ==========
biz_student         (id PK AI, sno UK, name, gender TINYINT, major VARCHAR(50), admin_class VARCHAR(20), phone, status, user_id NULL, created_at, updated_at)
biz_teacher         (id PK AI, tno UK, name, title, dept, user_id NULL, created_at, updated_at)
biz_course          (id PK AI, cno UK, name, credit DECIMAL(3,1), hours INT, course_type VARCHAR(10), created_at)
biz_class           (id PK AI, class_no UK, name, course_id, teacher_id, term VARCHAR(20), capacity INT, status, created_at)
biz_score           (id PK AI, student_id, class_id, ordinary DECIMAL(5,1) NULL, mid_term DECIMAL(5,1) NULL, experiment DECIMAL(5,1) NULL, final_exam DECIMAL(5,1) NULL,
                     total DECIMAL(5,1) NULL, grade VARCHAR(2) NULL, status TINYINT DEFAULT 0, published_at DATETIME NULL, created_at, updated_at, UNIQUE uk_sc(student_id,class_id))
biz_task            (id PK AI, task_no UK, task_type VARCHAR(20), status VARCHAR(10), progress INT, total INT, success_count INT, failed_count INT, result_summary VARCHAR(500), operator_id, created_at, finished_at)
```

> 施工时写成完整 CREATE TABLE 语句（含 COMMENT）；status 约定：用户/角色 1 启用 0 禁用；成绩 0 草稿 1 已发布；token revoked 0 有效 1 吊销；预警 status NEW/READ/RESOLVED。

### M1.2 sql/data.sql（`INSERT IGNORE` + 固定 ID，幂等）

种子清单：

| 项 | 内容 |
| --- | --- |
| 用户 | admin/Admin@123、t001/Teacher@123、s001/Student@123（PBKDF2 哈希由 DbSeedRunner 生成——**密码哈希不进 SQL**，data.sql 只插占位，启动时 Runner 检测占位标记并回填真实哈希） |
| 角色 | ADMIN(ALL)、TEACHER(SELF)、STUDENT(SELF)；TEACHER→AUDIT_VIEWER 演示角色继承可省（P2） |
| 权限树 | MENU：/dashboard、/biz/students、/biz/teachers、/biz/courses、/biz/classes、/biz/selects、/score/center、/stats/analysis、/stats/warnings、/rank/gpa、/notify/center、/mine/scores、/mine/select、/profile、/rbac/users、/rbac/roles、/rbac/permissions、/rbac/resources、/rbac/audits、/rbac/tasks；OP：对应 §5.1 全部操作码（student:list/create/update/delete、score:list/edit/generate/publish/import、rank:view、warn:view/handle、stats:view、my:score、rbac:user/role/perm/res/audit/task/metrics、notify:view、select:list/select/drop…） |
| 绑定 | admin→ADMIN 全量；t001→TEACHER（业务**只读 list 码**+成绩+统计+预警——名册写操作仅 ADMIN，plan §5.1 口径）；s001→STUDENT（选课+我的成绩+通知+个人中心，13 条）；**rank:view 仅 TEACHER/ADMIN**（学生 GPA 排名接口走 my:score，防 URL 级越权） |
| 业务数据 | 2 教师（张伟/李芳）、8 门课、30 学生（学号 2024039501-2024039530，行政班 计算机2401/2402 各 15 人）、6 教学班、成绩 90 行（**85 已发布 + 5 行草稿样本**，每班 2-3 个不及格样本，保证排名/雷达/预警/大屏首开有数据）、3 条通知样例、**3 条预警样例（2 COURSE_FAIL + 1 GPA_LOW）** |

### M1.3 MyBatis-Plus 配置

`config/MybatisPlusConfig`：
- `MybatisPlusInterceptor` + `PaginationInnerInterceptor(DbType.MYSQL)`（分页必须手动注册，否则 Page 不生效）；
- `MetaObjectHandler`：insert 自动填 `createdAt`，insert/update 填 `updatedAt`（实体字段 `@TableField(fill=...)`）。

实体 16 个（`rbac/entity/` + `biz/entity/`），均 `@TableName` + `@TableId(type=AUTO)`；Mapper 16 个 extends `BaseMapper<T>`（`@MapperScan` 已覆盖）；复杂查询（排名/统计）在 Mapper 注解 SQL 或 XML 中手写。

**验收**：启动日志建表+种子成功；Swagger 里 students 列表接口返回 30 条。

---

## M2 认证鉴权全链路（JWT / 拦截器 / AOP / 缓存）★核心阶段

### M2.1 后端安全组件（security/ + auth/）

| 类 | 职责（关键签名） |
| --- | --- |
| security/JwtProperties | `@ConfigurationProperties(prefix="jwt")`：secret/accessTtlMinutes/refreshTtlDays |
| security/JwtTokenProvider | `String createAccess(long,String,Set[,long ttlMinutes])`（HS256，claims：uid/uname/roles；带 ttlMinutes 重载供 M7 SSE 5 分钟短时 token）；`TokenPayload parse(String)`；密钥 `Keys.hmacShaKeyFor(secret.getBytes())`（≥32 字节） |
| security/RefreshTokenService | 签发（随机 256bit → SHA-256 存 sys_login_token）/轮换（旧 revoked=1 + 换新；**60 秒幂等窗口**：窗口内旧 token 复用返回同一新对，logout/过期/重启后判真重放 → 吊销全部会话 + 423 + 审计）/吊销（logout） |
| security/LoginUser | 不可变快照：userId/username/roles(Set)/permissions(Set)/dataScope |
| security/UserContext | `ThreadLocal<LoginUser>` + `getRequired()`；拦截器 afterCompletion 必须 remove（线程池复用泄漏坑） |
| security/RequiresPermission | `@Target(METHOD)` RUNTIME，value=权限码 |
| security/PermissionAspect | `@Aspect @Component`；`@Around("@annotation(requiresPermission)")` → UserContext 校验 → 无权限抛 BizException(FORBIDDEN) 并发审计事件 |
| security/JwtAuthInterceptor | preHandle：放行白名单（/api/auth/login、/captcha、/refresh）→ 取 Authorization Bearer → parseAccess → UserContext 注入；**SSE 端点额外接受 ?access_token=** |
| security/PermissionInterceptor | URL 级：按 §5.1 表前缀映射权限码（MENU 级不拦，OP 级拦） |
| security/CaptchaService | Java2D 4 位验证码 → Caffeine cache（cid→code，2 分钟 TTL） |
| security/LoginGuard | 失败计数（**key=username**，任一来源可锁号属既定取舍——解锁走 M3 管理员重置密码），≥5 次锁 10 分钟（Caffeine + 过期自动解锁） |
| auth/AuthController | POST /api/auth/captcha(GET)/login/refresh/logout、GET /api/auth/me（返回 LoginUser + MENU 权限树） |
| support/AuthorizationFacade | `@Cacheable(cacheNames="userPerms", key="#userId")` 聚合用户权限（角色继承链∪）；`@CacheEvict` 点：角色授权/用户分配角色/权限修改——**缓存失效必须在此层做，不散落在 Controller** |
| config/SecurityBeans | PasswordEncoder(PBKDF2 实验二迁移)、CacheManager(Caffeine, expireAfterWrite 5min)；事件发布器为 event/AuditPublisher（统一发布收口 + try-catch 兜底 + currentIp XFF 口径） |

`config/WebMvcConfig`：注册两拦截器（order：Jwt→Permission）；dev profile 注册 CORS（allowedOrigin=/cors.allowed-origin）；`ErrorViewRegistrar`：404 → forward /index.html（**排除路径**：/api/**、/actuator/**、/v3/api-docs、/swagger-ui——未知 API 路径由 ApiNotFoundController 返回 JSON 404）。

审计事件：`event/AuditEvent`（module/operation/target/result/errorMsg/durationMs）→ `event/AuditEventListener`（`@Async("auditExecutor") @EventListener`）落 sys_audit_log；业务 Service 写操作与鉴权失败均发布。

`config/AsyncConfig`：两个 `ThreadPoolTaskExecutor`：`auditExecutor`(core1/max2) 与 `taskExecutor`(core2/max4，queue 100，Rejected=CallerRuns)；`@EnableAsync`。

**验收**（Swagger/HTTP 文件逐条）：无 token 401；s001 无权限 403；登录→me→refresh 轮换→**旧 refresh 再用：60 秒幂等窗口内返回同一新对（HTTP 0，良性并发），logout 后/窗口过期/跨重启后复用被拒（423）**；5 次错密码锁定 423。（自动化：smoke-auth.bat check 1-9，其中 check 9 用 `-Djwt.access-ttl-minutes=1` 自动验证 401 静默续期）

### M2.2 前端认证与动态路由（★核心）

```
stores/auth.js     # token 对 {access, refresh} + user；localStorage 持久化；login/refresh/logout 动作
stores/permission.js # menuTree + 动态路由生成 + permissionSet；ensureRoutes(router) 幂等
api/request.js     # 请求拦截器注入 Bearer；
                   # 响应拦截器：code==401 → 单飞刷新（模块级 pending promise 队列）→ 换新对重放原请求；刷新失败清 store 跳 /login
router/index.js    # 静态路由：/login；全局守卫 beforeEach：无 token→/login；有 token 且未生成动态路由→ GET /api/auth/me → 按 MENU 树递归 addRoute(children 映射 views/ 页面) → next({...to, replace:true})（解决刷新白屏）
directives/permission.js # v-permission="'score:edit'"，无权限 removeChild
layout/MainLayout.vue    # el-aside（el-menu 由 menuTree 渲染，icon 支持）+ el-header（通知红点 badge、深浅切换、用户下拉：个人中心/退出）+ el-main(router-view)
views/login/index.vue     # 表单 + 验证码图（GET /api/auth/captcha 返回 {cid, image(base64)}，点击刷新）+ 登录错误提示（423 显示锁定剩余分钟）
```

动态路由映射约定：MENU 权限 `path`（如 `/score/center`）→ 前端路由表 `ROUTE_MAP = { '/dashboard': ()=>import('@/views/dashboard/index.vue'), ... }`（构建期静态 import 表，避免运行时拼路径）。

**验收**：三角色登录菜单各异；手输无权路由跳 404；手动改 localStorage token 为垃圾值自动跳登录；401 静默续期演示（把 access TTL 调 1 分钟实测）。

---

## M3 RBAC 管理模块（API + 页面）

Controller×6（`rbac/controller/`）：UserController、RoleController、PermissionController、ResourceController、AuditController、TaskController；Service 实现 CRUD + 保护规则（迁移实验二）：

- 用户：禁删/禁禁用自己与 admin；分配角色后 `@CacheEvict userPerms`；重置密码同时解锁 LoginGuard；
- 角色：内置角色(ADMIN/TEACHER/STUDENT)禁删；被绑定/有子角色禁删；授权走表达式解析可省，直接穿梭框（el-transfer）勾选权限；
- 权限：有子权限/被引用禁删；MENU 必填 path；
- 审计：多条件分页（模块/结果/时间段/关键字）+ 按 today/yesterday/week 预设；
- 任务：列表（本人 or 全部按权限）+ 详情。

页面（`views/rbac/`）：users/roles/permissions/resources/audits/tasks 六页。风格统一：搜索栏 + el-table + 分页 + 抽屉(el-drawer)表单 + 删除气泡确认(el-popconfirm) + 状态标签(el-tag)。角色页含权限树勾选（el-tree check-strictly=false）。

**验收**：六页 CRUD 走通；改权→缓存失效闭环（student 越权 403 → admin 授权 → student 立即可访问，无需重新登录——这条录屏必演示）。

---

## M4 业务管理模块（API + 页面）

Controller×5（`biz/controller/`）：StudentController、TeacherController、CourseController、ClassController(教学班)、SelectController(选课)。

- 学生绑定账号：新增学生可选绑定新 STUDENT 账号（自动建 sys_user + user_id 回填）；
- 选课：容量校验、重复选课校验、退课仅限未发布成绩的班级；
- 数据权限落地：List 查询按 LoginUser.dataScope 强制拼接过滤（TEACHER→teacher_id、STUDENT→student_id），越权单查 403。

页面（`views/biz/`）：students/teachers/courses/classes/selects 五页，同 M3 风格；教学班列表展示"课程/教师/人数/容量"关联列（Service 层 VO 组装，禁止前端循环请求）。

**验收**：五模块 CRUD；学生 s001 只见本人选课；教师 t001 只见任教班。

---

## M5 成绩中心（策略模式 + 排名 + 统计）★业务核心

### M5.1 策略包（strategy/）

- `ScorePolicy`（接口：`BigDecimal total(Score s)`）→ `DefaultScorePolicy`（20/20/20/40）；`ScorePolicyFactory` 按课程类型（实验课 → 15/15/30/40）；
- `SimulateStrategy`：按正态分布生成四分项（迁移实验一随机生成思路）；
- `GpaPolicy`：分数→绩点映射（90-100→4.0、85-89→3.7、82-84→3.3、78-81→3.0、75-77→2.7、72-74→2.3、68-71→2.0、64-67→1.5、60-63→1.0、<60→0）。

### M5.2 ScoreController + Service

- `GET /api/classes/{id}/scores`：班级成绩表（含分项、总分、等级、状态）；仅任教教师/ADMIN；
- `PUT /api/scores/{id}`：分项录入（部分更新，自动重算 total/grade）；
- `POST /api/scores/generate`：模拟生成全班分项（status 保持草稿）；
- `POST /api/scores/publish`：全部分项齐→重算→status=1→published_at→**发布 AuditEvent + 通知事件**（成绩发布 → 每位选课学生 sys_notification 一条 + SSE 实时推送）；**通知事件走独立事件类（如 event/ScorePublishedEvent + 独立监听器），不得复用 AuditPublisher**（审计可吞异常、通知不可静默丢，二者失败语义不同，implement.md 坑 27 的 AuditPublisher 语义是审计专用）
- `GET /api/scores/export?classId=`：SXSSF 导出带样式 xlsx（表头样式/冻结首行/斑马纹，`filename*=UTF-8''` 中文编码）。

### M5.3 排名查询（用户点名需求）

- `GET /api/rank/class/{id}`（教师/ADMIN）：`SELECT s.student_id, st.name, s.total, RANK() OVER (ORDER BY s.total DESC) rk FROM biz_score s ... WHERE class_id=? AND status=1`；
- `GET /api/my/scores`（STUDENT）：本人成绩单，每门课附 `rank/total_count`（发布后才可见，草稿返回 null）；
- `GET /api/rank/gpa`（STUDENT）：行政班 GPA 排名：逐课绩点×学分加权 → 本人名次 + 前后一名姓名脱敏（`张*`）+ 班级人数；
- `GET /api/stats/radar/{studentId}`：四分项 vs 班级均值（ECharts radar 数据对）。

### M5.4 统计（stats/）

`StatsController`：`GET /api/stats/class/{id}`（直方图分箱 0-59/60-69/70-79/80-89/90-100、平均分/及格率/优秀率、分数段人数表）；`GET /api/stats/bigscreen`（多班对比：平均分/及格率/Top10，深色大屏）。

页面：`views/score/`（classList + entry 行内编辑 el-input-number + 工具条：生成/发布/导入/导出）、`views/stats/`（analysis + bigscreen 全屏深色 + radar）、`views/mine/`（myScores 含**名次列高亮**、myRank GPA 卡片）、`views/biz/selects`（学生选课）。

**验收**：教师录入→生成→发布；学生端即时收到通知并看到成绩与"第 N 名/共 M 人"；雷达图均值正确；xlsx 打开正常。

---

## M6 Excel 模板导入 + 异步任务

流程（对位实验三 CSV 导入，升级 POI xlsx）：

```
教师下载模板 GET /api/scores/template（XSSF：表头+示例行+填写说明 sheet，列：学号|平时|期中|实验|期末）
→ 上传 POST /api/scores/import（MultipartFile + classId）
→ 立即建 biz_task(QUEUED) 返回 taskNo（前端跳转/弹出进度对话框）
→ @Async("taskExecutor") 解析：逐行校验（学号存在/数值范围/重复）→ 成功 upsert biz_score(status=0 草稿)
→ 每 10 行 task.progress 更新 → 完成写 result_summary（成功 N 失败 M + 失败明细前 5 条）
→ 前端 GET /api/tasks/{no} 1.5s 轮询 → 完成/失败终态停轮询
```

`excel/ScoreTemplateExporter`、`excel/ScoreExcelImporter`（POI；DataFormatter 读单元格防科学计数法）；`task/TaskService` 状态机 QUEUED→RUNNING→SUCCESS/FAILED（异常捕获落 FAILED）。**定界口径**：biz_task 查询 API 在 `rbac/service/TaskService`（权限 rbac:task），M6 写侧状态机放 `task/` 包并复用 `biz/TaskStatus` 枚举——同名双 Service 按读写分属两包，状态常量单一来源。

页面：导入交互内嵌 `views/score/center` 对话框（两态：上传态→进度面板态；el-upload 手动上传 + 进度 el-progress + 失败明细表格）；任务管理在 `views/rbac/tasks` 页（列表 5s 轮询 + 详情抽屉 + 取消任务）。

**验收**：下载模板→改 30 行→导入→进度走完→数据正确→失败行明细可见；任务页状态一致。

---

## M7 预警中心 / 通知中心(SSE) / Dashboard / 个人中心 / 大屏

### M7.1 学业预警中心（biz/ + views/stats/warnings.vue）

- 生成时机：**成绩发布事件**触发 `WarningEvaluator`（@Async 监听）：单科 total<60 → COURSE_FAIL(HIGH)；行政班 GPA<2.0 → GPA_LOW(MID)；快照 upsert biz_warning（同人同类型未解决则更新）+ 推送通知；
- `GET /api/warnings`（教师看任教班/ADMIN 全部；筛选：级别/类型/处理状态）；`PUT /api/warnings/{id}/handle` 处理（状态 NEW→READ→RESOLVED；越权：教师仅任教班）；
- 学生端：`GET /api/my/warnings` 只看本人（P1）。

### M7.2 通知中心（notify/ + views/notify/center.vue）

- `NotificationService`：发布/查询（分页）/已读（单条/全部）；
- `SsePushService`：`SseEmitter` 注册表（userId→emitters，CopyOnWrite 支持多标签页）+ 30s 心跳调度（防代理断连）+ 移除时清理；
- 事件链：成绩发布/导入完成/预警生成 → publish 事件 → 落库 + emitter.send（Event: "notify"，payload：title）；
- 前端：登录成功后 `new EventSource('/api/notifications/stream?access_token='+token)`；onmessage → notify store 未读数 +1（ElNotification toast）；页面：通知列表 + 一键已读 + 红点 badge。

### M7.3 其余

- Dashboard `GET /api/dashboard/stats`：按角色裁剪（ADMIN：全库计数+今日审计+任务脉动；TEACHER：任教班计数+待发布；STUDENT：选课数+GPA+未读）；页面卡片 + ECharts 折线（近 7 日审计）；
- 个人中心 `views/profile/index.vue`：资料修改 + 改密（旧密码校验，改密后吊销全部 refresh 强制下线——安全设计点）；
- 大屏：`views/stats/bigscreen.vue`，深色主题 + ECharts 群图 + requestAnimationFrame 平滑（P1：自动轮播班级）。

**验收**：发布成绩→学生 3 秒内红点+toast；预警列表流转正常；Dashboard 数字与库一致。

---

## M8 收尾（OpenAPI / Actuator / 测试 / 回归）

- springdoc：`OpenApiConfig`（标题/版本/作者 + Bearer 安全方案，Swagger 可直接调受保护接口）；生产 profile 关闭文档（`springdoc.api-docs.enabled=false`）——报告写"文档即契约"；
- Actuator：仅暴露 health,info,metrics；`management.endpoint.health.show-details=when-authorized`；
- 测试（src/test，JUnit5）：
  - `JwtTokenProviderTest`：签发/过期/篡改；
  - `ScorePolicyTest`、`GpaPolicyTest`：边界值；
  - `AuthFlowMockMvcTest`（@SpringBootTest+MockMvc）：登录→me→越权 403→refresh 轮换→登出吊销；
  - `ScorePublishMockMvcTest`：录入→发布→学生可见+名次正确。
- 全量回归清单（录表进报告）：

| # | 场景 | 预期 |
| --- | --- | --- |
| R1 | 三角色登录菜单差异 | 各自菜单/路由正确 |
| R2 | 无 token/假 token/过期 token | 401 → 前端静默续期或跳登录 |
| R3 | 越权（学生改成绩/教师看别班） | 403 + 审计留痕 |
| R4 | 授权→缓存失效闭环 | 改权无需重登立即生效 |
| R5 | 5 次失败锁定 | 423 + 提示剩余分钟 |
| R6 | 成绩全流程 | 录入→生成→发布→学生可见+名次 |
| R7 | Excel 导入 | 进度/成功失败统计/数据落库 |
| R8 | SSE 通知 | 发布后学生 3 秒内收到 |
| R9 | 预警生成与流转 | 发布触发/处理状态流转 |
| R10 | 刷新页面（动态路由直达） | 不白屏不 404 |
| R11 | 生产形态 A 启动 | jar 同源服务 SPA+API |
| R12 | 深浅主题切换 | 全站主题一致 |

**验收**：测试全绿；R1-R12 全过并截图（报告"实验结果"素材）。

---

## M9 验收与交付

### M9.1 报告 docx

按模板四部分成稿（沿用实验一/三 python-docx + PlantUML + Word→PDF + PyMuPDF 目检流水线）；内容映射按 plan §11 逐项落图：功能组织图/架构图（含部署双形态）/请求时序图（登录+发布推送）/类图（鉴权切面+策略）/DDL 截图/Swagger 截图/AI 使用截图（本 plan-implement 对话 + IDEA 辅助实录）。**安全设计章节必须注明**：PBKDF2 迭代 10000 次系与实验二口径统一的既定取舍（低于 OWASP 对 PBKDF2-HmacSHA256 建议量级，教学演示环境可接受，生产应提升至 60 万+）。

### M9.2 源码 zip

`20240395严浩睿4-基于SpringBoot的前后端分离学生成绩管理系统.zip`：含 `gradeboot/`（源码+pom+sql+bat+README，排除 target/logs/.idea）+ `gradeboot-ui/`（源码，**排除 node_modules/dist**）+ 根 README.md（一键跑通：mysql-start → build → build-ui → run → 演示账号表）。

### M9.3 MP4（≤20M 真人配音）

- 脚本 4-6 分钟：开场介绍（30s）→ 三角色登录对比（60s）→ 管理端 RBAC+授权缓存闭环（60s）→ 教师录分/发布/排名（60s）→ 学生端成绩+排名+SSE 通知（60s）→ 收尾架构总结（30s）；
- 录制：OBS 1280×720；**配音：真人朗读**（录音笔/手机麦均可，禁 AI 音频）；剪辑后 `ffmpeg -i raw.mp4 -vf scale=1280:720 -vcodec libx264 -crf 28 -acodec aac -b:a 64k final.mp4` 压到 ≤20M；
- **QQ 浏览器实测可播放**后再交付；命名 `20240395严浩睿4-….mp4`。

---

## M10 前端视觉升级（Aurora 设计语言，规范见 ui-beautify.md）

报告成稿后追加的全站视觉迭代（用户要求"华丽效果"，调研 soybean-admin/EP Theming/DataV/glassmorphism 后落地方案）：

- **新增依赖仅两个**：`@kjgl77/datav-vue3`（大屏边框装饰，具名按需引入只进 bigscreen 懒加载块）、`canvas-confetti`（发布成功彩带，3.6KB）；其余全部自研（styles/index.css 设计令牌 + CountUp.vue + ParticleField.vue + chartTheme.js）；
- **EP 主色覆盖纪律**：`--el-color-primary` 必须连派生 light-3/5/7/8/9 + dark-2 成组覆盖，且 `:root` 与 `html.dark` 双套（官方 Theming 口径，只改基色会按钮/标签错位）；
- **契约零破坏验收**：shots.py 26 张截图（登录 placeholder/`.login-btn`/`.theme-toggle`/各页根类/`.el-statistic__number` 等 DOM 契约清单钉死在 ui-beautify.md §4）全部复拍成功；后端零改动；
- 迭代期修复 2 个缺陷：大屏重写漏 `import { useRouter }`（生产构建不报错、运行时 ReferenceError——vite 对未知标识符按全局处理，懒加载页务必实跑验证）；截图启动误加 `--spring.profiles.active=prod` 导致 swagger 404 超时（M8 已在 prod 关文档，截图流水线必须用默认 profile）。

---

## M11 前端审美重构（学籍公文设计语言，概念稿 design-concepts/）

用户评审 M10 观感"AI 味重"后，按"先调研→出四方向概念稿→用户定夺→施工"流程整体重构：

- **调研**：AI 生成 UI 同质化成因（紫渐变/玻璃拟态/均匀卡片海=模型中位数输出）+ Anthropic frontend-design skill 准则（克制/留白/衬线/拒绝 indigo 与 emoji 图标）；
- **四方向概念稿**（design-concepts/concept-a~d.html + PNG，git 留档）：纸面学报 / 石墨仪表 / 学籍公文 / 白瓷瑞士，每张含登录+仪表盘+成绩表三段实景，用户选定 C 学籍公文；
- **施工**：四色令牌（藏青/金/朱砂/米色）+ EP 主色与 danger 全套派生变量浅深成组覆盖 + 思源宋体衬线标题（CDN 回退宋体）+ 零渐变零玻璃圆角 0~3px；登录证书化、侧栏米色目录、头部藏青横带、金顶线统计卡、印章元素（朱砂双线章/金圈名次章）、大屏金线化；功能逻辑与 shots.py DOM 契约零改动；
- **验收**：26 张全页截图复拍成功 + run-all-tests 全绿（见 M9.1b 记录）+ 报告 v3 重生成；
- **坑**：GPA 邻位金圈章 24px 装不下"第 N 名"全文字（章内只放数字）；Dashboard 公文日期需全中文数字（十一月20日 → 十一月二十日）。

---

## 附录A 关键坑清单（开发期贴墙）

1. bat 纯 ASCII + CRLF；`java -jar` 必须带 `-Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8`。
2. MyBatis-Plus 必须 `mybatis-plus-spring-boot3-starter`；分页插件不注册则分页参数静默失效（返回全量）。
3. jjwt 0.12：`Jwts.builder().subject().claims().signWith(key).compact()`；解析 `Jwts.parser().verifyWith(key).build().parseSignedClaims(jwt)`；密钥 <32 字节启动即 `WeakKeyException`。
4. `UserContext` ThreadLocal 必须 `afterCompletion` remove——Tomcat 线程池复用会把上一个用户身份泄漏给下一个请求（安全事故级）。
5. `spring.sql.init.mode=always` + 幂等 SQL（CREATE IF NOT EXISTS / INSERT IGNORE）；**建库（CREATE DATABASE）放 run.bat 的 mysql 客户端执行**，datasource 连不上库时 Boot 起不来。
6. 事件监听器 `@Async` 方法必须 public 且经代理调用；同类内部调用不走代理（自调用坑）。
7. `@CacheEvict` key 与 `@Cacheable` key 必须同 key（userId），缓名字不同步失效等于没失效——授权闭环回归（M3 验收）专门盯这条。
8. Axios 401 刷新必须**单飞**（pending promise 队列）：并发 401 时只发一次 refresh，否则 refresh 轮换机制会把后面几发全部判为重放 423。
9. npm install 中文路径偶发失败：先试 npmmirror（`npm config set registry https://registry.npmmirror.com`）；仍失败把 `gradeboot-ui` 整目录复制到如 `E:\build_tmp\gradeboot-ui` 构建，dist 拷回。
10. history 路由生产 404：404 → forward /index.html 的 fallback 必须排除 `/api`、`/actuator`、`/v3`、`/swagger-ui` 前缀与带点资源文件；否则 API 未知路径会返回 HTML。
11. SSE：EventSource 不能带 header → `?access_token=` 短时校验；SseEmitter 超时(0L 不超时)+30s 心跳；发送前 `isComplete` 检查，IOException 即从注册表移除；**SSE 响应不得经过压缩/缓冲**（X-Frame 报错常见于拦截器乱 setHeader）。
12. POI：SXSSF 必须 `dispose()`；响应头 `Content-Disposition: attachment; filename*=UTF-8''<urlencoded>`（三浏览器实测口径）；DataFormatter 读数值单元格防 "85.0" 科学计数。
13. BigDecimal/ECharts：统计接口返回数值型（`write-bigdecimal-as-plain` + 手转 double），否则 ECharts 渲染 NaN。
14. 时区：JDBC url 必须 `serverTimezone=Asia/Shanghai`，否则 LocalDateTime 落库差 8 小时。
15. 前端刷新白屏：守卫里生成动态路由后必须 `next({...to, replace:true})` 重进一次，否则 matched 为空。
16. Token 存储：localStorage + Pinia persist；退出登录必须同时吊销 refresh + 清 store + EventSource.close()，否则"退出后通知还推"是演示事故。
17. dev/prod 切换：`application-dev.yml`（CORS 开、SQL 日志 debug）与 prod（CORS 关、文档关）分开；演示用生产形态 A（单 jar）。
18. 每完成一个 M 阶段 git commit；交付前 tag `exp4-final`。
19. UI 构建产物不进 git：`gradeboot/.gitignore` 必须忽略 `src/main/resources/static/`（build-ui.bat 拷贝目标），否则每次前端构建都污染工作区；build-ui.bat 在 xcopy 前先清空该目录，防旧 hash chunk 残留打进 jar。
20. bat 里 java 进程清理按**命令行匹配**（PowerShell Get-CimInstance Win32_Process 过滤 `gradeboot.jar`）比按端口 LISTENING 更可靠——进程未完成监听的窗口期按端口杀不到，会留孤儿 javaw 占住 8080。
21. JDBC url 的 `characterEncoding` 只能填 Java 字符集名（如 `UTF-8`），填 `utf8mb4` 会 `UnsupportedEncodingException` 起不来（Connector/J 会把 UTF-8 映射到服务端 utf8mb4，语义等价）。
22. Spring Boot 3.2+ 访问不存在的静态资源抛 `NoResourceFoundException`，全局兜底 @ExceptionHandler(Exception) 会把它吞成 500——必须为 404/405/400 框架异常单设 handler 返回正确状态码。
23. bat 内 mysql.exe 路径用 `MYSQL_HOME` 环境变量兜底默认值 `C:\Users\yanha\.tools\mysql-8.4.11-winx64`，并预校验存在性，避免硬编码换机即断。
24. bat 的 echo 文本里绝不能出现未转义的 `>`（如 `(expect >= 3)`）——会被解析为重定向：输出被吞还在目录里生成以 `3)` 命名的垃圾文件。改用 `(expect at least 3)` 等无歧义写法。
25. Jackson 全局 Long→String 会波及所有 Long 字段：分页计数/名次/人数等**数值语义字段**必须字段级 `@JsonSerialize` 豁免——**用自研 `common/NumberRawSerializer`（无参构造），不能用 jackson 自带 NumberSerializer**（其带参构造经 SpringHandlerInstantiator createBean 实例化会因缺 Class<Number> Bean 运行期 500，M3 实测）；新增 VO 计数字段逐字段检查，否则 el-pagination/ECharts 拿到字符串渲染 NaN。
26. 固定主键 + INSERT IGNORE 的种子**重跑永不自愈已写坏的行**：种子错误只能"修生成器 → 重生成 → DROP DATABASE 重建"；smoke 守卫断言要覆盖关键列的值域（如 term/capacity 对齐），不能只数行数。
27. 审计线程池禁止默认 AbortPolicy（publish 必须 try-catch 兜底）——审计洪峰（低权刷 403）会打穿业务。
28. refresh 旋转必须带"最近旋转缓存"幂等窗口（CAS 败者先查缓存再判重放），前端 doRefresh 必须重读 localStorage——否则多标签页良性并发触发全吊销。
29. JWT 鉴权角色必须从库聚合（JWT 只带 uid），AuthorizationFacade 缓存命中窗口内旧快照最长 TTL——禁用用户必须显式 evictUser。
30. URL 规则表与 @RequiresPermission 是"双登记"纪律：新端点必须两处同步；规则表特例（rank/gpa→my:score）排在泛规则之前；M8 计划加反射断言（全部 @RequiresPermission 码能在 RULES 找到对应 URL 规则）把纪律机制化。
31. 审计 IP 取 X-Forwarded-For 必须有 trust-xff 开关（默认 false，直连防客户端伪造审计溯源）；注释与实现能力必须一致，不得写"防伪造"却无条件采信首段。
