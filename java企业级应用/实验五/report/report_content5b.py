# -*- coding: utf-8 -*-
"""实验五报告内容：第四部分（实验结果及分析、源程序调试过程、实验总结与体会）。"""

CONTENT_SI = r'''
# 一、实验结果及分析

## 1.1 开发要求逐条达成情况

[[TABLE
T: 表 4-1 实验五开发要求达成核查表
w: 4.2|7.4|2.4
实验要求 | 本项目落地成果与验证证据 | 状态
1. 爬取校内网站新闻、解析并展示 | 真实爬取重庆大学新闻网（`news.cqu.edu.cn`）5 个专栏，冷启动自动抽取标题、日期、供稿部门、作者、配图与正文并持久化入库 49 篇独立新闻（跨栏目自动去重 11 篇）。 | 达成
2. 前后端框架自行设计 | 后端采用 Spring Boot 3.3.5 + Spring Data JPA + H2 + Jsoup 1.18.1；前端采用 Vue 3.5 + Vite 7 + Element Plus 2.10 + ECharts 5.6 独立构建，RESTful API 分离通信。 | 达成
3. 操作便利、界面美观、架构合理 | 重构为“山城雾色 + 报刊编排”专属视觉体系（等高线刊头、宋体标题、栏目色编码、无卡片数据简报、三档字号阅读抽屉）；后端严格应用模板方法/策略/工厂/观察者模式与四层架构。 | 达成
4. 扩展功能与特色功能 | 实现 SHA-256 跨栏目去重、自动摘要与热词云联动检索、ECharts 栏目构成/14日趋势/热词三图表、UTF-8 CSV 一键导出、SSRF/XSS/Token 三重安全防线及定时增量采集审计日志。 | 达成
]]

## 1.2 自动化测试、安全校验与冷启动实测结果

在项目开发完成后，分别从单元测试、接口安全渗透验证、冷启动全量爬取与真实浏览器端到端渲染四个层面进行了实测：

- **JUnit 5 单元测试（`mvn test`）**：`NewsPulseCoreTests` 包含 4 个核心单元测试用例，分别验证 `UrlSecurityValidator` 对白名单放行与回环/外网/伪协议拦截、`HtmlSanitizer` 对 `<script>`/`onerror` 剥离与相对图片地址补全、`CquNewsV2ParserStrategy` 对典型新闻详情 DOM 的字段提取，以及 `KeywordExtractor` 的 SHA-256 确定性与关键词提取，执行 `mvn test` 全部通过（退出码 0）。
- **冷启动实测爬虫审计日志**：系统首次空库启动时，`DataInitializer` 依次抓取 5 个启用数据源，其中 `focus`（发现 15 / 新增 15 / 跳过 0 / 耗时 2.7s）、`campus`（发现 15 / 新增 11 / 跳过 4 / 耗时 1.7s）、`publish`（当前列表页结构外链归档无新增 / 耗时 0.0s）、`trnews`（发现 15 / 新增 12 / 跳过 3 / 耗时 1.8s）、`xynews`（发现 15 / 新增 11 / 跳过 4 / 耗时 1.7s），全流程零失败（`failedCount = 0`），合计入库 49 篇去重后的真实校园新闻。
- **接口安全验证**：使用 Python `urllib.request` 实测未携带 `X-Admin-Token` 调用 `POST /api/crawler/run` 被拦截并返回 **HTTP 401**；携带正确令牌调用 `POST /api/crawler/sources` 提交恶意内网探测地址 `http://127.0.0.1:8080/internal` 被 `UrlSecurityValidator` 拦截并返回 **HTTP 403**。
- **前端构建与视觉走查**：执行 `npm run build` 顺利完成生产包构建（CSS 627.88 kB、JS 2295.34 kB，含本地打包的 `Noto Serif SC` 与 `Barlow Condensed` 离线字体）；通过 Selenium 控制 Edge 无头浏览器在 1366×860 视口下完成全部页面截图与阅读/点赞/收藏交互测试，界面渲染完整、无溢出或乱码。

## 1.3 结果分析

实验数据表明，基于 Jsoup + SpringBoot 的分层爬虫架构在真实校园网环境下具备良好的稳定性与容错能力：120ms 礼貌延时使单栏目 15 篇文章的抓取耗时稳定在 1.7~2.7 秒之间，既不会触发目标站点的频率限制，也能满足交互式即时采集的响应期待；SHA-256 URL 哈希索引使跨栏目重复新闻在发出详情页 HTTP 请求前即被拦截（跳过率约 18.3%），显著提升了增量更新效率。

# 二、源程序调试过程（遇到的主要问题）

开发与集成过程中遇到的 5 个典型问题按“**现象 → 定位 → 根因 → 解决与验证**”记录如下：

## 2.1 编译报错：Javadoc 注释中的路径通配符被误判为注释结束符

- **现象**：首次执行 `mvn compile` 时，`CquNewsV2ParserStrategy.java` 第 21 行报错“需要 class、interface、enum 或 record”。
- **定位与根因**：类 Javadoc 注释中编写了匹配路径示例 `适配 /newsv2/*.html 与 /archives/*/index.html 栏目页`，其中的字符序列 `*/` 被 Java 词法分析器识别为块注释的结束边界，导致后续文本裸露在类声明之外。
- **解决与验证**：将注释中的通配符路径改为占位符风格 `/archives/{channel}/index.html`，同步排查 `CquMainSiteParserStrategy.java` 中的同类注释，重新执行 `mvn compile` 返回退出码 0。

## 2.2 启动异常：中文路径下 `mvn spring-boot:run` 找不到主类

- **现象**：在包含中文目录名（`E:\严浩睿的珍藏学习资料\...`）的工作区中通过 `mvn spring-boot:run` 启动后端时，Maven 子进程抛出 `java.lang.ClassNotFoundException: com.cqu.newspulse.NewsPulseApplication`；同时 PowerShell 中直接传入 `-Dfile.encoding=UTF-8` 被拆分为 `-D` 与 `.encoding=UTF-8`。
- **定位与根因**：`spring-boot-maven-plugin` 在 Windows 环境下派生子进程传递含中文字符的 `-cp` 参数时存在编码解析偏差；PowerShell 命令行对未加引号的 `-Dkey=value` 存在参数分词特性。
- **解决与验证**：改用 `mvn package -DskipTests` 将后端打包为可执行 Fat JAR（`target/news-crawler-backend-1.0.0.jar`），利用 Java 21 默认 UTF-8 编码特性直接运行 `java -jar`，服务顺利监听 8085 端口并完成冷启动抓取。

## 2.3 图片裂图与正文字体缺失：相对路径资源与离线字体适配

- **现象**：初期解析重庆大学新闻网详情页时，正文配图 `<img src="/uploadfile/2026/...">` 在前端 `localhost:5175` 下无法显示（被解析为前端本地路径）；同时部分未安装思源宋体的环境渲染标题会回退为系统默认黑体。
- **定位与根因**：校园网原站正文使用站内相对路径引用上传图片；依赖操作系统字体库无法保证跨机演示效果。
- **解决与验证**：在 `HtmlSanitizer.sanitize()` 执行 `Jsoup.clean` 之前先遍历 `img[src]` 与 `a[href]` 调用 `absUrl()` 补全为 `https://news.cqu.edu.cn/...` 绝对地址；前端通过 `@fontsource/noto-serif-sc` 与 `@fontsource/barlow-condensed` 将字体静态打包进工程，确保离线环境与任何演示主机呈现一致的报刊排版效果。

## 2.4 视觉同质化与表格操作列截断（UI 重构与截图 QA 发现）

- **现象**：初版前端采用常见的“蓝白渐变徽章 + 四列均匀卡片网格”，视觉上缺乏校园新闻网站的识别度；重构后首次 Edge 截图走查时，又发现爬虫控制台表格最右侧“只采集此栏目”按钮在 `110px` 列宽下右侧略微被省略号裁切，以及数据分析简报句末标点位置不够紧凑。
- **定位与根因**：初版设计未提取领域语言，沿用了通用后台模板；重构后 `el-table-column` 操作列固定宽度未充分预留 6 字链接按钮的单元格内边距。
- **解决与验证**：围绕“山城雾色 + 报刊编排”重构全站视觉（SVG 等高线刊头、栏目色彩编码、日期栏列表、无卡片数据简报），并将控制台操作列宽从 `110px` 放宽至 `150px`、微调简报文字行距后重新截屏复核，按钮完整显示、布局协调。

## 2.5 PlantUML 图表排版重叠优化（`ortho` 连线与类图宽幅调整）

- **现象**：首次渲染 `02-architecture.puml` 与 `07-class-core.puml` 时，系统架构图采用 `linetype ortho` 导致正交折线上的文字标签与外框标题重叠，类图采用默认左右布局导致图片宽度达到 `4096px` 触发缩放失真。
- **定位与根因**：Graphviz 在正交路由模式下对长中文边标签的避让能力较弱；多包横向排列会使总宽过度拉长。
- **解决与验证**：去掉 `ortho` 强制约束、在 `07-class-core.puml` 中改用 `top to bottom direction` 配合 `[hidden]down->` 锚定包间纵向层次后重新渲染，经视觉逐图检查所有 8 张 UML 图均无遮挡、无文字截断。

# 三、实验总结与体会

通过本次《基于网络爬虫的新闻网站》综合实验，我完整走通了从**目标网站协议与 DOM 逆向分析 → 面向对象爬虫引擎设计 → 前后端分离全栈开发 → 安全渗透验证 → 自动化报告交付**的软件工程全链路，收获主要体现在以下三个方面：

1. **设计模式在真实工程中的威力**：模板方法、策略、工厂与观察者模式不再是书本上的抽象概念——在本项目中，`AbstractNewsCrawlerTemplate` 守住了安全校验与幂等去重的底线，`NewsParserFactory` 与 `NewsParserStrategy` 使爬虫可以零侵入地扩展支持更多校园二级网站，各模块边界清晰、职责单一，修改单一解析规则完全不会波及调度与持久层。
2. **爬虫系统的安全边界与礼貌原则**：真实运行爬虫后更深刻地认识到“防他人攻击自己”与“防自己冲垮他人”同样重要。前者通过 `UrlSecurityValidator`（SSRF 白名单 + 内网 IP 屏蔽）、`HtmlSanitizer`（XSS 清洗）和 `AdminTokenInterceptor`（写接口鉴权）构筑防线；后者通过 `politeDelay()`、`AtomicBoolean` 互斥锁与抓取条数上限保障对校内新闻网的友好访问。
3. **对 AI 辅助结果保持“独立审查 + 实证调试”的工程态度**：在本次开发与视觉重构过程中，AI 显著加快了代码编写与前端样式迭代速度，但也暴露出 Javadoc 注释冲突、热词包含编辑署名、表格操作列宽不足、UML 构图细节瑕疵等实际问题。只有通过 `mvn test` 单元测试、真实 HTTP 401/403 探测、Edge 无头浏览器截图检查以及 PDF 逐页视觉审查等独立验证手段，才能确保最终交付的软件系统与实验报告真实、可靠、经得起检验。
'''
