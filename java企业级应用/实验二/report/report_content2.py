# -*- coding: utf-8 -*-
"""《Java企业级应用》实验二实验报告正文内容。

轻量标记：
  # text          一级标题
  ## text         二级标题
  - text          项目符号
  [[TABLE ... ]]  表格（首行可 T:表 n 标题，次行 w:列宽|...，再首行表头）
  [[FIG 文件|图题|宽度cm]]
  [[CODE:键]]     从源码提取代码块
  [[CODE ... ]]   直接代码块
"""

CONTENT = r'''
# 1 软件功能

本系统是《Java企业级应用》实验二题目“基于命令行的权限管理系统”的完整实现。系统以 RBAC（Role-Based Access Control，基于角色的访问控制）为核心，实现“用户—角色—权限—资源”的映射、校验与审计；使用 JDBC 完成数据持久化，使用 SLF4J + Logback 记录运行日志；在命令行中提供分区清晰、可连续操作的对象工作台。除课程要求的管理功能外，系统还实现了角色继承、权限缓存、注解式方法鉴权、AOP 式审计、数据权限、虚拟业务系统与线程异步长任务等扩展功能。

系统共有 9 个功能域：用户管理、角色管理、权限管理、资源管理、业务中心（虚拟业务系统）、权限校验演示、审计日志、账户与认证。管理功能与业务/审计/账户功能的组织关系分别如图 1、图 2 所示。

[[FIG 01a-func-org-core.png|图 1　管理功能组织图|14.0]]

[[FIG 01b-func-org-business.png|图 2　业务、审计与账户功能组织图|14.0]]

各功能域的主要功能及对应权限如下表所示。

[[TABLE
T:表 1　功能模块与权限映射（节选）
w:3.0|8.0|5.0
功能域|主要功能|权限示例
认证|登录（失败计数、连续 5 次锁定 10 分钟）、注销、修改本人密码|login / profile:password
用户管理|分页/关键字/状态查询、表单式新增与修改、删除保护、分配角色、启停用、重置密码|user:list / user:create / user:delete
角色管理|角色 CRUD、分配权限、权限树、角色继承、设置数据范围|role:list / role:assign-permission
权限管理|权限树、按类型查询、新增/修改/删除、子权限与被引用保护|permission:list / permission:delete
资源管理|资源 CRUD、资源访问校验（RESOURCE 权限）|resource:list / resource:check
权限校验|动态菜单、方法级注解鉴权、AND/OR 组合校验、资源校验、越权拦截演示|user:create / finance:report
审计日志|登录/操作/失败日志、多条件分页、按上次条件导出 CSV|audit:list / audit:login
业务中心|提交报表任务、任务列表/进度、查看结果、取消任务；JDBC/文件双存储|business:task:submit / business:task:list
账户|我的身份与权限、切换账号、退出登录|profile:password
]]

## （1）认证与动态菜单

登录页支持“上次成功登录用户名回填”：程序从审计表查询最近一次成功登录的账号，用户直接回车即可使用。登录成功后，系统装载用户角色、有效权限、数据范围与可访问菜单树；主菜单根据当前用户的 MENU 权限动态构建，无权限的入口不显示，因此不同账号看到的主菜单不同（例如 user1 只能看到账户菜单，manager1 能看到用户管理、权限校验与业务中心）。

程序启动后首先展示系统登录主页：顶部为渐变 RBAC 字符 LOGO 与系统名称面板，下方左侧提示默认账号 admin/admin123 与“输入 q 可退出程序”，右侧标注 MySQL 8 · HikariCP · PBKDF2 运行环境；输入用户名与密码（密码逐键以 * 回显）并通过校验后，主页显示“登录成功 · 欢迎回来”横幅，以及“验证身份凭证、加载角色与权限（38 项）、初始化动态菜单、建立审计会话”四步加载清单与进度条，完成后进入主菜单。登录主页实拍如图 3 所示。

[[FIG live_00_home.png|图 3　系统登录主页（真实运行截图）|13.0]]

主菜单同时是系统的“仪表盘”：第一行显示用户/角色/权限/资源计数与 HikariCP 连接池状态；第二行显示今日审计总数、成功/失败数与 10 格成功率条；第三行显示后台任务“运行中/今日完成”；页脚显示最近 3 条审计。所有统计按当前用户可见权限裁剪，并直接走 DAO 查询，避免渲染本身产生审计噪音。主菜单如图 4 所示。

[[FIG live_01_main.png|图 4　主菜单仪表盘（真实运行截图）|13.0]]

## （2）用户、角色、权限与资源管理

用户管理支持分页、关键字与状态查询；新增/修改使用“引导表格 + 逐项填写 + 摘要确认”的表单，修改时预填当前值，提交前可输入序号回改单项；删除前校验“不能删除当前登录用户”“内置超级管理员禁止删除”等规则。用户还可以分配角色、启用/禁用、重置密码（重置同时解锁）。用户列表与新增用户表单摘要分别如图 5、图 6 所示。

[[FIG live_03_user_list.png|图 5　用户列表（真实运行截图）|13.0]]

[[FIG live_05_user_summary.png|图 6　新增用户表单摘要（真实运行截图）|13.0]]

角色管理支持 CRUD、权限树分配、权限表达式（如 user:*、7-13、+5/-10）、角色继承与数据范围设置。角色继承通过 parent_id 构成继承链，用户权限 = 直接角色 ∪ 全部祖先角色的启用权限。数据范围 data_scope 取角色继承链上最宽的范围（ALL > SELF > NONE），用于控制业务数据的可见行。角色列表与角色工作台分别如图 7、图 8 所示。

[[FIG live_07_role_list.png|图 7　角色列表（真实运行截图）|13.0]]

[[FIG live_08_role_workbench.png|图 8　角色工作台（真实运行截图）|13.0]]

权限管理维护 MENU / OPERATION / RESOURCE 三类权限，支持权限树与按类型查询；删除前校验子权限与被角色引用。资源管理维护 MENU / FILE / API / DATA 四类资源；资源访问校验的本质是检查用户是否拥有“关联该资源的 RESOURCE 权限”。权限树与资源列表分别如图 9、图 10 所示。

[[FIG live_10_permission_tree.png|图 9　权限树（真实运行截图）|13.0]]

[[FIG live_12_resource_list.png|图 10　资源列表（真实运行截图）|13.0]]

## （3）业务中心：虚拟业务系统与异步长任务

业务中心是本实验新增的虚拟业务系统：以“财务报表生成”为业务场景，用户提交报表任务后立即返回菜单，任务由固定大小线程池（线程名 biz-worker-N）异步执行；任务分五个阶段推进，进度写入任务记录，前台可通过任务列表刷新查看；执行完成后生成 CSV 结果文件，任务记录保存结果路径与摘要，用户可在界面查看摘要与前 12 行预览。任务支持取消（协作式中断），程序退出时线程池安全关闭，异常退出遗留的 PENDING/RUNNING 任务在下次启动时标记为 CANCELLED。

任务存储支持 JDBC 与文件两种模式：默认写入 sys_biz_task 表；设置 storage.task=file 后写入 data/tasks/tasks.tsv，重启后仍可读取，从而实现“文件持久化与 JDBC 持久化之间切换”。业务任务同样受 RBAC 控制：menu:business 控制入口，business:task:* 控制操作，角色 data_scope 控制可见任务范围（管理员/审计员看全部，用户管理员看本人，普通用户无数据）。任务执行中、成功、结果预览和文件模式分别如图 11～图 14 所示。

[[FIG live_21_task_running.png|图 11　业务任务执行中（真实运行截图）|13.0]]

[[FIG live_22_task_success.png|图 12　业务任务成功（真实运行截图）|13.0]]

[[FIG live_23_task_result.png|图 13　结果 CSV 摘要与预览（真实运行截图）|13.0]]

[[FIG live_24_task_file.png|图 14　文件存储模式（真实运行截图）|13.0]]

## （4）权限校验演示与审计

权限校验演示屏提供：我的身份/权限/菜单、单个权限码校验、批量 AND/OR 校验、资源访问校验、模拟越权调用。模拟越权调用只对“当前用户没有的权限”发起真实服务调用，由动态代理在方法执行前拦截并记录 FAILURE 审计，用于直观演示“方法级鉴权 + AOP 审计”的效果。manager1 的越权拦截实拍如图 15 所示。

[[FIG live_14_authz_denied.png|图 15　越权调用被动态代理拦截（真实运行截图）|13.0]]

审计日志屏支持多条件分页查询（模块、用户名、结果、时间范围）、登录日志/操作日志/失败日志快捷视图、重复上次查询、按上次条件导出 CSV。审计记录包含操作人、模块、操作、对象、结果、耗时、失败原因与时间；详情中的密码等敏感参数自动脱敏为 ***。审计查询与 CSV 导出分别如图 16、图 17 所示。

[[FIG live_16_audit_list.png|图 16　审计日志查询结果（真实运行截图）|13.0]]

[[FIG live_17_audit_export.png|图 17　审计 CSV 导出（真实运行截图）|13.0]]

## （5）账户与交互细节

账户菜单提供“修改本人密码”“我的身份与权限”“切换账号”“退出登录并关闭程序”。切换账号会注销当前会话并回到登录页，不关闭程序、不断开数据库。全局输入 ? 可在任意菜单查看“按键 → 功能”帮助；操作类输入统一支持 b 取消、q 退出、回车使用默认值；表单校验失败时只重新询问出错字段，其余内容保留。

# 2 创新点或特色

## （1）动态菜单 + 方法级注解鉴权的双重鉴权

菜单级鉴权根据 MENU 权限动态渲染入口；操作级鉴权在 Service 实现方法上标注 @RequiresPermission，由 JDK 动态代理在方法执行前强制校验。两层鉴权互补：菜单不显示只是“看不见”，代理拦截保证“绕不过去”。越权调用会产生 AuthException，并由代理自动记录 FAILURE 审计。

## （2）AOP 式审计与事件总线解耦

Service 方法通过 @AuditLog(module, operation) 声明审计语义；代理在方法返回/异常后采集操作人、对象、结果、耗时，构造 AuditEvent 投递到 EventBus，AuditEventListener 负责落库。业务代码不出现审计 DAO 调用，审计失败也不会反向影响业务主流程。

## （3）角色继承、权限树与数据权限

角色 parent_id 构成继承链，权限聚合沿链向上汇总；权限树支持多级菜单/权限；角色 data_scope 提供行级数据范围。三者结合，使系统既能表达“能不能做”（功能权限），也能表达“能看哪些行”（数据权限）。

## （4）虚拟业务系统 + 线程异步长任务

业务中心把“权限模型”落到一个具体业务场景：提交报表任务、后台线程执行、前台继续操作、结果可查询。Worker 只更新数据库/文件/日志，不直接打印控制台，避免与前台输入交错；前台通过任务列表轮询进度。这是本实验对“线程的使用”和“虚拟业务系统配合”的正面回应。

## （5）JDBC / 文件双存储切换

TaskStore 抽象出任务存储接口，JdbcTaskStore 写 sys_biz_task 表，FileTaskStore 写本地 TSV；通过 storage.task 配置或 -Dstorage.task=file 切换，不改变业务代码。该设计同时演示了策略模式与“文件持久化”的要求。

## （6）表单三段式与密码逐键星号

新增/修改统一为“引导表格 + 逐项填写 + 摘要确认”：填写前先看到字段规则/示例/必填性，填写时按 [i/n] 推进，提交前用表格复核，可输入序号回改单项。密码输入通过 JNA 调 Windows 控制台 API 切换原始模式，关闭行缓冲与终端回显，由程序逐字节读取并绘制 *；保留 ENABLE_PROCESSED_INPUT 使 Ctrl+C 仍可中断；非 Windows/JNA 不可用时自动回退。

## （7）真彩 TUI 与自适应布局

系统使用自封装 ANSI 工具实现圆角面板、双列菜单、带框表格、语义色徽标、渐变 LOGO、登录转场与退出扫光；通过 mode con 探测终端列数，面板宽度在 76~96 列之间自适应并水平居中。中文按显示宽度 2 列计算，表格列宽自动压缩，保证表头与数据对齐。

## （8）自动化回归与语义断言

test/ 下提供 38 个 stdin 驱动的端到端脚本，覆盖登录/锁定/改密、用户/角色/权限/资源 CRUD、权限缓存、角色继承、越权拦截、审计查询/导出、表单回填、切换账号、业务任务/数据权限/文件模式。test/_runall.bat 一键启动 MySQL、重置数据库、按序执行全部脚本；_semantic_check.py 检查关键成功/失败行；_ui_align_check.py 按显示宽度检查 388 个绘制块的行宽一致性。

# 3 设计思想（思路）

## （1）分层架构与职责单一

系统自顶向下分为 cli（表示层）、proxy（鉴权/审计切面）、service（业务/事务）、dao（单表 CRUD）、jdbc（连接/参数绑定/事务）五层，MySQL 位于最底层。CLI 只依赖 Service 接口；Service 只依赖 DAO 接口；DAO 只依赖 JdbcTemplate。层的边界清晰，替换表示层或持久化实现时不影响上层业务。

## （2）面向接口 + 组合根

所有 Service、DAO 均先定义接口，再由实现类实现；ServiceLocator 作为组合根集中创建数据源、DAO、安全组件、事件总线与“经代理增强的”Service，CLI 通过 ServiceLocator 获取接口。这样既避免在界面层散落 new，也便于替换实现与测试。

## （3）横切关注点与业务代码分离

鉴权与审计属于横切关注点。系统用 JDK 动态代理在方法调用前后织入：读取实现方法上的 @RequiresPermission / @AuditLog，完成权限校验、计时、结果采集与事件发布。业务实现只关心业务规则与事务，不重复写鉴权/审计代码。

## （4）RBAC 权限聚合与缓存失效

权限聚合算法：用户直接角色 → 沿 parent_id 递归继承祖先角色 → 汇总各角色启用权限的编码集合 → 写入 ConcurrentHashMap 缓存。角色/权限关系变更后调用 evictAll() 清空缓存，保证下一次访问重新聚合；删除角色/分配权限等操作都在事务内完成“先删后增”，避免中间态。

## （5）数据权限：从功能权限到行级范围

DataScope 枚举定义 NONE/SELF/ALL 三个等级，角色表保存 data_scope；登录时沿角色继承链取最宽范围装入 LoginUser。业务任务列表在 Service 层按当前用户数据范围过滤：ALL 查全部，SELF 加 requester_id 条件，NONE 返回空。数据权限与功能权限分离，职责清晰。

## （6）异步任务：提交—执行—查询—结果

提交任务只做“校验 + 入库 + 入队”，立即返回；Worker 在后台线程执行阶段推进、写结果文件、更新任务状态；前台通过任务列表查询进度，成功后读取结果文件。Worker 与 UI 不共享可变对象：JDBC 模式每次从数据库读，文件模式每次返回副本；Worker 不调用 ConsolePrinter，避免线程安全问题。

## （7）异常与日志：对用户友好、对开发可追溯

业务可预期异常使用 BusinessException（带错误码与字段名），认证/鉴权使用 AuthException，数据访问使用 DaoException；CLI 统一捕获并显示一句话提示，不向用户打印原始堆栈；完整堆栈只写 logs/rbac.log。审计详情对 password/pwd/salt 等参数自动脱敏，日志中不打印初始密码。

# 4 设计模式的使用

系统在代码注释中标注了模式名，主要落地点如下表。

[[TABLE
T:表 2　设计模式落地点
w:3.0|7.0|6.0
模式|落地点|作用
单例 Singleton|ConfigManager、DataSourceManager、EventBus、Pbkdf2PasswordEncoder、ServiceLocator|全局唯一基础设施/组合根
模板方法 Template Method|AbstractJdbcDao|固定 insert/update/delete/find 骨架，子类提供表名/SQL/映射
工厂 Factory|ServiceLocator、ServiceProxyFactory|集中创建对象/代理，屏蔽 new 细节
代理 Proxy|ServiceProxyFactory + AuditAndAuthInvocationHandler|方法级鉴权与审计织入
策略 Strategy|PasswordEncoder、PermissionChecker、TaskStore（JDBC/File）|算法/存储实现可替换
命令 Command|MenuItem + MenuEngine|每个菜单项封装 key/title/动作
观察者 Observer|EventBus + AuditEventListener + AuditEvent|审计发布与落库解耦
外观 Facade|AuthorizationFacade|统一封装权限聚合/判定/菜单树/数据范围
建造者 Builder|User.Builder、AuditLog.Builder|链式构建复杂对象（静态内部类）
]]

此外，代码大量使用 Lambda/方法引用（RowMapper、TransactionCallback、MenuItem 动作、分页 Loader）、泛型（BaseDao<T,ID>、Result<T>、PageResult<T>）、内部类（Builder、FormField、TaskRuntime）和集合框架（LinkedHashMap、HashSet、TreeSet、ConcurrentHashMap、CopyOnWriteArrayList）。

# 5 程序的结构或者架构

系统采用“CLI → Proxy → Service → DAO → JDBC → MySQL”的分层结构，安全/事件/任务/支持组件位于旁路。架构如图 18 所示。

[[FIG 02-architecture.png|图 18　系统分层架构|14.0]]

各层职责如下表。

[[TABLE
T:表 3　分层职责
w:3.0|7.0|6.0
层次|职责|代表类
CLI|菜单渲染、输入、表单、结果展示|MenuEngine、ConsolePrinter、各 Screen
Proxy|方法级鉴权、审计采集、事件发布|ServiceProxyFactory、AuditAndAuthInvocationHandler
Service|业务规则、校验、事务、缓存失效|UserServiceImpl、RoleServiceImpl、BizTaskServiceImpl
DAO|单表 CRUD、关系表维护、条件查询|UserDaoImpl、RoleDaoImpl、BizTaskDaoImpl
JDBC|连接池、PreparedStatement、参数绑定、事务|JdbcTemplate、TransactionTemplate
支撑|权限聚合/缓存、事件总线、异步任务、任务存储|AuthorizationFacade、EventBus、AsyncTaskEngine、TaskStore
]]

一次受保护操作的调用链为：菜单屏调用 Service 代理 → 代理读取 @RequiresPermission 并校验 → 通过后执行 Service 实现（校验 + 事务 + 业务规则）→ DAO/JdbcTemplate 访问 MySQL → 代理按 @AuditLog 发布审计事件 → 监听器落库 → CLI 显示结果。相关时序如图 20 所示。

# 6 程序主要执行流程图

程序启动后先初始化 ServiceLocator，执行 schema.sql 建表与 DataInitializer 初始化（资源、权限、角色、用户），再调用 TaskStore.markInterrupted() 恢复上次异常退出遗留的任务，随后进入登录页。登录成功后装载角色、权限、数据范围与菜单树，进入主菜单；用户选择模块后进入子菜单/工作台，执行受保护操作；切换账号回到登录页，退出则关闭线程池与连接池。主流程如图 19 所示。

[[FIG 06-flow-main.png|图 19　程序主要执行流程图|13.5]]

受保护操作的鉴权与审计时序如图 20 所示；异步报表任务的提交、后台执行与前台查询时序如图 21 所示。

[[FIG 07-sequence-protected.png|图 20　受保护操作时序图|14.0]]

[[FIG 08-sequence-async.png|图 21　异步报表任务时序图|14.0]]

# 7 类的说明和类之间的关系图

## （1）领域模型

领域实体包括 User、Role、Permission、Resource、AuditLog、BizTask，均继承抽象基类 BaseEntity（id/createTime/updateTime）。User 与 Role 通过 sys_user_role 多对多；Role 与 Permission 通过 sys_role_permission 多对多；Role.parent_id 构成继承链；Permission.parent_id 构成权限树；Permission.resource_id 关联 Resource；BizTask.requester_id 关联提交人。领域类图如图 22 所示，数据库 ER 图如图 24 所示。

[[FIG 03-class-model.png|图 22　领域实体类图|14.0]]

## （2）核心协作类

核心协作类包括 ServiceProxyFactory、AuditAndAuthInvocationHandler、AuthorizationFacade、PermissionCache、PermissionChecker、EventBus、AuditEventListener、AsyncTaskEngine、TaskStore/JdbcTaskStore/FileTaskStore、BizTaskServiceImpl 等。代理层负责鉴权与审计；外观层负责权限聚合/菜单树/数据范围；事件总线负责审计解耦；任务引擎负责异步执行；TaskStore 负责 JDBC/文件双存储。核心协作类图如图 23 所示。

[[FIG 04-class-core.png|图 23　核心协作类图|14.0]]

## （3）数据库 ER 图

数据库共 8 张表：sys_user、sys_role、sys_permission、sys_resource、sys_user_role、sys_role_permission、sys_audit_log、sys_biz_task。其中 sys_role 增加 data_scope 列；sys_biz_task 保存异步任务的任务号、状态、进度、结果路径、摘要与耗时。ER 图如图 24 所示。

[[FIG 05-er.png|图 24　数据库 ER 图|14.0]]

主要类的职责说明如下表。

[[TABLE
T:表 4　主要类职责
w:4.0|7.0|5.0
类/接口|职责|关键方法
BaseEntity|实体公共字段|id/createTime/updateTime
AbstractJdbcDao|DAO 模板方法|insert/update/deleteById/findById
AuthorizationFacade|权限聚合/判定/菜单树/数据范围|loadPermissions/loadDataScope/buildMenus
PermissionCache|权限缓存|get/put/evictAll
ServiceProxyFactory|创建 Service 动态代理|createProxy
AuditAndAuthInvocationHandler|鉴权 + 审计切面|invoke
EventBus|观察者事件总线|register/publish
AuditEventListener|审计落库监听器|onEvent
AsyncTaskEngine|异步任务线程池|submit/cancel/shutdown
TaskStore|任务存储抽象|save/update/list/countActive
JdbcTaskStore / FileTaskStore|JDBC/文件任务存储|save/update/list
BizTaskServiceImpl|业务任务服务 + 数据权限|submit/list/cancel/readResult
FormField / runForm|表单引擎|askField/printFormSummary
]]

# 8 核心源代码及说明

## （1）方法级鉴权与审计代理

代理的 invoke 方法先读取实现方法上的 @RequiresPermission，调用 PermissionChecker 校验；无权限时发布 FAILURE 审计并抛 AuthException；有权限时执行目标方法，并按 @AuditLog 采集操作人、对象、结果、耗时，发布 AuditEvent。核心代码如下。

[[CODE:proxy]]

## （2）RBAC 权限聚合

权限聚合先查用户直接角色，再沿 parent_id 取祖先角色，汇总启用权限编码并写入缓存。核心代码如下。

[[CODE:facade]]

## （3）异步任务执行

AsyncTaskEngine 用固定大小线程池执行任务；Worker 分阶段更新进度，生成 CSV 结果，成功后写回状态与摘要；取消通过 Future.cancel + 协作式中断标记实现；Worker 不打印控制台。核心代码如下。

[[CODE:async]]

## （4）数据权限校验

BizTaskServiceImpl.checkCanView 按当前用户 data_scope 判断：ALL 放行；SELF 要求 requester_id 等于当前用户；NONE 拒绝。核心代码如下。

[[CODE:datascope]]

## （5）业务任务表

sys_biz_task 表结构如下。

[[CODE:sql]]

# 9 人工智能应用情况

本项目的开发过程使用了 AI 辅助编程工具（ZCode，DeepSeek 模型）。AI 主要参与需求分析与拆解、分层骨架与部分业务代码的初稿生成、编译错误与回归失败原因的定位、测试脚本与文档草稿的整理。具体包括：把实验报告模板中的“虚拟业务系统 + 线程异步长任务”“文件持久化切换”“数据权限”等要求拆解为实体、表、服务、界面与测试项；生成 DAO/Service/代理/事件总线、TUI 组件、表单引擎、异步任务引擎的初稿；根据编译错误和运行日志提出修复方案。

AI 生成的内容并非直接采用：所有代码都经过人工阅读、编译、运行与回归；关键设计（如 Worker 不打印控制台、取消的竞态兜底、文件存储的字段转义、表单默认值回填）是在调试中逐步修正的。最终 38/38 端到端脚本通过、语义断言 38/38、UI 对齐 388 个绘制块无 FAIL，说明 AI 辅助与人工验证形成了闭环。本报告不附 AI 对话截图，以上为实际使用情况的文字说明。

# 10 基于 RBAC 模型的研究现状

RBAC 由 Sandhu 等人在 1996 年系统化提出，用“用户—角色—权限”三层映射替代“用户—权限”的直接绑定：权限授予角色，角色授予用户，从而把访问控制与组织职责对应起来，并支持角色层次、约束与职责分离（Separation of Duty）[1]。Ferraiolo 等人随后提出 NIST RBAC 参考模型与功能规范，形成 ANSI/INCITS 359-2004（后续修订为 INCITS 359-2012）标准，定义了核心 RBAC、层次 RBAC 与约束 RBAC 等组件[2][3]。这一阶段的重点是“模型标准化”和“管理可扩展”，ARBAC 系列工作进一步研究了角色/权限的管理委托问题。

进入 2010 年代，ABAC（Attribute-Based Access Control）得到广泛关注。NIST SP 800-162 把 ABAC 定义为基于主体、客体、操作与环境属性的授权方法，通过策略/规则/关系判断是否允许访问[4]。ABAC 表达能力强、适合动态与细粒度场景，但策略设计与治理成本更高；工业界通常将 RBAC 与 ABAC 结合：用角色表达稳定职责，用属性/策略处理动态条件。国内多租户 SaaS、政务与企业系统中，RBAC 仍是主流，数据权限（行级/字段级）通常作为 RBAC 的补充。

2019 年 Google 的 Zanzibar 系统把“关系型授权”（ReBAC）推向大规模工程实践：以关系元组表达“谁与什么有关系”，提供全局一致的授权查询，支撑数万亿 ACL 与百万级 QPS[5]。这类模型适合文档共享、社交关系、多租户资源等场景，与 RBAC 的角色抽象形成互补。同期 NIST 的 NGAC 等工作则从图模型角度研究策略统一表达。近年“策略即代码”（OPA、Casbin 等）把授权策略从应用代码中剥离，配合零信任与最小权限原则，成为云原生应用的常见实践。

在 AI 时代，授权问题出现了新的边界：LLM/Agent 可以调用工具、执行操作，若授予过大权限或过度自主，可能造成“过度代理”（Excessive Agency）风险。OWASP 2025 年 LLM 应用风险清单将“过度代理”列为 LLM06，建议对每个工具/扩展实施最小权限、在下游系统执行完整中介（complete mediation）、高风险操作要求人工确认[6]。这与本系统的设计思想一致：权限判断不依赖界面隐藏，而是在 Service 代理层强制校验；审计记录操作人与结果；异步任务只授予必要的业务权限。

与本项目对照，可以看到一条清晰的演进链：RBAC 的角色/权限映射是本系统的骨架；角色继承、权限树、数据范围是对“层次 RBAC + 数据权限”的工程化补充；注解 + 动态代理 + 事件总线是“策略执行点/审计”的实现；业务中心的异步任务则把权限模型落到具体业务动作上。后续可扩展的方向包括：引入 ABAC 处理时间/部门/资源属性等动态条件；引入 ReBAC 表达更复杂的关系；把权限缓存升级为带版本号的分布式缓存；为异步任务增加更细粒度的资源配额与审批流。

参考文献：

[1] Sandhu R S, Coyne E J, Feinstein H L, Youman C E. Role-based access control models[J]. Computer, 1996, 29(2): 38-47.

[2] Ferraiolo D F, Sandhu R, Gavrila S, Kuhn D R, Chandramouli R. Proposed NIST standard for role-based access control[J]. ACM Transactions on Information and System Security, 2001, 4(3): 224-274.

[3] INCITS. INCITS 359-2012: Information Technology — Role Based Access Control[S]. 2012.

[4] Hu V C, Ferraiolo D, Kuhn R, et al. Guide to Attribute Based Access Control (ABAC) Definition and Considerations[R]. NIST SP 800-162, 2014 (updated 2019).

[5] Pang R, Caceres R, Burrows M, et al. Zanzibar: Google's Consistent, Global Authorization System[C]. USENIX Annual Technical Conference (ATC), 2019.

[6] OWASP. OWASP Top 10 for LLM Applications 2025 — LLM06: Excessive Agency[EB/OL]. 2025.

# 11 其他

## （1）日志、安全与事务

日志使用 SLF4J + Logback，控制台只输出 ERROR，完整 INFO/WARN/ERROR 与异常堆栈写入 logs/rbac.log（按天 + 10MB 滚动，保留 30 天）。密码使用 PBKDF2WithHmacSHA256 加盐哈希，登录使用恒定时间比较；连续失败 5 次锁定 10 分钟；业务 SQL 全部使用 PreparedStatement；审计详情对 password/pwd/salt 等参数脱敏；初始化日志只记录账号名，不记录初始密码。事务使用自封装 TransactionTemplate，通过 ThreadLocal 绑定连接，成功 commit、异常 rollback、finally 归还连接；分配角色/权限等“先删后增”操作在事务内完成。业务任务真实运行日志中的线程记录如下（节选）。

[[CODE:log]]

## （2）测试体系

test/ 下提供 38 个 stdin 驱动的端到端脚本，覆盖认证、锁定、改密、用户/角色/权限/资源 CRUD、权限缓存、角色继承、越权拦截、审计查询/导出、表单回填、切换账号、业务任务/数据权限/文件模式。_runall.bat 一键启动 MySQL、重置数据库、按序执行全部脚本；_semantic_check.py 检查 38 个脚本的关键成功/失败行；_ui_align_check.py 按显示宽度检查 388 个绘制块的行宽一致性。

## （3）运行与配置

环境要求：JDK 17+、Maven 3.8+、MySQL 8.x。默认数据库 rbac_db，账号 root/root；首次启动自动建库建表并初始化 admin/admin123 与 4 个演示账号。业务任务配置：storage.task=jdbc|file、task.pool.size、task.stage.delay.ms、task.report.dir。系统属性 -Dkey=value 优先于 db.properties。
'''

