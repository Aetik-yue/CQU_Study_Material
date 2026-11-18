# gradeboot —— 学生成绩管理系统（后端）

基于 SpringBoot 3.5 的前后端分离学生成绩管理系统（实验四）。单 jar 同源服务
Vue3 SPA + REST API（生产形态 A），三级鉴权（JWT 认证 → URL 级权限 →
方法级权限注解）+ RBAC + 成绩策略计算 + 异步导入任务 + SSE 实时通知。

## 技术栈

| 层 | 技术 | 口径 |
| --- | --- | --- |
| 框架 | SpringBoot 3.5.7 / Java 17 | spring-boot-starter-web / validation / aop / cache / actuator |
| 持久层 | MyBatis-Plus 3.5.12 + MySQL 8 | 分页插件 + RANK() 窗口函数 + SELECT FOR UPDATE 行锁 |
| 安全 | jjwt 0.12.6（HS256 双 token）+ PBKDF2 密码哈希 | access 2h / refresh 7d，refresh 轮换 + 60s 幂等窗口 + 重放检测 |
| API 文档 | springdoc-openapi 2.8.9（Swagger UI） | Bearer JWT 安全方案 + 十组分组，见 config/OpenApiConfig |
| Excel | Apache POI 5.2.5 | SXSSF 导出 / XSSF 模板 / DataFormatter 读取 |
| 前端 | Vue3 + Element Plus + Pinia + ECharts（gradeboot-ui） | 构建产物拷入 src/main/resources/static 由本 jar 同源服务 |
| 测试 | JUnit5 + Mockito + MockMvc（真实 MySQL） | mvn test 55 例，见 test/regression-checklist.md |

## 一键跑通

```bat
rem 0) 前置：MySQL 8 运行中（端口 3306，root/root）
..\..\tools\mysql-start.bat

rem 1) 构建前端（仅全新源码需要；static 已有构建产物或 target\gradeboot.jar 已存在可跳过）
build-ui.bat

rem 2) 构建后端 jar（含 55 个单元/集成测试，全绿才出包）
build.bat

rem 3) 启动（自动建库 gradeboot_db + 幂等种子；Ctrl+C 停止）
run.bat

rem 4) 验证
curl http://localhost:8080/api/ping
```

- 演示入口：浏览器 <http://localhost:8080>（SPA 登录页）。
- 停止服务：`stop.bat`（按端口 8080 杀进程，不会误杀其他 javaw）。
- 开发模式（前后端分离联调）：`--spring.profiles.active=dev` 开 CORS +
  SQL debug，Vite dev server 代理或直连 8080。

## 演示账号

| 账号 | 密码 | 角色 | 数据范围 | 说明 |
| --- | --- | --- | --- | --- |
| admin | Admin@123 | ADMIN | 全部 | 超级管理员：RBAC 六页（用户/角色/权限/资源/审计/任务）+ 统计 + 预警 + 成绩 + 仪表盘 |
| t001 | Teacher@123 | TEACHER | 本人任教 | 教师张伟：任教班 1/3/5（数据结构/数据库原理/人工智能导论）；名册只读 + 成绩录入发布 + 分析 + 预警处理 + 任务 |
| s001 | Student@123 | STUDENT | 本人 | 学生王思远（学号 2024039501，绑定档案 id=1）：我的成绩 + GPA 排名 + 选课 + 通知 + 个人中心 |

角色差异由权限码驱动（sys_role_permission 种子：ADMIN 59 码全量 / TEACHER 29 码
名册只读 / STUDENT 13 码），菜单按 `/api/auth/me` 返回的 menus 树动态生成。

## 目录结构

```text
gradeboot/
├── pom.xml                        Maven 构建（finalName=gradeboot）
├── build.bat                      构建 jar（含 mvn test 全量单测）
├── build-ui.bat                   构建 Vue 前端并拷入 static
├── run.bat / stop.bat             启动（自动建库+种子）/ 停止
├── src/main/java/com/cqu/gradeboot/
│   ├── auth/                      认证：登录/刷新/登出/me/SSE 短 token
│   ├── biz/                       业务：学生/教师/课程/教学班/选课 + 成绩中心 + 预警
│   ├── common/                    统一响应/错误码/分页/序列化
│   ├── config/                    装配：拦截器链/OpenAPI/异步池/种子/异常处理
│   ├── dashboard/ profile/        仪表盘 / 个人中心
│   ├── event/                     事件链：审计/成绩发布/任务完成
│   ├── excel/                     Excel 导入/导出/模板
│   ├── notify/                    通知中心 + SSE 推送
│   ├── rbac/                      用户/角色/权限/资源/审计 + 任务查询
│   ├── security/                  JWT/密码/三级鉴权/登录防护/权限注解
│   ├── stats/                     统计分析（班级统计/雷达/大屏）
│   ├── strategy/                  成绩权重策略 + GPA 策略（模板方法 + 策略模式）
│   ├── support/ task/             菜单/授权外观 / 写侧任务状态机
│   └── resources/
│       ├── sql/schema.sql data.sql  建表 + 幂等种子（INSERT IGNORE）
│       ├── application*.yml         主配置 + dev profile
│       └── static/                 Vue 构建产物（gitignore，build-ui 生成）
├── src/test/java/                 9 个测试类（55 例，见 test/regression-checklist.md）
├── test/                          7 个冒烟脚本 + 回归清单 + 数据生成器
└── target/gradeboot.jar           构建产物
```

