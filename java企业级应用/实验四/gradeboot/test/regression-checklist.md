# 实验四 回归清单（M8 收口）

> 对应 implement.md「M8 收尾」全量回归表（R1-R12）。每项标注验证方式：
> **smoke 脚本**（test/ 下 .bat，退出码 0 = 通过）/ **JUnit 类**（mvn test）
> / **人工浏览器项**（用户 MP4 录制时验证，自动化无法覆盖的 UI/感官口径）。

## R1-R12 逐项

| # | 场景 | 预期 | 验证方式 | 状态口径 |
| --- | --- | --- | --- | --- |
| R1 | 三角色登录菜单差异 | 各自菜单/路由正确 | **人工浏览器项（用户 MP4 录制时验证）**：admin 全量菜单（RBAC 六页+统计+预警+任务+仪表盘）、t001 教师菜单（名册只读+成绩+分析+预警+任务+仪表盘，无 RBAC）、s001 学生菜单（我的成绩/GPA 排名/选课/通知/个人中心+仪表盘）。代码级佐证：`/api/auth/me` 返回 menus 树由权限聚合驱动（AuthFlowMockMvcTest.loginThenMe 断言 roles/permissions 快照），前端动态路由按码过滤 | 自动化覆盖接口契约，菜单渲染由 MP4 人工验证 |
| R2 | 无 token / 假 token / 过期 token | 401 → 前端静默续期或跳登录 | **JUnit** `AuthFlowMockMvcTest`（meWithoutToken401 / meWithFakeToken401 / refreshRotation）+ **smoke-auth check 1/9**（过期 401 + 静默续期全链）。前端静默续期（单飞队列，坑 8）为**人工浏览器项（MP4）**：token 临过期时操作不跳登录 | 服务端口径全自动化；续期体验人工 |
| R3 | 越权（学生改成绩/教师看别班） | 403 + 审计留痕 | **JUnit** `AuthFlowMockMvcTest`（studentForbiddenOnStudents 403）+ `NotificationAuthzTest`（markRead 非本人 403 / 教师处理非任教班预警 403）+ `ScorePublishMockMvcTest`（已发布禁改 400）+ **smoke-auth check 4 / smoke-score / smoke-m7 check 15/16**。审计留痕：URL 级 403 由 PermissionInterceptor 落 module=authz（smoke-rbac 审计页可见） | 全自动化 |
| R4 | 授权→缓存失效闭环 | 改权无需重登立即生效 | **smoke-rbac**（改角色权限后旧 token 立即生效/失效，userPerms Caffeine evict）+ `PermissionRulesConsistencyTest`（双登记守卫：注解码必须在 RULES 登记，防新端点漏登记 URL 规则静默降级"登录即可"——坑 30 机制化） | 全自动化 |
| R5 | 5 次失败锁定 | 423 + 提示剩余分钟 | **JUnit** `AuthFlowMockMvcTest.fiveFailuresLockAccount`（第 6 次直接 423，探针用户名隔离）+ **smoke-auth check 8**（s001 实锁，脚本末尾杀 jar 自动解锁） | 全自动化 |
| R6 | 成绩全流程 | 录入→生成→发布→学生可见+名次 | **JUnit** `ScorePublishMockMvcTest.publishFlowEndToEnd`（双 PUT 不覆盖→草稿 rank=null→发布 75.5→禁改 400→学生可见名次=1）+ `ScorePolicyTest`/`GpaPolicyTest`（权重/绩点/等级精确值）+ **smoke-score**（check 6-13 全链，含 RANK() 窗口与幂等重发布） | 全自动化 |
| R7 | Excel 导入 | 进度/成功失败统计/数据落库 | **smoke-import**（模板下载→上传→任务轮询进度→成功失败统计→数据落库核对→取消在途任务）。JUnit 侧 `TaskStateMachineTest` 覆盖任务状态机 CAS（start/succeed/cancel 撞车败者不发事件） | 端到端 smoke；状态机单测 |
| R8 | SSE 通知 | 发布后学生 3 秒内收到 | **smoke-m7 check 3b/9/10/11**（SSE 401/200/事件帧/数据面推送）。**人工浏览器项（MP4）**：学生端登录后发布成绩，3 秒内红点+toast（真实浏览器 EventSource 感官口径） | 服务端 smoke + 前端人工 |
| R9 | 预警生成与流转 | 发布触发/处理状态流转 | **JUnit** `WarningEvaluatorTest`（COURSE_FAIL 生成+通知 / 同级重复抑制通知 / GPA_LOW 2.0 线 / 达标与无数据不误警）+ **smoke-m7 check 12-17**（发布触发→教师处理 RESOLVED→越权 403→学生本人可见） | 全自动化 |
| R10 | 刷新页面（动态路由直达） | 不白屏不 404 | **人工浏览器项（用户 MP4 录制时验证）**：登录后 F5 刷新各动态路由页（守卫 next({...to, replace:true}) 重进，坑 15）；生产形态 A 下深链直达同样验证（SpaForwardController fallback 已排除 /api、/actuator、/v3、/swagger-ui 前缀，坑 10） | 人工（前端渲染口径） |
| R11 | 生产形态 A 启动 | jar 同源服务 SPA+API | **smoke-backend**（jar 启动→/api/ping→SPA index→未知 /api 路径 404 JSON 而非 HTML）+ **README 实跑抽查**（mysql-start→build→run→curl ping→stop 全链复现文档步骤） | 自动化 + 文档实跑 |
| R12 | 深浅主题切换 | 全站主题一致 | **人工浏览器项（用户 MP4 录制时验证）**： Element Plus 深浅主题切换后各页面（含大屏深色底）视觉一致 | 人工（视觉口径） |