CONTENT_SI = r'''
# 1 实验结果

## （1）回归测试结果

在 MySQL 8.4、JDK 21（target 17）环境下执行 test/_runall.bat，38 个端到端脚本全部通过；_semantic_check.py 对 38 个脚本的关键成功/失败行进行断言，结果为 ALL PASS；_ui_align_check.py 检查 388 个面板/表格绘制块，行宽全部一致。数据库终态为：5 个用户、5 个角色、38 条权限、2 个资源；业务任务表有 4 条任务（2 条取消、2 条成功），文件模式另有 1 条成功任务。

[[TABLE
T:表 5　回归测试结果汇总
w:5.0|3.0|6.0
测试类别|结果|说明
端到端脚本|38/38 PASS|登录/锁定/改密、CRUD、鉴权、审计、表单、任务
语义断言|38/38 PASS|关键成功/失败行均出现，无未预期异常
UI 对齐|388 个绘制块 PASS|面板/表格按显示宽度等宽
数据库终态|5 用户/5 角色/38 权限/2 资源|重置库后全量回归
业务任务|4 条（2 取消/2 成功）|JDBC 模式；文件模式另 1 条成功
审计导出|按实际命中条数|UTF-8 BOM + CRLF，Excel 可直接打开
]]

图 25 按引入批次给出脚本构成：19 个基线功能脚本覆盖课程要求的全部核心功能；6 个操作效率批次脚本与 6 个审计/批量/导出增强脚本保障交互改版不破坏既有行为；7 个业务中心脚本覆盖异步任务、数据权限与 JDBC/文件双存储。图 26 为回归汇总实拍：test/_reg_summary.py 逐个读取 38 个脚本的运行输出，检查禁用异常关键字，并联动 _semantic_check.py 与 _ui_align_check.py 的断言结论，一屏给出“逐脚本 √/× + 三项总检”的结果。

[[FIG chart_reg_scripts.png|图 25　端到端回归脚本构成（按引入批次统计）|11.0]]

[[FIG live_28_regression.png|图 26　38 个端到端脚本回归汇总（真实运行输出）|13.0]]

## （2）主要界面与运行结果

本次报告中的界面截图均来自真实运行：使用与 `run.bat` 相同的 java 命令启动同一 `target\rbac-cli.jar`，以脚本方式向 stdin 注入逐项输入（等同于逐项键入），并设置 `ui.forceInteractive=true` 以便在重定向输入时仍按交互式终端清屏；使用 `admin/admin123` 登录后逐项操作，覆盖登录主页、主菜单、用户列表与新增用户表单、角色列表与角色工作台、权限树、资源列表、越权拦截、审计查询与 CSV 导出、业务任务执行中/成功/结果以及文件存储模式，另对登录失败锁定、表单校验回填、任务取消与数据库终态做了专项实拍，分别见图 3～图 17 与图 27～图 30。截图保留了实际控制台窗口与运行输出，未使用示意图替代。

## （3）关键功能实测验证

除界面展示外，另选取三个安全与体验关键场景做真实操作验证。

登录失败锁定：user1 连续 5 次输入错误密码，第 5 次提示“登录失败，请重试（第 5/5 次）”，随后给出“密码错误次数过多，账号已锁定 10 分钟”；会话内失败次数达上限后程序安全退出，全过程如图 27 所示。锁定时间写入 sys_user.lock_until，锁定期间即使密码正确也会被拒绝（f2_locked_try 脚本对其有专门断言），解锁由管理员“重置密码”完成（重置同时清零失败计数）。

[[FIG live_27_lockout.png|图 27　连续 5 次登录失败触发账号锁定（真实运行截图）|13.0]]

表单校验回填：新增用户先给出字段规则引导表，逐项填写后进入“确认信息”摘要复核；提交时服务端校验邮箱格式失败，表单自动跳回邮箱字段并提示“其余已填内容已保留，请只重新输入该项”，如图 28 所示。校验失败不丢弃已输入的数据，配合“序号回改单项”，是操作效率优化中收益最直接的一环。

[[FIG live_26_form_refill.png|图 28　表单摘要确认与校验失败的字段级回填（真实运行截图）|13.0]]

任务协作式取消：报表任务提交后在 biz-worker 线程异步执行，前台立即返回；从任务列表发起取消后，Worker 在下一阶段边界检查到中断标记，任务进入 CANCELLED 终态，进度停留在取消时刻，不再生成结果文件。回归脚本 t1 在 5% 处取消（ID 1），本次实拍在 75% 处取消（ID 4），两次取消均正确落库，如图 29 所示。取消语义由 Future.cancel + 协作式中断实现，服务层再做一次终态兜底，避免取消与完成的竞态。

[[FIG live_31_task_list_after.png|图 29　异步任务的协作式取消：列表中 1、4 号为两个取消时刻（真实运行截图）|13.0]]

## （4）数据库终态核验

回归结束后通过 mysql 命令行直接查询 rbac_db，核验表 5 所述终态：用户/角色/权限/资源计数与业务任务的状态分布如图 30 所示。查询结果与界面统计一致：users=5、roles=5、permissions=38、resources=2，与主菜单仪表盘第一行相同；任务表共 4 条，1、4 号为 CANCELLED（分别在 5% 与 75% 处取消），2、3 号为 SUCCESS（100%），任务号均为 RPT+时间戳前缀，请求人归属（admin/manager1）与提交账号一致，说明任务状态机（PENDING → RUNNING → SUCCESS/CANCELLED）与请求人、耗时等字段在数据库层正确落库。

[[FIG live_29_mysql.png|图 30　数据库终态核验（mysql 命令行实拍）|13.0]]

## （5）关键结果分析

第一，权限模型闭环成立：动态菜单让不同账号看到不同入口；方法级代理让越权调用无法绕过；审计记录能追溯“谁在何时对什么做了什么、结果如何”。第二，数据权限生效：manager1（SELF）只看到自己的任务，auditor1（ALL）看到全部任务，user1 无业务入口。第三，异步任务满足“提交后立即返回、前台继续操作、完成后返回结果”：任务在 biz-worker 线程执行，进度 5%→90%→100%，结果文件生成且可预览。第四，文件/JDBC 双存储可切换：file 模式下任务记录写入 TSV，重启后仍能读取。第五，安全约束落实：初始化日志不含明文密码；审计详情脱敏；业务 SQL 使用 PreparedStatement。

# 2 源程序调试过程（遇到的主要问题与解决）

调试过程贯穿开发全程，下表汇总 8 个代表性问题的现象与解决，随后逐项展开定位过程与修复思路。

[[TABLE
T:表 6　调试问题总览
w:4.2|5.2|4.6
问题|现象|解决
MySQL 启动竞态|Communications link failure|启动 + 40 次重试 + 同批处理执行
mode con 行数失真|主菜单上方大片留白|只用列数，垂直恒顶格
表单摘要吞输入|旧脚本 PASS 但流程走偏|重写脚本 + 语义断言
权限 ID 漂移|探针权限误删 / 残留|种子追加末尾 + 按业务键操作
密码无法逐键回显|JDK Console 无公开 read()|JNA 原始模式 + 逐字节读取
Worker 打印冲突|后台输出打乱前台界面|Worker 只写存储 / 日志
日志明文密码|初始化日志泄露密码|只记账号名 + 清空日志复验
TSV 转义与恢复|字段含分隔符 / 遗留任务|转义反转义 + 启动标记 CANCELLED
]]

## （1）MySQL 启动竞态与环境回收

问题：脚本化回归时，MySQL 启动后端口尚未就绪，程序立即连接会报 Communications link failure；测试环境还会在命令结束后回收 mysqld。解决：_runall.bat 先启动 mysqld，再最多 40 次重试 SELECT 1，确认可连接后 DROP DATABASE 并执行脚本；所有“启动 + 跑脚本 + 校验”放在同一次批处理中，避免跨命令丢失进程。

## （2）mode con 行数是缓冲区行数

问题：早期为了“垂直居中”读取 mode con 的行数，导致主菜单上方出现大量留白，界面不自然。定位后发现 Windows Terminal 返回的是缓冲区行数而非可见窗口行数，不能用于垂直居中。解决：撤销垂直定位，clearScreen 只做清屏 + 光标回原点，保留水平居中与宽度自适应。

## （3）表单摘要确认导致脚本错位

问题：新增表单增加“摘要确认”后，旧脚本的后续输入被确认提示吞掉，出现“PASS 但流程走偏”的假阳性。解决：用 trace 工具抓真实流程，按新表单重写受影响脚本（补 y 确认），并新增语义断言，检查关键创建/授权/删除/保护提示，而不是只看“无异常退出”。

## （4）新增权限导致硬编码 ID 漂移

问题：新增业务权限后，权限 ID 整体后移，b2 脚本按旧 ID 删除探针权限时误删/未删，导致 probe:temp 残留、权限数变为 39。解决：把新增权限追加到种子列表末尾，保持既有权限 ID 稳定；同时修正 b2 的探针 ID 为 39，并在文档中记录“跑全量回归前必须重置库”。

## （5）密码输入无法逐键显示星号

问题：JDK 21 的 java.io.Console 没有公开的 read()，echo(false) 也是私有；直接 readPassword 无法在键入时显示 *。解决：引入 JNA 调用 kernel32 的 GetStdHandle/GetConsoleMode/SetConsoleMode，关闭 ENABLE_LINE_INPUT 与 ENABLE_ECHO_INPUT、保留 ENABLE_PROCESSED_INPUT，逐字节读取并绘制 *、支持退格；非 Windows/JNA 不可用时回退 Console.readPassword。finally 中恢复原控制台模式，避免破坏终端。

## （6）后台线程与控制台输出冲突

问题：Worker 如果直接打印进度，会和前台输入/面板重绘交错，导致界面错乱。解决：Worker 只更新数据库/文件/日志，不调用 ConsolePrinter；前台通过任务列表 r/w 主动刷新。任务状态的并发更新用数据库/文件存储 + 副本返回隔离；取消用 Future.cancel + 协作式中断，服务层再做一次“终态兜底”。

## （7）初始化日志泄露明文密码

问题：DataInitializer 早期把默认管理员和演示账号的密码写入日志，违反“不得在日志/输出中打印密码”的要求。解决：日志只记录账号名与账号数量，初始密码仅保留在 README/首次启动提示；回归时清空日志后重新初始化，搜索 admin123/123456 无结果。

## （8）文件存储的字段转义与恢复

问题：文件模式需要把任务字段写入一行 TSV，任务名/错误信息可能含制表符/换行；程序异常退出后 PENDING/RUNNING 任务会残留在文件中。解决：对反斜杠、制表符、回车、换行做转义/反转义；启动时 markInterrupted 把遗留的 PENDING/RUNNING 标记为 CANCELLED；所有公开方法 synchronized，返回副本，避免 UI 与 Worker 共享可变对象。

# 3 实验总结与体会

本实验从“权限管理”这一相对抽象的业务出发，完整走过了需求分析、模型设计、分层实现、界面打磨、异步任务、测试回归与文档撰写的过程。最大的收获不是某一个 API 的用法，而是理解了“权限”作为横切关注点应该如何落地：菜单隐藏只是体验，真正的边界在 Service 代理层；审计不是业务代码的附属品，而应该通过注解 + 事件总线与业务解耦；数据权限则提醒我们，“能不能做”和“能看哪些行”是两个维度。

异步任务的实现让我对线程有了更具体的认识：线程池不是“把方法丢进去”这么简单，还要考虑提交后立即返回、进度可见、取消的中断语义、Worker 与 UI 的线程安全、程序退出时的资源顺序，以及异常退出后的任务恢复。把 Worker 限制为“只写存储/日志、不碰控制台”，是这次调试中最有效的一条约束。

界面的持续打磨同样用数据验证了收益：把“多级菜单 + 逐项询问”改为“对象工作台 + 三段式表单 + 字段回填”后，实测“同一用户连续 3 项操作”的输入次数从 16 次降至 10 次，“新增用户（含 1 次邮箱错误）”从 14 次降至 8 次，分别下降 38% 与 43%（图 31）。输入次数的减少也意味着脚本回归中人为偏差的减少——操作效率与可测试性在这里互相促进。

[[FIG chart_efficiency.png|图 31　界面改版前后的实测输入次数对比（实测数据）|12.5]]

在工程层面，38 个端到端脚本、语义断言和 UI 对齐检查让我体会到“可回归”的价值：新增权限、增加菜单项、修改表单都会影响既有脚本，只有把关键结果行写成断言，才能避免“全绿但流程走偏”。新增权限导致 ID 漂移的问题也提醒我，测试脚本应尽量基于业务键而不是硬编码 ID；本次通过“新增种子追加到末尾”保持了兼容，但更彻底的做法是让界面支持按编码/名称操作。

AI 辅助编程显著提高了效率，尤其在生成骨架代码、TUI 组件、测试脚本和文档草稿方面；但 AI 也会给出看似合理却有边界问题的方案（例如垂直居中、Worker 直接打印、取消竞态）。最终能交付，靠的是“AI 生成 + 人工审查 + 编译 + 回归 + 日志验证”的闭环。

后续可以从三个方向继续完善：一是引入 ABAC/ReBAC，处理时间、部门、资源关系等更细粒度的授权；二是把权限缓存与任务队列升级为可持久化/分布式的组件，支持多实例部署；三是完善异步任务的配额、审批、重试与通知，使其更接近真实企业级业务系统。
'''
