# -*- coding: utf-8 -*-
"""实验五报告内容：第三部分（实验过程或算法，完整覆盖 13 项要求）。

迷你标记（gen_report5.py 渲染）：
  # / ## / -    一级标题 / 二级标题 / 列表项
  [[TABLE ... ]]  表格（首行表头；T: 表题；w: 列宽 cm，| 分隔）
  [[CODE ... ]]   字面代码块
  [[CODE:key]]    从后端/前端真实源码抽取片段
  [[FIG name|caption|width_cm]]
"""

CONTENT = r'''
# 1. 软件功能

本系统是面向校园师生的“**基于网络爬虫的校园新闻智能聚合与检索平台**”（CQU NewsPulse），采用 SpringBoot 3.3.5 + Vue 3 前后端分离架构，以重庆大学新闻网（`news.cqu.edu.cn`）五个校内官方专栏为数据源，完成从网页定时/按需抓取、HTML 结构化解析、XSS 安全清洗、SHA-256 跨栏目去重入库，到前端报刊式聚合阅读、ECharts 可视化分析与爬虫调度审计的完整业务闭环。系统功能按三大业务模块组织，具体职责如下表与功能组织图所示：

[[TABLE
T: 表 1-1 系统三大模块功能边界与核心能力
w: 2.8|3.4|7.8
模块 | 对应界面与组件 | 核心功能说明
校园资讯门户 | PortalView.vue\nArticleReader.vue | 1）报刊式头条与“左侧大号日期 + 宋体标题 + 摘要 + 缩略图”列表；2）五色栏目筛选与“我的收藏”视图；3）多条件关键词检索（标题/摘要/热词/供稿单位）、发布日期区间过滤、最新发布/最多阅读/最多点赞排序；4）阅读榜 Top 10 与高频热词字号云联动检索；5）沉浸式阅读抽屉（三档字号切换、点赞、收藏、原文跳转）；6）UTF-8 BOM CSV 一键导出。
数据可视化分析 | AnalyticsView.vue\n（ECharts 5） | 1）顶部数据简报（一句话总结占比最高栏目 + 累计阅读/点赞/收藏/启用栏目指标）；2）各栏目新闻构成环形图（中心显示总篇数，色彩与资讯门户严格统一）；3）近 14 个发布日新闻数量柱状图；4）高频关键词 Top 15 横向柱状图（点击柱条自动跳转资讯页并按该词检索）。
爬虫调度控制台 | CrawlerConsole.vue | 1）X-Admin-Token 管理令牌配置与只读/管理状态切换；2）数据源管理表（启停开关、策略路由标识、累计入库统计、单源抓取、全量抓取）；3）新增数据源弹窗（实时触发 SSRF 域名白名单与内网 IP 拦截校验）；4）最近 30 次采集审计日志表（触发方式、状态圆点、发现/新增/去重跳过/失败/耗时）。
]]

[[FIG 01-func-org.png|图 1-1 CQU NewsPulse 校园新闻网站功能组织图|14.0]]

系统主要运行界面如下（Edge 无头浏览器实测截图，呈现重构后的“山城雾色 + 报刊编排”视觉体系）：

[[FIG 01-portal-home.png|图 1-2 校园资讯门户首页（等高线刊头、报刊式头条、日期栏列表与阅读榜）|13.0]]
[[FIG 05-category-filter.png|图 1-3 多栏目色彩编码筛选（切换“重大要闻”栏目即时过滤与主题色横条反馈）|13.0]]
[[FIG 02-article-reader.png|图 1-4 沉浸式阅读抽屉（宋体大标题、元信息双线栏、三档字号与清洗后配图）|13.0]]
[[FIG 03-analytics.png|图 1-5 ECharts 数据可视化分析看板（数据简报、栏目构成环形图与发文趋势柱状图）|13.0]]
[[FIG 04-crawler-console.png|图 1-6 爬虫调度与安全控制台（管理令牌栏、数据源策略表与采集审计日志）|13.0]]
[[FIG 06-add-source-modal.png|图 1-7 新增数据源弹窗（支持 CQU_NEWS_V2 与 CQU_MAIN_SITE 策略选择及 SSRF 校验）|13.0]]

# 2. 创新点或特色

本系统围绕“**爬虫工程化 + 纵深安全防御 + 报刊式阅读体验**”三个维度进行设计，形成以下 6 项核心特色（均在源码、JUnit 单测或浏览器实测中落地验证）：

- **跨栏目 SHA-256 幂等去重**：高校新闻网的同一篇新闻常同时挂载在“重大要闻”“校园新闻”与“院部动态”多个专栏下。系统在抓取详情页前先对规范化 URL 计算 64 位 SHA-256 摘要并校验数据库唯一索引 `uk_url_hash`，实测冷启动抓取 5 个栏目共发现 60 条候选链接时，自动跳过跨栏目重复项 11 篇、入库 49 篇独立新闻，彻底消除重复抓取与冗余存储。
- **双重安全纵深防御（SSRF + 存储型 XSS）**：爬虫入站前由 `UrlSecurityValidator` 校验协议、校园白名单域名及 `InetAddress` 非内网/回环 IP（拦截 SSRF 攻击，返回 HTTP 403）；正文落库前由 `HtmlSanitizer` 补全相对图片地址并用 `Jsoup Safelist.relaxed()` 剥离 `<script>`、`on*` 事件及 `javascript:` 伪协议，杜绝跨站脚本执行。
- **并发互斥锁与礼貌抓取机制**：`CquNewsCrawlerService` 使用 `AtomicBoolean` CAS 原子锁防止手动触发与 `@Scheduled` 定时任务并发冲突（并发重入直接返回 HTTP 409）；每次详情页请求前固定执行 `120ms` 礼貌延时，并限定单源单次抓取上限（`maxArticlesPerSource = 15`），兼顾采集效率与校园服务器负载保护。
- **自动摘要与高频热词联动提取**：`KeywordExtractor` 结合中文/英文正则分词与校园新闻停用词表，在入库瞬间自动生成 120 字新闻摘要与 Top 5 高频词标签；前端将词频聚合后渲染为字号分级热词云与 ECharts Top 15 柱状图，支持“点击任意关键词 → 自动切回资讯页并执行全文检索”的闭环交互。
- **多策略可扩展解析引擎**：通过模板方法 + 策略 + 工厂三模式协作，将抓取流程骨架与具体站点 CSS 选择器解耦，当前已内置 `CQU_NEWS_V2`（新闻网）与 `CQU_MAIN_SITE`（学校主站）两种解析策略，新增校内二级学院站点只需新增一个 Spring `@Component` 策略实现类。
- **“山城雾色 + 报刊编排”专属视觉体系**：摒弃千篇一律的蓝白渐变卡片模板，采用深墨刊头叠加 SVG 山城地形等高线底纹、本地打包 `Noto Serif SC` 宋体标题与 `Barlow Condensed` 窄体日期数字，为五个校内栏目分配固定编码色（在栏目条、日期顶线、ECharts 环形图与数据源表中保持严格一致），并支持移动端响应式与 `prefers-reduced-motion` 无障碍降级。

# 3. 总体设计思想

## 3.1 设计原则

1. **前后端完全分离与契约统一**：后端仅暴露 `/api/**` RESTful JSON 接口（及 `/h2-console` 调试控制台），统一以 `ApiResponse<T>` 包装状态码、提示消息、业务数据与时间戳；前端独立运行于 Vite 开发服务器并通过 `/api` 代理转发，Axios 响应拦截器统一解包并转换错误提示，消除了服务端模板耦合。
2. **安全默认与最小暴露**：公开的资讯检索、详情阅读、热榜与统计接口免令牌开放；凡涉及爬虫调度、数据源增改启停与文章删除的写操作接口，一律收口至 `AdminTokenInterceptor` 拦截链校验 `X-Admin-Token`；外部 URL 输入一律先过 SSRF 校验器再发起网络请求。
3. **增量幂等与礼貌爬取**：把“幂等性”作为爬虫系统的第一公民——无论手动点击多少次全量抓取，或是每 30 分钟触发一次定时任务，已收录新闻均通过 `urlHash` 快速跳过，不重复发详情页 HTTP 请求，既节省网络带宽，也保证统计数据不被重复污染。
4. **可观测与可审计**：每次抓取不论成功、部分失败还是异常中止，均在 `finally` 块中准确计算耗时并持久化至 `crawl_task_log`，同时发布 Spring 应用事件输出结构化审计日志。

## 3.2 端到端数据流向

系统的核心数据生命周期遵循“**发现 → 校验 → 判重 → 解析 → 清洗 → 持久化 → 聚合展示**”单向流水线：调度器驱动爬虫引擎从 `news.cqu.edu.cn` 拉取 HTML 后，经策略器提取结构化字段与纯文本，经安全清洗器消除潜在恶意标签后存入 H2 嵌入式关系型数据库；前端用户通过 Vue 3 门户发起多条件 JPQL 查询或进入 ECharts 数据看板时，服务端直接基于数据库索引与内存词频完成高速聚合响应。

# 4. 设计模式的使用

本项目在后端爬虫引擎与安全体系中综合运用了 **5 种经典面向对象设计模式**，所有模式均在对应包路径下有明确的类结构支撑（对应类图见第 5 节图 5-3）：

[[TABLE
T: 表 4-1 本项目设计模式落点与实现清单
w: 2.6|4.6|6.8
设计模式 | 核心类 / 接口落点 | 在系统中的职责与设计价值
模板方法模式\n(Template Method) | `AbstractNewsCrawlerTemplate`\n`executeCrawlSource()`（`final`） | 将单个数据源的抓取固化为 8 步不可逾越的标准骨架：SSRF 校验 → 策略抽链 → SHA-256 判重 → 礼貌延时 → 详情解析 → XSS 清洗与关键词提取 → 落库 → 审计日志与事件发布，子类无法绕过安全与幂等校验环节。
策略模式\n(Strategy) | `NewsParserStrategy`（接口）\n`CquNewsV2ParserStrategy`\n`CquMainSiteParserStrategy` | 封装不同校内站点的列表链接规则（`/content/*.html` vs `/info/*.htm`）与正文 DOM 选择器（`.dtitle/.acontent` vs `.v_news_content`），实现解析算法与爬虫主流程的彻底解耦。
工厂模式\n(Factory) | `NewsParserFactory` | 利用 Spring 构造器注入自动收集全部 `NewsParserStrategy` Bean，按 `getParserType()` 构建 `Map<String, NewsParserStrategy>` 注册表，运行期根据数据源配置动态路由策略实例。
观察者模式\n(Observer) | `CrawlCompletedEvent`\n`CrawlStatisticsListener` | 爬虫完成单个数据源抓取后通过 `ApplicationEventPublisher` 发布事件，监听器采用 `@EventListener` 订阅并输出 `[爬虫审计]` 日志，将核心抓取逻辑与审计/后续扩展通知解耦。
拦截器 / 责任链\n(Interceptor) | `AdminTokenInterceptor`\n`WebConfig.addInterceptors()` | 在进入 Controller 之前拦截 `/api/**` 请求，按规则放行 `OPTIONS` 预检与公开 `GET` 请求，对管理写接口强制验证 `X-Admin-Token`，未授权直接返回 HTTP 401。
]]

# 5. 程序的结构或者架构

## 5.1 代码组织结构

系统由 `news-crawler-backend`（后端 Maven 工程）与 `news-crawler-frontend`（前端 Vite 工程）组成，源码目录结构清晰、职责单一：

[[TABLE
T: 表 5-1 前后端工程核心包与目录组织结构
w: 4.4|9.6
工程路径 / Java 包名 | 核心文件与职责说明
`com.cqu.newspulse` | `NewsPulseApplication.java`（SpringBoot 启动类，开启 `@EnableScheduling`）
`...config` | `CrawlerProperties.java`（强类型配置绑定）、`WebConfig.java`（CORS + 拦截器）、`DataInitializer.java`（冷启动预置 5 栏目并异步抓取）
`...controller` | `NewsController.java`（门户与导出接口）、`CrawlerController.java`（调度与源管理）、`GlobalExceptionHandler.java`（统一异常处理）
`...crawler` | `AbstractNewsCrawlerTemplate.java`（8 步模板方法）、`CquNewsCrawlerService.java`（互斥锁与定时调度）
`...crawler.strategy` | `NewsParserStrategy.java`、`CquNewsV2ParserStrategy.java`、`CquMainSiteParserStrategy.java`、`NewsParserFactory.java`
`...crawler.event` | `CrawlCompletedEvent.java`、`CrawlStatisticsListener.java`
`...crawler.util` | `KeywordExtractor.java`（SHA-256 哈希、120 字摘要生成、停用词过滤与词频热词提取）
`...entity` / `...repository` | `NewsArticle` / `CrawlSource` / `CrawlTaskLog` 及其 Spring Data JPA Repository
`...security` | `UrlSecurityValidator.java`（SSRF 防护）、`HtmlSanitizer.java`（XSS 清洗）、`AdminTokenInterceptor.java`（令牌鉴权）
`...service` / `...dto` | `NewsService.java`、`ApiResponse.java`、`DashboardStatsDto.java`、`CrawlSourceRequest.java`
`news-crawler-frontend/src` | `App.vue`（刊头与导航）、`theme.js`（栏目色彩与日期工具）、`api/index.js`（Axios 封装）、`components/`（`MastheadContours`、`PortalView`、`ArticleReader`、`AnalyticsView`、`CrawlerConsole`）
]]

## 5.2 软件分层架构图与 UML 类图

系统采用标准四层后端架构（接入与安全层 → 控制层 → 业务与爬虫引擎层 → 持久层）与 Vue 3 组件化 SPA 对接，完整软件架构与核心类关系如下两图所示：

[[FIG 02-architecture.png|图 5-1 系统分层架构图（前后端分离 · SpringBoot 爬虫引擎）|14.0]]
[[FIG 07-class-core.png|图 5-2 爬虫引擎与安全防护体系 UML 类图（模板方法 + 策略 + 工厂 + 观察者）|14.0]]

## 5.3 部署架构

系统采用轻量可移植的部署方案，支持开发期双服务热重载调试，也支持生产环境下 Nginx 静态托管反向代理或容器化多节点水平演进：

[[FIG 03-deploy.png|图 5-3 部署架构图（开发调试形态 + 生产双形态）|13.8]]

# 6. 程序主要执行流程图

系统的核心运行时序与控制流分为三条主线：**网络爬虫 8 步执行流**、**爬虫调度与安全拦截时序**，以及**用户检索、阅读与看板联动时序**。以下分别以 UML 活动图与 UML 时序图形式完整刻画：

## 6.1 网络爬虫核心执行流程（UML 活动图）

[[FIG 04-activity-crawler.png|图 6-1 网络爬虫核心执行流程图（含并发互斥锁、SSRF 校验与 SHA-256 增量循环）|13.8]]

## 6.2 爬虫调度、安全拦截与增量去重（UML 时序图）

[[FIG 05-seq-crawl.png|图 6-2 爬虫调度、401/403 安全拦截与跨栏目去重时序图|13.6]]

## 6.3 新闻检索、沉浸阅读与数据看板联动（UML 时序图）

[[FIG 06-seq-read-analytics.png|图 6-3 校园新闻检索、点赞收藏互动与 ECharts 看板联动时序图|13.4]]

# 7. 前后端交互接口设计

## 7.1 REST 协议规范与统一响应体

所有接口统一挂载于 `/api` 前缀下，采用标准 HTTP 语义动词与状态码映射：成功响应由 `ApiResponse<T>` 返回 `{code: 200, message, data, timestamp}`；错误由 `@RestControllerAdvice` 拦截并映射为标准 HTTP 状态码（`400` 参数校验失败、`401` 管理令牌缺失或无效、`403` SSRF 安全拦截、`409` 爬虫任务并发冲突、`500` 服务端未知异常）。

## 7.2 接口清单

[[TABLE
T: 表 7-1 前后端交互 RESTful API 完整清单
w: 4.1|2.2|3.7|4.0
方法与端点 | 鉴权策略 | 核心请求参数 / 请求体 | 功能说明与返回结构
`GET /api/news` | 公开 | `category, starredOnly, keyword, startDate, endDate, sortBy, page, size` | 多条件动态检索与排序，返回 `Page<NewsArticle>`
`GET /api/news/{id}` | 公开 | 路径参数 `id` | 事务内执行 `viewCount++` 并返回清洗后的详情
`POST /api/news/{id}/like` | 公开 | 路径参数 `id` | 文章点赞数加 1，返回最新文章对象
`POST /api/news/{id}/star` | 公开 | 路径参数 `id` | 切换收藏布尔状态，返回最新文章对象
`DELETE /api/news/{id}` | `X-Admin-Token` | 路径参数 `id` | 管理员删除指定新闻记录
`GET /api/news/hot` | 公开 | 无 | 按阅读量与发布日期降序返回 Top 10 热榜
`GET /api/news/stats` | 公开 | 无 | 返回 `DashboardStatsDto`（总数/分布/趋势/热词）
`GET /api/news/export` | 公开 | `category, keyword` | 导出 UTF-8 BOM CSV 文件流（`text/csv`）
`GET /api/crawler/status` | 公开 | 无 | 查询爬虫互斥锁当前运行状态 `{running}`
`GET /api/crawler/sources` | 公开 | 无 | 查询全部已配置爬虫数据源列表
`POST /api/crawler/sources` | `X-Admin-Token` | `CrawlSourceRequest`（`@Valid`） | 校验 SSRF 白名单与编码唯一性后新增数据源
`PATCH /api/crawler/sources/{code}/toggle` | `X-Admin-Token` | 路径参数 `code` | 动态启用或禁用指定数据源
`POST /api/crawler/run` | `X-Admin-Token` | 无 | 手动触发全部已启用数据源全量抓取
`POST /api/crawler/run/{code}` | `X-Admin-Token` | 路径参数 `code` | 手动触发单个指定数据源抓取
`GET /api/crawler/logs` | 公开 | 无 | 查询最近 30 条 `CrawlTaskLog` 执行审计日志
]]

# 8. 安全设计

针对网络爬虫类 Web 应用常见的“**SSRF 滥用、恶意网页注入存储型 XSS、未授权触发高频抓取导致拒绝服务**”三大核心安全风险，系统构建了三层纵深防御机制：

1. **SSRF（服务端请求伪造）防御（`UrlSecurityValidator`）**：在爬虫拉取列表页/详情页以及管理员新增数据源两个入口处强制执行校验。仅放行 `http` 与 `https` 协议（拦截 `file://`、`gopher://` 等伪协议）；校验主机名必须精准匹配或子域属于配置白名单 `app.crawler.allowed-hosts`（`news.cqu.edu.cn`、`www.cqu.edu.cn`）；并通过 `InetAddress.getByName(host)` 解析目标 IP，拒绝所有回环（`127.0.0.1`）、内网（`10.x / 172.16.x / 192.168.x`）、链路本地及通配地址，从根源上防止攻击者利用爬虫探测校内内网服务。
2. **存储型 XSS 防护与图片路径标准化（`HtmlSanitizer`）**：由于爬取目标来自外部 HTML，直接将原始 HTML 绑定至前端 `v-html` 存在 XSS 风险。`HtmlSanitizer` 先借助 Jsoup `parseBodyFragment` 将正文中诸如 `/uploadfile/2026/...jpg` 的相对资源路径补全为 `https://news.cqu.edu.cn/...` 绝对地址，再使用 `Safelist.relaxed()` 白名单清洗，彻底移除 `<script>`、`<iframe>`、`on*` 事件属性与 `javascript:` 协议链接。
3. **写接口令牌鉴权与并发重入防护（`AdminTokenInterceptor` + `AtomicBoolean`）**：拦截器对 `/api/crawler/**` 非 GET 请求与 `DELETE /api/news/**` 校验请求头 `X-Admin-Token`（默认 `CQU-NewsPulse-2026`），未授权即返回 HTTP 401；前端控制台支持在 `localStorage` 中配置管理令牌并由 Axios 自动注入；调度服务内嵌 `AtomicBoolean` 互斥锁阻止并发触发爬虫，防止重复请求冲垮数据源。

# 9. SpringBoot 的详细使用说明

本项目基于 Spring Boot 3.3.5 与 Java 21 构建，充分运用了框架提供的约定优于配置与企业级基础设施能力：

[[TABLE
T: 表 9-1 SpringBoot 核心能力在本项目中的工程落地
w: 3.4|10.6
SpringBoot 能力 | 本项目具体用法与配置细节
Starter 依赖管理 | 通过 `spring-boot-starter-parent:3.3.5` 统一管理 `web`、`data-jpa`、`validation`、`test` 及嵌入式 `H2` 数据库版本，另引入 `org.jsoup:jsoup:1.18.1` 承担 HTML 爬取、DOM 解析与 XSS 清洗。
强类型配置绑定 | 定义 `@ConfigurationProperties(prefix = "app")` 类 `CrawlerProperties`，将 `application.yml` 中的 `user-agent`、`timeout-ms`、`max-articles-per-source`、`request-delay-ms`、`allowed-hosts` 与 `admin-token` 映射为静态内部类 Bean，避免硬编码魔数。
Spring Data JPA 与 H2 | 配置 `jdbc:h2:file:./data/newspulse_db;AUTO_SERVER=TRUE;DB_CLOSE_DELAY=-1` 实现零外部依赖的持久化存储，启用 `hibernate.ddl-auto: update` 自动维护表结构与索引，并开放 `/h2-console` 便于实验查库验证。
声明式定时任务 | 主启动类标注 `@EnableScheduling`，`CquNewsCrawlerService.scheduledIncrementalCrawl()` 使用 `@Scheduled(cron = "${app.crawler.schedule-cron:0 */30 * * * ?}")` 实现每 30 分钟自动增量同步。
冷启动初始化机制 | 实现 `CommandLineRunner` 接口的 `DataInitializer` 在容器就绪后自动预置 5 个重大学校专栏数据源；当检测到文章表为空时，通过 `CompletableFuture.runAsync` 异步触发冷启动全量爬取，不阻塞 Tomcat 端口监听。
全局统一异常处理 | 使用 `@RestControllerAdvice` 编写 `GlobalExceptionHandler`，将 `IllegalArgumentException`(400)、`SecurityException`(403)、`IllegalStateException`(409)、`MethodArgumentNotValidException`(400) 与兜底 `Exception`(500) 统一转化为标准 JSON。
]]

核心配置文件 `application.yml` 完整配置如下：

[[CODE:yml-app]]

# 10. 实体类和数据库表的详细设计

系统通过 JPA 实体映射生成三张核心关系表，并围绕查询高频列（`category`、`publish_date`、`crawled_at`、`started_at`）与去重列（`url_hash`）建立数据库索引。

[[FIG 08-er.png|图 10-1 数据库实体关系图（ER 图 · H2 newspulse_db · 3 张核心表）|13.0]]

[[TABLE
T: 表 10-1 核心表 news_article 字段设计与索引说明
w: 3.2|2.8|8.0
字段名 | 数据类型 | 设计说明与约束
`id` | `BIGINT` | 主键，自增策略 `GenerationType.IDENTITY`
`url_hash` | `VARCHAR(64)` | 非空、**唯一约束（UK）**，存储 `sourceUrl` 的 SHA-256 十六进制摘要用于幂等去重
`source_url` | `VARCHAR(512)` | 新闻原始详情页 URL，供前端详情底部“阅读原文”跳转
`source_code` | `VARCHAR(32)` | 所属爬虫数据源编码（逻辑外键关联 `crawl_source.source_code`）
`category` | `VARCHAR(64)` | 映射栏目分类名（如“重大要闻”），建索引 `idx_article_category`
`title` / `summary` | `VARCHAR(256/512)` | 新闻标题与自动截断生成的 120 字摘要
`source_dept` / `author` | `VARCHAR(128/64)` | 从 `.dinfoa` 解析的供稿部门与记者署名
`publish_date` | `DATE` | 新闻发布日期，建索引 `idx_article_pub_date` 加速日期区间筛选与趋势统计
`content_html` / `content_text` | `CLOB` | 大文本字段：前者存 Jsoup 清洗后安全富文本，后者存纯文本用于词频计算
`cover_image_url` / `keywords` | `VARCHAR(512/256)` | 补全后的文章首图绝对 URL；逗号分隔的 Top 5 高频关键词
`view_count` / `liked_count` / `starred` | `INT / INT / BOOLEAN` | 站内阅读量、点赞数与收藏置顶标记，`@PrePersist` 初始化默认值
]]

# 11. 核心技术、源代码及说明

后端核心基于 **Java 21 + Spring Boot 3.3.5 + Jsoup 1.18.1 + Spring Data JPA + H2**；前端基于 **Vue 3.5 + Vite 7 + Element Plus 2.10 + ECharts 5.6 + Axios 1.7**。以下摘录 6 段反映系统架构骨架与安全核心的真实源代码（完整带注释源码见随附压缩包）：

## 11.1 模板方法模式：爬虫 8 步标准抓取流水线

[[CODE:tpl-crawl]]

## 11.2 策略模式与工厂模式：重庆大学新闻网解析与动态路由

[[CODE:strategy-v2]]
[[CODE:factory]]

## 11.3 纵深安全防御：SSRF 白名单、XSS 清洗与管理令牌拦截器

[[CODE:ssrf]]
[[CODE:xss]]
[[CODE:interceptor]]

## 11.4 多条件动态 JPQL 检索与前端 Axios 令牌注入

[[CODE:jpql]]
[[CODE:axios]]

# 12. 人工智能应用情况

在本次实验的全流程开发中，合理运用 AI 编程助手辅助完成了站点探测、架构脚手架生成、审美重构与测试排错，并在每个阶段严格执行人工审查、测试验证与独立修正：

[[TABLE
T: 表 12-1 AI 辅助编程任务记录、生成结果与人工审查修正对比
w: 2.6|4.6|6.8
开发阶段 | AI 辅助方式与核心任务 | 生成结果评价与人工判断、修正思考
1. 目标站点 DOM 探测 | 编写 Python 探测脚本解析 `news.cqu.edu.cn` 各栏目页与文章详情页 HTML 结构 | AI 快速定位出 `h1.dtitle`、`div.acontent` 与 `data-inputtime` 属性；人工补充验证了 `/archives/{channel}/index.html` 与 `/newsv2/*.html` 两套列表路径及部分文章缺失 `dinfob` 时的 URL 日期正则回退逻辑。
2. 后端引擎与安全加固 | 要求 AI 结合模板方法、策略、工厂、观察者模式设计爬虫并实现 SSRF/XSS 防护 | AI 给出了完整分层结构与 Jsoup 清洗代码；人工审查时发现多个校内栏目会转载同一条新闻导致重复入库，遂要求补充 `urlHash` SHA-256 唯一索引去重，并核对修正了 `*/` 导致 Javadoc 编译报错的语法缺陷。
3. 前端 UI 审美重构 | 针对初版“蓝白卡片网格”同质化严重的问题，采用 `frontend-design` 规范引导 AI 进行视觉重构 | 初版呈现通用后台模板感，人工否定后重新确立“山城雾色 + 报刊编排”设计语言（等高线刊头、本地打包宋体与窄体数字、栏目色彩编码、去卡片化数据简报），经 Edge 逐屏截图审查后微调了列表日期行高与表格操作列宽，消除按钮截断问题。
4. UML 建模与报告生成 | 基于工程源码编写 PlantUML 建模脚本、自动化截图校验脚本与 Word 排版脚本 | 初期手绘的 matplotlib 框图较为简陋且缺少时序图与类图；参考前序实验（实验四）规范后改用 `tools/plantuml.jar` 渲染 8 张标准 UML 图，并在视觉检查时发现 `ortho` 连线标签重叠与类图包宽过宽问题，调整布局方向后重新渲染通过。
]]

# 13. 其他需要论述和补充的内容

## 13.1 礼貌爬取与版权伦理边界

网络爬虫开发必须严守技术伦理与校内网络规范。本系统在 `AbstractNewsCrawlerTemplate` 中通过 `politeDelay()` 为每次详情页请求强制施加 `120ms` 间隔，并将 `maxArticlesPerSource` 限制为 `15`，避免并发风暴影响重庆大学新闻网正常服务；同时在 `ArticleReader` 底部显著保留“阅读重庆大学新闻网原文”外链，明确标示“新闻内容版权归重庆大学新闻网所有，本站仅用于课程实验”。

## 13.2 已知边界与后续演进方向

1. **关键词提取精度优化**：当前 `KeywordExtractor` 基于正则表达式切分中英文词块并配合静态停用词表过滤，在测试中发现部分新闻文末的责任编辑署名（如“曹蔚”“作者”）因高频出现而进入热词榜 Top 15；后续可引入 HanLP 或结巴分词（Jieba）并过滤文末署名段落以进一步提升热词语义纯度。
2. **分布式爬虫演进**：当前单机版通过 `AtomicBoolean` 防止任务重入，在向多节点集群部署（图 5-3 生产形态 B）演进时，可将数据库切换为 MySQL/PostgreSQL 并将爬虫调度节点独立部署或引入 Redis 分布式锁。
'''