## 冒烟测试（test/ 下 7 个 .bat，退出码 0 = 通过）

每个脚本自带环境准备（起 MySQL、建库、杀旧 jar、起 jar 轮询 ping、等种子回填），
单独双击即可；末尾 cleanup 恢复种子口径。

| 脚本 | 一句话说明 |
| --- | --- |
| smoke-backend.bat | jar 生产形态：ping/SPA index/未知 API 路径返 404 JSON（非 HTML） |
| smoke-auth.bat | 认证全链：401→登录→me→越权 403→刷新轮换→幂等窗口→登出重放 423→5 次锁定→TTL=1 静默续期 |
| smoke-rbac.bat | RBAC CRUD + 改权即时生效（缓存失效闭环）+ 审计日志留痕 |
| smoke-biz.bat | 名册 CRUD + 选课/退课 + 教师数据权限（任教班隔离） |
| smoke-score.bat | 成绩全链：录入→生成→发布→排名（RANK 窗口）→幂等重发布→双 PUT 字段不覆盖（11b） |
| smoke-import.bat | Excel 导入：模板→上传→任务进度轮询→成功失败统计→数据落库→取消 |
| smoke-m7.bat | M7 全家桶：预警生成/处理/越权、SSE 401/200/数据面推送、仪表盘三角色裁剪、个人中心改密吊销 |

一键回归（七脚本 + 单测）：`test\run-all-tests.bat`（供交付前终检，耗时数分钟）。

## API 文档（Swagger / OpenAPI）

- 入口：<http://localhost:8080/swagger-ui.html>（OpenAPI JSON：`/v3/api-docs`，
  分组 `/v3/api-docs/{rbac,biz,score,stats,warn,notify,auth,dashboard,profile,task}`）。
- 安全口径：文档路径登记 `rbac:metrics` 权限码（仅 ADMIN）——文档是接口攻击面
  的完整地图，不因演示便利开口子。浏览器地址栏无法携带 Authorization 头，故：
  - **命令行验证（推荐）**：`curl -H "Authorization: Bearer <admin 的 accessToken>" http://localhost:8080/v3/api-docs`；
  - **浏览器交互**：安装请求头注入类扩展（注入 `Authorization: Bearer <token>`），
    页面加载后点右上角 **Authorize** 粘贴 accessToken，即可带 token 直调受保护接口。
- accessToken 获取：`curl -H "Content-Type: application/json" -d "{\"username\":\"admin\",\"password\":\"Admin@123\"}" http://localhost:8080/api/auth/login`。
- Actuator：`/actuator/health`（匿名看总状态，细节需 rbac:metrics）、
  `/actuator/info`、`/actuator/metrics`（同权限保护）。

## 常见问题

1. **中文乱码（日志/控制台）**：Java 进程必须带 UTF-8 参数——run.bat 已内置
   `-Dstdout.encoding=UTF-8 -Dfile.encoding=UTF-8`；手工启动时勿省略。
   cmd 窗口先 `chcp 65001` 再查看日志。
2. **端口 8080 被占用**：跑 `stop.bat`（按 LISTENING 端口杀进程）；若仍有残留
   javaw，按命令行匹配杀：`powershell "Get-CimInstance Win32_Process -Filter \"Name='javaw.exe'\" | ? CommandLine -like '*gradeboot.jar*' | Kill"`。
3. **库重建（种子写坏/想重置演示数据）**：停服务后
   `mysql -u root -proot -e "DROP DATABASE gradeboot_db"`，再 run.bat——
   启动时自动建库 + schema + 幂等种子（INSERT IGNORE 只补缺失行，不修已写坏的行，
   故坏行必须删库重建，见附录A 坑 26）。
4. **启动报 WeakKeyException**：jwt.secret 的 UTF-8 字节数不足 32——换更长密钥
   （或设 JWT_SECRET 环境变量覆盖，生产必须外置）。
5. **启动报连不上库**：MySQL 未启动（先跑 tools/mysql-start.bat）或
   root 密码不是 root（改 application.yml datasource）。
6. **分页参数不生效**：确认 MybatisPlusConfig 注册了分页插件（已注册；
   不注册会静默返回全量，附录A 坑 2）。
7. **npm install 中文路径失败**：`npm config set registry https://registry.npmmirror.com`
   后重试；仍失败把 gradeboot-ui 复制到纯英文路径构建，dist 拷回。