## 已知取舍列表（accepted tradeoffs，评审登记）

| # | 取舍 | 理由与边界 | 出处 |
| --- | --- | --- | --- |
| T1 | PBKDF2 迭代 10000 次 | 与实验二口径统一的既定取舍；低于 OWASP 对 PBKDF2-HmacSHA256 的建议量级（60 万+），教学演示环境可接受，生产应提升 | implement.md M9.1 安全设计章节必注 |
| T2 | 预警 upsert 幂等键无 DB 唯一约束 | MySQL 不支持部分唯一索引（status != 'RESOLVED' 无法建唯一约束），幂等靠 select-then-insert；竞态窗口由发布路径 FOR UPDATE 行锁串行化兜底；教学单机口径接受，生产多实例需改唯一约束 + 冲突重试 | WarningEvaluator 类 Javadoc |
| T3 | 选课并发容量超卖窗口 | 余量校验与插入间无行锁，并发抢座可使 enrolledCount 略超 capacity；教学演示口径接受（数据可事后修正，无资金语义） | SelectService Javadoc（capacity 校验段） |
| T4 | SSE 多标签页旧连接 | 登出/改密经 removeByUser 主动驱逐全部连接（坑 16 闭环）；refresh 轮换 60s 幂等窗口防多标签良性并发被误判重放全吊销（坑 28）；窗口过期后旧 token 复用仍判真重放 423（安全不妥协） | AuthController.logout / RefreshTokenService |
| T5 | 审计盲区（三类失败不落 sys_audit_log） | (1) 禁用用户被 JwtAuth 401 拒绝；(2) 业务数据权限 403（Service 抛 FORBIDDEN）；(3) 404/405/框架 4xx 与唯一键冲突 409。URL 级与权限码级失败已由专职层留痕，双写制造噪音；教学口径接受，生产化应补 Service 级 FORBIDDEN 审计钩子 | GlobalExceptionHandler 类 Javadoc（评审整改 C5） |
| T6 | LoginGuard 锁定态 JVM 内存 | Caffeine 计数，重启自动清零；跨实例不共享（教学单机不需要；生产需集中式存储如 Redis） | LoginGuard 类 Javadoc |
| T7 | Swagger UI 浏览器直访需请求头注入 | 文档路径（/v3/api-docs*、/swagger-ui*）按评审整改 A4 登记 rbac:metrics（仅 ADMIN）——文档是攻击面完整地图，不因演示便利开口子；浏览器地址栏无法携带 Authorization 头，故：命令行用 `curl -H "Authorization: Bearer <admin token>"` 直接取 JSON（含分组与安全方案）；交互式 UI 需请求头注入类扩展（注入后 Authorize 粘贴 token 即可直调受保护接口） | OpenApiConfig / WebMvcConfig / RULES |
| T8 | 验证码开关可配置（冒烟/单测关闭） | gradeboot.login.captcha-enabled 默认 true（生产必须保持）；smoke 脚本与 @SpringBootTest 以 -D/properties 关闭仅为自动化便利；登录失败计数对验证码错误同样生效，防绕过穷举 | application.yml / AuthController.login |
| T9 | 审计 IP 直连取 TCP 对端（trust-xff=false） | 生产形态 A 单 jar 直连无可信代理，采信 X-Forwarded-For 会让客户端伪造审计溯源；部署于可信反代后才可置 true | application.yml 注释（评审整改第 2 轮 #1） |
| T10 | JWT 无状态 + 权限库聚合的窗口 | access token 2h 内角色变更不即时生效（claims 只带 uid，权限实时聚合受 userPerms 缓存 TTL 约束）；改权/改密/禁用均有显式 evict/吊销路径兜底（R4 闭环）；JWT 无法真正"即时作废"是无状态 token 的固有属性 | AuthorizationFacade / RefreshTokenService（坑 29） |
| T11 | 班级聚合统计不做数据权限收缩 | `StatsService.classStats/bigscreen` 仅以 stats:view 码门控（TEACHER/ADMIN 专属），不做教师任教班范围收缩：返回口径为班粒度聚合（均分/及格率/直方图/班间对比），无任何个人明细行，按 plan §5.1 口径与类 Javadoc 论证属教学聚合展示；若后续要下放到更细角色或暴露个人级数据，必须补 DataScopeResolver 收缩 | StatsService 类 Javadoc（数据权限段）/ plan §5.1 |
| T12 | 存在性枚举 oracle（404 与 403 区分"不存在"与"无权"） | update/handle/markRead/detail/get 等按 id 操作的链路先查存在性（NOT_FOUND 404）再做归属/权限判定（FORBIDDEN 403），攻击者可经状态码差异枚举资源 id 是否存在（如 WarningService 先抛"预警不存在"再抛"只能处理本人任教班的预警"；NotificationService/ScoreService 同型）。教学演示口径可接受（无敏感枚举面放大后果）；生产应统一对外返回 403（不存在也报无权），仅审计日志内区分真实原因 | WarningService / NotificationService / ScoreService / ErrorCode |

## 门禁入口

- 单测门禁：`mvn test`（55 例：9 个测试类；实测约 47 秒，已纳入 build.bat 每次构建）
- 冒烟门禁：`test\run-all-tests.bat`（七脚本顺序 + mvn test 一键回归，供 M9 交付前终检）
- 冒烟脚本清单：smoke-backend（jar/SPA/404 口径）、smoke-auth（认证全链+静默续期）、smoke-rbac（RBAC CRUD+授权缓存闭环+审计）、smoke-biz（名册 CRUD+选课+数据权限）、smoke-score（成绩全链+排名+幂等+11b 字段不覆盖）、smoke-import（Excel 导入任务全链）、smoke-m7（预警/SSE/仪表盘/个人中心）
